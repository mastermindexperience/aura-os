package com.auraos.customizer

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
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class AuraOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var islandRoot: LinearLayout? = null
    private var islandCollapsed: LinearLayout? = null
    private var islandExpanded: LinearLayout? = null
    private var collapsedStatusText: TextView? = null
    private var expandedBatteryText: TextView? = null
    private var torchBtn: TextView? = null
    private var homeBarView: View? = null

    private var isExpanded = false
    private var torchOn = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoCollapseRunnable = Runnable { setExpanded(false) }

    private val screenAndPowerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    setExpanded(false)
                    islandRoot?.visibility = View.GONE
                    homeBarView?.visibility = View.GONE
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    val cfg = WidgetPrefs.load(this@AuraOverlayService)
                    if (cfg.islandEnabled) {
                        islandRoot?.visibility = View.VISIBLE
                        updateBatteryBadge()
                    }
                    if (cfg.homeBarEnabled) {
                        homeBarView?.visibility = View.VISIBLE
                    }
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    updateBatteryBadge(forceBanner = "⚡ Зарядка")
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    updateBatteryBadge()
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
        return START_STICKY
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(autoCollapseRunnable)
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
            .setContentTitle("AuraOS активен")
            .setContentText("Островок Gemini и панель iOS")
            .setSmallIcon(R.drawable.ic_gemini_sparkle)
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()

        startForeground(101, notif)
    }

    private fun syncOverlays(cfg: WidgetConfig) {
        if (cfg.islandEnabled) {
            if (islandRoot == null) createIsland()
            islandRoot?.visibility = View.VISIBLE
            updateBatteryBadge()
        } else {
            removeIsland()
        }

        if (cfg.homeBarEnabled) {
            if (homeBarView == null) createHomeBar()
            homeBarView?.visibility = View.VISIBLE
        } else {
            removeHomeBar()
        }
    }

    private fun createIsland() {
        val wm = windowManager ?: return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_island_capsule)
            elevation = dp(12).toFloat()
            clipChildren = true
        }

        // Collapsed compact pill around Infinix Note 30 Pro punch-hole
        val collapsed = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(dp(132), dp(30))
        }

        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_gemini_sparkle)
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15))
        }
        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        val statusTxt = TextView(this).apply {
            text = "86%"
            setTextColor(Color.parseColor("#D9FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        collapsed.addView(icon)
        collapsed.addView(spacer)
        collapsed.addView(statusTxt)
        collapsedStatusText = statusTxt

        // Expanded Gemini Island panel
        val expanded = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(dp(320), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val expIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_gemini_sparkle)
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
        }
        val titleTxt = TextView(this).apply {
            text = "Gemini • Островок"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val expBat = TextView(this).apply {
            text = "86%"
            setTextColor(Color.parseColor("#30D158"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(10), 0)
        }
        expandedBatteryText = expBat

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#99FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(6), dp(2), dp(6), dp(2))
            setOnClickListener { setExpanded(false) }
        }
        headerRow.addView(expIcon)
        headerRow.addView(titleTxt)
        headerRow.addView(expBat)
        headerRow.addView(closeBtn)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, 0)
        }

        val askGeminiBtn = TextView(this).apply {
            text = "✦ Спросить Gemini"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_gemini_pill)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                setExpanded(false)
                launchGemini()
            }
        }

        val voiceBtn = makePillButton("Голос") {
            setExpanded(false)
            launchVoiceAssistant()
        }
        (voiceBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8)

        val torch = makePillButton("Фонарь") {
            toggleTorch()
        }
        torchBtn = torch

        actionsRow.addView(askGeminiBtn)
        actionsRow.addView(voiceBtn)
        actionsRow.addView(torch)

        expanded.addView(headerRow)
        expanded.addView(actionsRow)

        root.addView(collapsed)
        root.addView(expanded)

        collapsed.setOnClickListener { setExpanded(true) }
        collapsed.setOnLongClickListener {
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
            if (isExpanded && event.action == android.view.MotionEvent.ACTION_OUTSIDE) {
                setExpanded(false)
            }
            false
        }

        wm.addView(root, params)
        islandRoot = root
        islandCollapsed = collapsed
        islandExpanded = expanded
    }

    private fun makePillButton(label: String, onClick: () -> Unit): TextView {
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#26FFFFFF"))
            cornerRadius = dp(18).toFloat()
        }
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = bg
            setPadding(dp(10), dp(9), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onClick() }
        }
    }

    private fun setExpanded(expand: Boolean) {
        mainHandler.removeCallbacks(autoCollapseRunnable)
        isExpanded = expand
        islandCollapsed?.visibility = if (expand) View.GONE else View.VISIBLE
        islandExpanded?.visibility = if (expand) View.VISIBLE else View.GONE
        if (expand) {
            updateBatteryBadge()
            mainHandler.postDelayed(autoCollapseRunnable, 10000)
        }
    }

    private fun updateBatteryBadge(forceBanner: String? = null) {
        val batIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 85
        val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val compact = if (charging) "⚡$pct%" else "$pct%"
        collapsedStatusText?.text = compact
        expandedBatteryText?.text = if (forceBanner != null) "$forceBanner • $pct%" else "$pct%"
        if (forceBanner != null && islandRoot != null) {
            setExpanded(true)
            mainHandler.removeCallbacks(autoCollapseRunnable)
            mainHandler.postDelayed(autoCollapseRunnable, 3200)
        }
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

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
