package com.auraos.customizer

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.TextUtils
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.sin

class AuraOverlayService : Service() {

    companion object {
        const val ACTION_NOTIF_POSTED = "com.auraos.customizer.ACTION_NOTIF_POSTED"
        const val ACTION_MEDIA_UPDATE = "com.auraos.customizer.ACTION_MEDIA_UPDATE"
        const val ACTION_START_TIMER = "com.auraos.customizer.ACTION_START_TIMER"
    }

    private var windowManager: WindowManager? = null
    private var islandRoot: LinearLayout? = null
    private var islandCollapsed: LinearLayout? = null
    private var islandExpanded: LinearLayout? = null
    private var collapsedStatusText: TextView? = null
    private var eqContainer: LinearLayout? = null
    private var eqBars: List<View> = emptyList()

    private var expandedTitleText: TextView? = null
    private var expandedSubText: TextView? = null
    private var expandedBatteryText: TextView? = null
    private var expandedIconView: ImageView? = null
    private var mediaControlsRow: LinearLayout? = null
    private var torchBtn: TextView? = null
    private var timerBtn: TextView? = null
    private var homeBarView: View? = null

    private var isExpanded = false
    private var torchOn = false
    private var screenOn = true
    private var lastNotifPkg: String? = null
    private var currentTrackTitle: String = ""
    private var currentTrackArtist: String = ""
    private var timerRemainingSec: Int = 0

    private var eqAnimator: ValueAnimator? = null
    private var lastEqUpdateMs = 0L
    private var lastBatteryReadMs = 0L
    private var cachedBatteryPct = -1
    private var cachedCharging = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoCollapseRunnable = Runnable { setExpanded(false) }

    private val timerTicker = object : Runnable {
        override fun run() {
            if (timerRemainingSec <= 0) {
                timerBtn?.text = "⏱ 5м"
                updateBatteryBadge()
                showTransientBanner("⏱ Таймер завершён", "Время вышло", null)
                tapticTap(28)
                return
            }
            timerRemainingSec--
            if (screenOn) {
                val min = timerRemainingSec / 60
                val sec = timerRemainingSec % 60
                collapsedStatusText?.text = String.format(Locale.US, "⏱%d:%02d", min, sec)
            }
            mainHandler.postDelayed(this, 1000)
        }
    }

    private val screenAndPowerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    stopEqAnimation()
                    setExpanded(false, animate = false)
                    islandRoot?.visibility = View.GONE
                    homeBarView?.visibility = View.GONE
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    screenOn = true
                    val cfg = WidgetPrefs.load(this@AuraOverlayService)
                    if (cfg.islandEnabled) {
                        islandRoot?.visibility = View.VISIBLE
                        updateBatteryBadge()
                        refreshMusicVisualState()
                    }
                    if (cfg.homeBarEnabled) {
                        homeBarView?.visibility = View.VISIBLE
                    }
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    tapticTap(18)
                    updateBatteryBadge(force = true)
                    showTransientBanner("⚡ Зарядка подключена", "Питание от сети", null)
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    updateBatteryBadge(force = true)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startSilentForeground()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        registerReceiver(screenAndPowerReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val cfg = WidgetPrefs.load(this)
        if (!cfg.islandEnabled && !cfg.homeBarEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        syncOverlays(cfg)

        when (intent?.action) {
            ACTION_NOTIF_POSTED -> {
                val pkg = intent.getStringExtra("pkg")
                val app = intent.getStringExtra("app").orEmpty()
                val title = intent.getStringExtra("title").orEmpty()
                val text = intent.getStringExtra("text").orEmpty()
                val header = if (title.isNotEmpty()) "$app • $title" else app
                tapticTap(12)
                showTransientBanner(header, text.ifEmpty { "Новое уведомление" }, pkg)
            }
            ACTION_MEDIA_UPDATE -> {
                currentTrackTitle = intent.getStringExtra("title").orEmpty()
                currentTrackArtist = intent.getStringExtra("text").orEmpty()
                refreshMusicVisualState()
            }
            ACTION_START_TIMER -> {
                val sec = intent.getIntExtra("seconds", 300)
                startOrToggleTimer(sec)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(autoCollapseRunnable)
        mainHandler.removeCallbacks(timerTicker)
        stopEqAnimation()
        try { unregisterReceiver(screenAndPowerReceiver) } catch (_: Exception) {}
        removeIsland()
        removeHomeBar()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startSilentForeground() {
        val channelId = "auraos_overlay_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            channelId,
            "AuraOS Island & Home Bar",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }
        nm.createNotificationChannel(ch)

        val openApp = PendingIntent.getActivity(
            this,
            201,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = Notification.Builder(this, channelId)
            .setContentTitle("AuraOS v3.2.0 активен")
            .setContentText("Dynamic Island (iOS/Nothing/Pixel) и Home Bar")
            .setSmallIcon(R.drawable.ic_gemini_sparkle)
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()

        startForeground(101, notif)
    }

    private fun syncOverlays(cfg: WidgetConfig) {
        if (cfg.islandEnabled) {
            if (islandRoot == null) createIsland()
            applyIslandTheme(cfg)
            islandRoot?.visibility = View.VISIBLE
            updateBatteryBadge()
            refreshMusicVisualState()
        } else {
            stopEqAnimation()
            removeIsland()
        }

        if (cfg.homeBarEnabled) {
            if (homeBarView == null) createHomeBar()
            homeBarView?.visibility = View.VISIBLE
        } else {
            removeHomeBar()
        }
    }

    private fun applyIslandTheme(cfg: WidgetConfig) {
        val root = islandRoot ?: return
        when (cfg.islandStyle) {
            "nothing" -> {
                root.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(24).toFloat()
                    setColor(Color.parseColor("#0C0D10"))
                    setStroke(dp(1), Color.parseColor("#59FFFFFF"))
                }
            }
            "pixel" -> {
                val accent = try { Color.parseColor(cfg.accent) } catch (_: Exception) { Color.parseColor("#8AB4F8") }
                root.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(24).toFloat()
                    setColor(Color.parseColor("#181D26"))
                    setStroke(dp(1.2f), Color.argb(145, Color.red(accent), Color.green(accent), Color.blue(accent)))
                }
            }
            else -> root.setBackgroundResource(R.drawable.bg_island_capsule)
        }
    }

    private fun createIsland() {
        val wm = windowManager ?: return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_island_capsule)
            elevation = dp(14).toFloat()
            clipChildren = true
        }

        val collapsed = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(dp(148), dp(32))
        }

        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_gemini_sparkle)
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16))
        }
        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        val eqBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(0, 0, dp(4), 0)
        }
        val barColors = arrayOf("#FA586A", "#8AB4F8", "#30D158", "#FF9F0A")
        val bars = barColors.map { hex ->
            View(this).apply {
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(hex))
                    cornerRadius = dp(2).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(dp(2.5f), dp(10)).apply {
                    marginStart = dp(2)
                }
            }.also { eqBox.addView(it) }
        }
        eqContainer = eqBox
        eqBars = bars

        val statusTxt = TextView(this).apply {
            text = "86%"
            setTextColor(Color.parseColor("#E5FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
        }

        collapsed.addView(icon)
        collapsed.addView(spacer)
        collapsed.addView(eqBox)
        collapsed.addView(statusTxt)
        collapsedStatusText = statusTxt

        val expanded = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(dp(336), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener {
                val pkg = lastNotifPkg
                if (!pkg.isNullOrBlank()) {
                    setExpanded(false)
                    try {
                        packageManager.getLaunchIntentForPackage(pkg)?.let {
                            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(it)
                        }
                    } catch (_: Exception) {}
                }
            }
        }
        val expIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_gemini_sparkle)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
        }
        expandedIconView = expIcon

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleTxt = TextView(this).apply {
            text = "Gemini • Островок"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val subTxt = TextView(this).apply {
            text = "Нажми «Спросить Gemini»"
            setTextColor(Color.parseColor("#A6FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(titleTxt)
        textCol.addView(subTxt)
        expandedTitleText = titleTxt
        expandedSubText = subTxt

        val expBat = TextView(this).apply {
            text = "86%"
            setTextColor(Color.parseColor("#30D158"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(10), 0)
        }
        expandedBatteryText = expBat

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#99FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(6), dp(2), dp(6), dp(2))
            setOnClickListener {
                tapticTap(12)
                setExpanded(false)
            }
        }
        headerRow.addView(expIcon)
        headerRow.addView(textCol)
        headerRow.addView(expBat)
        headerRow.addView(closeBtn)

        val mediaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(0, dp(10), 0, 0)
        }
        mediaRow.addView(makePillButton("⏮") {
            tapticTap(14)
            AuraNotificationListener.sendMediaAction(this, 1)
        }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8) })
        mediaRow.addView(makePillButton("⏯ Пауза / Пуск") {
            tapticTap(14)
            AuraNotificationListener.sendMediaAction(this, 2)
        }.apply { (layoutParams as LinearLayout.LayoutParams).apply { weight = 1.6f; marginEnd = dp(8) } })
        mediaRow.addView(makePillButton("⏭") {
            tapticTap(14)
            AuraNotificationListener.sendMediaAction(this, 3)
        })
        mediaControlsRow = mediaRow

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }

        val askGeminiBtn = TextView(this).apply {
            text = "✦ Gemini"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_gemini_pill)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                tapticTap(16)
                setExpanded(false)
                launchGemini()
            }
        }

        val voiceBtn = makePillButton("Голос") {
            tapticTap(14)
            setExpanded(false)
            launchVoiceAssistant()
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(6)
        }

        val timer = makePillButton("⏱ 5м") {
            tapticTap(14)
            startOrToggleTimer(300)
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(6)
        }
        timerBtn = timer

        val torch = makePillButton("Фонарь") {
            tapticTap(14)
            toggleTorch()
        }
        torchBtn = torch

        actionsRow.addView(askGeminiBtn)
        actionsRow.addView(voiceBtn)
        actionsRow.addView(timer)
        actionsRow.addView(torch)

        expanded.addView(headerRow)
        expanded.addView(mediaRow)
        expanded.addView(actionsRow)

        root.addView(collapsed)
        root.addView(expanded)

        collapsed.setOnClickListener {
            tapticTap(14)
            lastNotifPkg = null
            if (currentTrackTitle.isNotEmpty()) {
                expandedTitleText?.text = currentTrackTitle
                expandedSubText?.text = currentTrackArtist.ifEmpty { "Сейчас играет" }
            } else {
                expandedTitleText?.text = "Gemini • Островок"
                expandedSubText?.text = "Таймер, плеер и быстрый вызов"
            }
            expandedIconView?.setImageResource(R.drawable.ic_gemini_sparkle)
            refreshMusicVisualState()
            setExpanded(true)
        }
        collapsed.setOnLongClickListener {
            tapticTap(22)
            launchGemini()
            true
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(6)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        root.setOnTouchListener { _, event ->
            if (isExpanded && event.action == MotionEvent.ACTION_OUTSIDE) {
                setExpanded(false)
            }
            false
        }

        wm.addView(root, params)
        islandRoot = root
        islandCollapsed = collapsed
        islandExpanded = expanded
    }

    private fun startOrToggleTimer(seconds: Int) {
        mainHandler.removeCallbacks(timerTicker)
        if (timerRemainingSec > 0) {
            timerRemainingSec = 0
            timerBtn?.text = "⏱ 5м"
            updateBatteryBadge()
        } else {
            timerRemainingSec = seconds
            timerBtn?.text = "Стоп"
            mainHandler.post(timerTicker)
        }
    }

    private fun tapticTap(ms: Long) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vib.vibrate(VibrationEffect.createOneShot(ms, 195))
        } catch (_: Exception) {}
    }

    private fun makePillButton(label: String, onClick: (View) -> Unit): TextView {
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#26FFFFFF"))
            cornerRadius = dp(18).toFloat()
        }
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = bg
            setPadding(dp(8), dp(9), dp(8), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onClick(it) }
        }
    }

    private fun setExpanded(expand: Boolean, animate: Boolean = true) {
        mainHandler.removeCallbacks(autoCollapseRunnable)
        val root = islandRoot
        if (animate && root != null) {
            val trans = AutoTransition().apply {
                duration = 280
                interpolator = OvershootInterpolator(0.85f)
            }
            TransitionManager.beginDelayedTransition(root, trans)
        }
        isExpanded = expand
        islandCollapsed?.visibility = if (expand) View.GONE else View.VISIBLE
        islandExpanded?.visibility = if (expand) View.VISIBLE else View.GONE
        if (expand) {
            updateBatteryBadge()
            mainHandler.postDelayed(autoCollapseRunnable, 9000)
        }
    }

    private fun showTransientBanner(title: String, sub: String, pkg: String?) {
        if (islandRoot == null) return
        lastNotifPkg = pkg
        expandedTitleText?.text = title
        expandedSubText?.text = sub
        if (!pkg.isNullOrBlank()) {
            val bmp = AppHelper.loadSquircleIcon(this, pkg, "", WidgetPrefs.load(this).iconPack, 64)
            if (bmp != null) expandedIconView?.setImageBitmap(bmp)
            else expandedIconView?.setImageResource(R.drawable.ic_gemini_sparkle)
        } else {
            expandedIconView?.setImageResource(R.drawable.ic_gemini_sparkle)
        }
        setExpanded(true, animate = true)
        mainHandler.removeCallbacks(autoCollapseRunnable)
        mainHandler.postDelayed(autoCollapseRunnable, 3800)
    }

    private fun refreshMusicVisualState() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val audioActive = am.isMusicActive && screenOn
        if (!audioActive) {
            currentTrackTitle = ""
            currentTrackArtist = ""
        }
        // Only animate equalizer when a real media track is playing (never burn 120Hz overlay redraws on game SFX)
        val hasRealMedia = audioActive && currentTrackTitle.isNotEmpty()
        eqContainer?.visibility = if (hasRealMedia) View.VISIBLE else View.GONE
        collapsedStatusText?.visibility = if (hasRealMedia && timerRemainingSec <= 0) View.GONE else View.VISIBLE
        mediaControlsRow?.visibility = if (hasRealMedia || currentTrackTitle.isNotEmpty()) View.VISIBLE else View.GONE

        if (hasRealMedia) startEqAnimation() else stopEqAnimation()
    }

    private fun startEqAnimation() {
        if (eqAnimator != null) return
        lastEqUpdateMs = 0L
        eqAnimator = ValueAnimator.ofFloat(0f, 6.283f).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val now = System.currentTimeMillis()
                if (now - lastEqUpdateMs < 80L) return@addUpdateListener // ~12 FPS for minimal battery drain
                lastEqUpdateMs = now
                val t = anim.animatedValue as Float
                eqBars.forEachIndexed { idx, bar ->
                    val scale = 0.45f + 0.55f * ((sin((t + idx * 1.3f).toDouble()).toFloat() + 1f) * 0.5f)
                    bar.scaleY = scale
                }
            }
            start()
        }
    }

    private fun stopEqAnimation() {
        eqAnimator?.cancel()
        eqAnimator = null
    }

    private fun updateBatteryBadge(force: Boolean = false) {
        if (timerRemainingSec > 0 || !screenOn) return
        val now = System.currentTimeMillis()
        if (force || cachedBatteryPct < 0 || now - lastBatteryReadMs > 15_000L) {
            lastBatteryReadMs = now
            val batIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            cachedBatteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 85
            val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            cachedCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }

        val label = if (cachedCharging) "⚡$cachedBatteryPct%" else "$cachedBatteryPct%"
        collapsedStatusText?.text = label
        expandedBatteryText?.text = label
    }

    private fun launchGemini() {
        val candidates = listOf(
            packageManager.getLaunchIntentForPackage("com.google.android.apps.bard"),
            Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        for (intent in candidates) {
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    startActivity(intent)
                    return
                } catch (_: Exception) {}
            }
        }
    }

    private fun launchVoiceAssistant() {
        try {
            val intent = Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (_: Exception) {
            launchGemini()
        }
    }

    private fun toggleTorch() {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull() ?: return
            torchOn = !torchOn
            cm.setTorchMode(camId, torchOn)
            torchBtn?.text = if (torchOn) "Выкл." else "Фонарь"
        } catch (_: Exception) {}
    }

    private fun createHomeBar() {
        val wm = windowManager ?: return
        val bar = View(this).apply {
            setBackgroundResource(R.drawable.bg_ios_home_pill)
        }
        val params = WindowManager.LayoutParams(
            dp(138),
            dp(5),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(7)
        }
        wm.addView(bar, params)
        homeBarView = bar
    }

    private fun removeIsland() {
        islandRoot?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
        islandRoot = null
        islandCollapsed = null
        islandExpanded = null
    }

    private fun removeHomeBar() {
        homeBarView?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
        homeBarView = null
    }

    private fun dp(value: Number): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
