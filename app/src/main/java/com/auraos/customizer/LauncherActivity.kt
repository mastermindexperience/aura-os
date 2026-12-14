package com.auraos.customizer

import android.app.Activity
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.OverScroller
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

class LauncherActivity : Activity() {

    private val bgExecutor = Executors.newSingleThreadExecutor()
    private val uiHandler = Handler(Looper.getMainLooper())

    private lateinit var rootFrame: FrameLayout
    private lateinit var pager: IosSnapPager
    private lateinit var dockContainer: LinearLayout
    private lateinit var dotsContainer: LinearLayout
    private lateinit var spotlightOverlay: FrameLayout
    private lateinit var spotlightBox: LinearLayout
    private lateinit var spotlightSearchInput: EditText
    private lateinit var controlCenterOverlay: FrameLayout
    private lateinit var lockscreenOverlay: FrameLayout

    private var allApps: List<LauncherAppInfo> = emptyList()
    private val liveClockViews = mutableListOf<ImageView>()
    private val lessonsCardViews = mutableListOf<View>()
    private var isForegroundResumed = false
    private var currentPage = 1 // 0 = Today View, 1 = Home iOS, 2..N-2 = Apps, N-1 = App Library
    private var torchOn = false
    private var lastConfigSig = ""
    private var lastAppsSig = ""
    private var lastLessonsMinuteKey = ""
    private var lastWallpaperCheckMs = 0L

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            AppHelper.clearCache()
            reloadDesktop(force = true)
        }
    }

    private val timeTickReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshAllLessonsCards(force = true)
            WidgetRenderer.refreshAll(this@LauncherActivity)
        }
    }

    private val liveClockTick = object : Runnable {
        override fun run() {
            if (!isForegroundResumed) return
            val overlayBlocking =
                (::spotlightOverlay.isInitialized && spotlightOverlay.visibility == View.VISIBLE) ||
                    (::controlCenterOverlay.isInitialized && controlCenterOverlay.visibility == View.VISIBLE) ||
                    (::lockscreenOverlay.isInitialized && lockscreenOverlay.visibility == View.VISIBLE)
            if (!overlayBlocking && liveClockViews.any { it.isAttachedToWindow && it.isShown }) {
                val cfgNow = WidgetPrefs.load(this@LauncherActivity)
                val bmp = IosIconPack.renderLiveClock(112, cfgNow.iconPack, cfgNow.accent)
                for (iv in liveClockViews) {
                    if (iv.isAttachedToWindow && iv.isShown) {
                        iv.setImageBitmap(bmp)
                    }
                }
            }
            if (!overlayBlocking) refreshAllLessonsCards(force = false)
            uiHandler.postDelayed(this, 1000L)
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )

        rootFrame = FrameLayout(this)

        pager = IosSnapPager(
            context = this,
            onPageChanged = { newPage ->
                currentPage = newPage
                updateDots()
            },
            onSwipeDown = { startX ->
                val curW = pager.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
                if (startX > curW * 0.55f) showControlCenter(true)
                else showSpotlight(true)
            }
        )
        rootFrame.addView(
            pager,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val bottomChrome = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), 0, dp(16), dp(22))
        }

        val searchControlBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        }

        val spotlightChip = makeGlassChip("⌕ Поиск") { showSpotlight(true) }
        dotsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(14), 0)
        }
        val ccChip = makeGlassChip("⌘ Пункт") { showControlCenter(true) }

        searchControlBar.addView(spotlightChip)
        searchControlBar.addView(dotsContainer)
        searchControlBar.addView(ccChip)

        dockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(82)
            )
        }

        bottomChrome.addView(searchControlBar)
        bottomChrome.addView(dockContainer)

        rootFrame.addView(
            bottomChrome,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        spotlightOverlay = buildSpotlightOverlay()
        controlCenterOverlay = buildControlCenterOverlay()
        lockscreenOverlay = buildLockscreenOverlay()
        rootFrame.addView(spotlightOverlay)
        rootFrame.addView(controlCenterOverlay)
        rootFrame.addView(lockscreenOverlay)

        setContentView(rootFrame)
        AppHelper.clearCache()
        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageChangeReceiver, pkgFilter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(packageChangeReceiver, pkgFilter)
        }
        reloadDesktop(force = true)
        if (intent?.getBooleanExtra("open_schedule", false) == true) {
            uiHandler.postDelayed({ showScheduleSheet() }, 180L)
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent?.getBooleanExtra("open_schedule", false) == true) {
            uiHandler.post { showScheduleSheet() }
        }
    }

    override fun onResume() {
        super.onResume()
        if (requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        isForegroundResumed = true
        registerReceiver(timeTickReceiver, IntentFilter(Intent.ACTION_TIME_TICK))
        reloadDesktop(force = false)
        refreshAllLessonsCards(force = true)
        uiHandler.removeCallbacks(liveClockTick)
        uiHandler.post(liveClockTick)
        val now = System.currentTimeMillis()
        if (now - lastWallpaperCheckMs > 60_000L) {
            lastWallpaperCheckMs = now
            val cfg = WidgetPrefs.load(this)
            if (cfg.autoKeepWallpaper && !RootBridge.isTendiesWallpaperActive(this)) {
                bgExecutor.execute { RootBridge.ensureTendiesWallpaper(this@LauncherActivity, forceSet = false) }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.orientation != Configuration.ORIENTATION_PORTRAIT) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        pager.post { pager.jumpToPage(currentPage) }
    }

    override fun onPause() {
        isForegroundResumed = false
        try { unregisterReceiver(timeTickReceiver) } catch (_: Exception) {}
        uiHandler.removeCallbacks(liveClockTick)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            lockscreenOverlay.visibility == View.VISIBLE -> showLockscreen(false)
            spotlightOverlay.visibility == View.VISIBLE -> showSpotlight(false)
            controlCenterOverlay.visibility == View.VISIBLE -> showControlCenter(false)
            currentPage != 1 -> pager.smoothSnapTo(1)
        }
    }

    override fun onDestroy() {
        isForegroundResumed = false
        try { unregisterReceiver(packageChangeReceiver) } catch (_: Exception) {}
        uiHandler.removeCallbacks(liveClockTick)
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == BluetoothRescueSheet.REQ_BT_PERMISSIONS) {
            if (BluetoothRescueSheet.missingPermissions(this).isEmpty()) {
                openBluetoothRescueSheet()
            } else {
                Toast.makeText(this, "Нужны разрешения Bluetooth и Геолокации", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openBluetoothRescueSheet() {
        BluetoothRescueSheet.show(
            activity = this,
            rootFrame = rootFrame,
            dp = { dp(it) },
            makeChip = { label, onClick -> makeGlassChip(label, onClick) }
        )
    }

    private fun reloadDesktop(force: Boolean) {
        val cfg = WidgetPrefs.load(this)
        val dimAlpha = (cfg.wallpaperDim * 255 / 100).coerceIn(0, 170)
        rootFrame.setBackgroundColor(Color.argb(dimAlpha, 0, 0, 0))
        val sig = cfg.toJson()

        bgExecutor.execute {
            val rawApps = AppHelper.getLauncherApps(this)
            val apps = rawApps.map { app ->
                val custom = cfg.customLabels[app.pkg]
                if (!custom.isNullOrBlank()) app.copy(label = custom) else app
            }
            val appsSig = apps.joinToString("|") { "${it.pkg}:${it.label}" }
            if (!force && sig == lastConfigSig && appsSig == lastAppsSig) return@execute
            lastConfigSig = sig
            lastAppsSig = appsSig

            for (app in apps) {
                AppHelper.loadSquircleIcon(this, app.pkg, app.label, cfg.iconPack, 112, cfg.accent)
            }
            for (pkg in cfg.dockApps) {
                val lbl = apps.firstOrNull { it.pkg == pkg }?.label ?: ""
                AppHelper.loadSquircleIcon(this, pkg, lbl, cfg.iconPack, 112, cfg.accent)
            }
            uiHandler.post {
                allApps = apps
                liveClockViews.clear()
                lessonsCardViews.clear()
                renderPages(cfg)
                renderDock(cfg)
                pager.jumpToPage(currentPage.coerceIn(0, (pager.childCount - 1).coerceAtLeast(0)))
                updateDots()
                if (isForegroundResumed) {
                    uiHandler.removeCallbacks(liveClockTick)
                    uiHandler.post(liveClockTick)
                }
            }
        }
    }

    private fun renderPages(cfg: WidgetConfig) {
        pager.removeAllViews()
        val dockSet = cfg.dockApps.toSet()
        val hiddenSet = cfg.hiddenApps.toSet()
        val desktopApps = allApps.filter { it.pkg !in dockSet && it.pkg !in hiddenSet }

        // Page 0: Today View
        pager.addView(buildTodayViewPage(cfg))

        // Page 1: Home Page (Header Widget + Clock/Calendar 2x2, Уроки, First row apps)
        val cols = cfg.gridCols.coerceIn(4, 5)
        val firstRowApps = desktopApps.take(cols)
        pager.addView(buildMainHomePage(cfg, firstRowApps))

        // Page 2+: App pages (4x4 = 16 or 5x4 = 20 icons per page so rows never clip behind Dock)
        val remaining = desktopApps.drop(cols)
        val chunks = if (remaining.isEmpty()) emptyList() else remaining.chunked(cols * 4)
        for (chunk in chunks) {
            pager.addView(buildAppsOnlyPage(cfg, chunk))
        }

        // Last Page: App Library
        pager.addView(buildAppLibraryPage(cfg))

        currentPage = currentPage.coerceIn(0, pager.childCount - 1)
        updateDots()
    }

    private fun buildTodayViewPage(cfg: WidgetConfig): View {
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(48), dp(16), dp(150))
        }

        col.addView(TextView(this).apply {
            text = "Виджеты"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, 0, dp(14))
        })

        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        topRow.addView(wrapWithCaption(buildNativeClockCard(cfg), "Clock", dp(164)).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(14) }
        })
        topRow.addView(wrapWithCaption(buildNativeCalendarCard(cfg), "Calendar", dp(164)).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        col.addView(topRow)

        col.addView(wrapWithCaption(buildNativeLessonsCard(), "Уроки", dp(148)).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        })

        col.addView(wrapWithCaption(buildNativeStackCard(cfg), "MD Clock", dp(128)).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        })

        col.addView(wrapWithCaption(buildNativeBatteryTelemetryCard(cfg), "Batteries", dp(128)).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        })

        col.addView(makeActionCard("🎧 Сканер BT / Прямой коннект", "Ловит скрытые наушники и подключает напрямую по MAC (${BluetoothRescueSheet.DEFAULT_MAC})") {
            openBluetoothRescueSheet()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        })

        col.addView(makeActionCard("🔒 Экран блокировки iOS", "Часы с глубиной, дата и быстрый фонарик/камера") {
            showLockscreen(true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        })

        col.addView(makeActionCard("✦ Связь с ИИ-Наставником", "Чат на телефоне (Gemini), Rust или удалённый вход на ПК") {
            showAiConnectSheet()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        })

        col.addView(makeActionCard("⚙ Студия AuraOS", "Темы Liquid Glass, иконки, скрытые программы и Root-твики") {
            startActivity(Intent(this, MainActivity::class.java))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        })

        scroll.addView(col)
        return scroll
    }

    private fun buildMainHomePage(cfg: WidgetConfig, apps: List<LauncherAppInfo>): View {
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(42), dp(16), dp(140))
        }

        buildHeaderWidget(cfg)?.let { hdr ->
            col.addView(hdr, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
        }

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8))
        }
        row1.addView(wrapWithCaption(buildNativeClockCard(cfg), "Clock", dp(142)).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(14) }
        })
        row1.addView(wrapWithCaption(buildNativeCalendarCard(cfg), "Calendar", dp(142)).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        col.addView(row1)

        col.addView(wrapWithCaption(buildNativeLessonsCard(), "Уроки", dp(146)).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        })

        if (apps.isNotEmpty()) {
            col.addView(buildAppGrid(cfg, apps))
        }
        scroll.addView(col)
        return scroll
    }

    private fun buildAppsOnlyPage(cfg: WidgetConfig, apps: List<LauncherAppInfo>): View {
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(50), dp(16), dp(140))
        }
        col.addView(buildAppGrid(cfg, apps))
        scroll.addView(col)
        return scroll
    }

    private fun buildAppLibraryPage(cfg: WidgetConfig): View {
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(48), dp(16), dp(150))
        }

        col.addView(TextView(this).apply {
            text = "Библиотека приложений"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, 0, dp(14))
        })

        val hiddenSet = cfg.hiddenApps.toSet()
        val grouped = allApps.filter { it.pkg !in hiddenSet }.groupBy { it.category }
        for ((cat, list) in grouped) {
            val catBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_widget_liquid_glass)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            catBox.addView(TextView(this).apply {
                text = "$cat (${list.size})"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), 0, 0, dp(8))
            })
            catBox.addView(buildAppGrid(cfg, list))
            col.addView(catBox)
        }

        scroll.addView(col)
        return scroll
    }

    private fun buildHeaderWidget(cfg: WidgetConfig): View? {
        if (cfg.headerWidget == "none") return null
        val cal = Calendar.getInstance()
        val tel = TelemetryHelper.collect(this, includeRootCheck = false)
        val days = arrayOf("Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")
        val months = arrayOf("янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")
        val dateText = "${days[cal.get(Calendar.DAY_OF_WEEK) - 1]}, ${cal.get(Calendar.DAY_OF_MONTH)} ${months[cal.get(Calendar.MONTH)]}"

        return when (cfg.headerWidget) {
            "pixel_glance" -> {
                LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(4), dp(2), dp(4), dp(2))
                    setOnClickListener { showScheduleSheet() }
                    addView(TextView(this@LauncherActivity).apply {
                        text = "$dateText  •  🔋 ${tel.batteryPct}%"
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                        typeface = Typeface.DEFAULT_BOLD
                        setShadowLayer(6f, 0f, 2f, Color.parseColor("#88000000"))
                    })
                    addView(TextView(this@LauncherActivity).apply {
                        text = cfg.note.ifBlank { "${tel.batteryTemp}°C • RAM ${tel.ramPct}% • Нажми для расписания" }
                        setTextColor(Color.parseColor("#D9FFFFFF"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setShadowLayer(5f, 0f, 1.5f, Color.parseColor("#88000000"))
                    })
                }
            }
            "nothing_matrix" -> {
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(20).toFloat()
                        setColor(Color.parseColor("#D80D0E12"))
                        setStroke(dp(1), Color.parseColor("#44FFFFFF"))
                    }
                    setOnClickListener { showControlCenter(true) }
                    addView(View(this@LauncherActivity).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(10) }
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(Color.parseColor("#FF2A36"))
                        }
                    })
                    addView(TextView(this@LauncherActivity).apply {
                        text = "NOTHING  •  $dateText"
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        typeface = Typeface.DEFAULT_BOLD
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    addView(TextView(this@LauncherActivity).apply {
                        text = "${tel.batteryPct}%  |  RAM ${tel.ramPct}%"
                        setTextColor(Color.parseColor("#B8FFFFFF"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    })
                }
            }
            else -> null
        }
    }

    private fun buildAppGrid(cfg: WidgetConfig, apps: List<LauncherAppInfo>): GridLayout {
        val grid = GridLayout(this).apply {
            columnCount = cfg.gridCols.coerceIn(4, 5)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val iconPx = dp(cfg.iconSizeDp.coerceIn(48, 68))
        val isClockPack = cfg.iconPack in listOf("ios15", "ios26", "nothing", "pixel")
        for (app in apps) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(3), dp(4), dp(3), if (cfg.hideIconLabels) dp(6) else dp(8))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                setOnClickListener { launchPackage(app.pkg, it) }
                setOnLongClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    showAppContextMenu(app.pkg, app.label)
                    true
                }
            }

            val iv = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(iconPx, iconPx)
                scaleType = ImageView.ScaleType.FIT_CENTER
                if (isClockPack && IosIconPack.isClockIcon(app.pkg, app.label)) {
                    setImageBitmap(IosIconPack.renderLiveClock(112, cfg.iconPack, cfg.accent))
                    liveClockViews.add(this)
                } else {
                    val bmp = AppHelper.loadSquircleIcon(this@LauncherActivity, app.pkg, app.label, cfg.iconPack, 112, cfg.accent)
                    if (bmp != null) setImageBitmap(bmp)
                }
            }

            item.addView(iv)
            if (!cfg.hideIconLabels) {
                val tv = TextView(this).apply {
                    text = app.label
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (cfg.gridCols >= 5) 10.5f else 11.5f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    setPadding(0, dp(4), 0, 0)
                }
                item.addView(tv)
            }
            grid.addView(item)
        }
        return grid
    }

    private fun renderDock(cfg: WidgetConfig) {
        dockContainer.removeAllViews()
        if (cfg.dockStyle == "hidden") {
            dockContainer.visibility = View.GONE
            return
        }
        dockContainer.visibility = View.VISIBLE
        val lp = dockContainer.layoutParams as? LinearLayout.LayoutParams
        if (lp != null) {
            if (cfg.dockStyle == "floating") {
                lp.marginStart = dp(18)
                lp.marginEnd = dp(18)
                lp.height = dp(76)
            } else {
                lp.marginStart = 0
                lp.marginEnd = 0
                lp.height = dp(82)
            }
            dockContainer.layoutParams = lp
        }
        when (cfg.dockTheme) {
            "glass_light" -> dockContainer.setBackgroundResource(R.drawable.bg_dock_ios_light)
            "glass_dark" -> dockContainer.setBackgroundResource(R.drawable.bg_dock_ios_dark)
            "oled" -> dockContainer.setBackgroundResource(R.drawable.bg_widget_oled)
            "sunset" -> dockContainer.setBackgroundResource(R.drawable.bg_widget_sunset)
            else -> dockContainer.setBackgroundResource(R.drawable.bg_dock_liquid_glass)
        }

        val apps = cfg.dockApps.take(4)
        val iconPx = dp(cfg.iconSizeDp.coerceIn(48, 64))
        val isClockPack = cfg.iconPack in listOf("ios15", "ios26", "nothing", "pixel")
        for (pkg in apps) {
            val info = allApps.firstOrNull { it.pkg == pkg }
            val slot = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { launchPackage(pkg, it) }
                setOnLongClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    showAppContextMenu(pkg, info?.label ?: pkg)
                    true
                }
            }
            val iv = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
                scaleType = ImageView.ScaleType.FIT_CENTER
                if (isClockPack && IosIconPack.isClockIcon(pkg, info?.label ?: "")) {
                    setImageBitmap(IosIconPack.renderLiveClock(112, cfg.iconPack, cfg.accent))
                    liveClockViews.add(this)
                } else {
                    val bmp = AppHelper.loadSquircleIcon(this@LauncherActivity, pkg, info?.label ?: "", cfg.iconPack, 112, cfg.accent)
                    if (bmp != null) setImageBitmap(bmp)
                }
            }
            slot.addView(iv)
            dockContainer.addView(slot)
        }
    }

    private fun wrapWithCaption(card: View, caption: String, cardHeightPx: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardHeightPx))
            addView(TextView(this@LauncherActivity).apply {
                text = caption
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            })
        }
    }

    private fun buildNativeClockCard(cfg: WidgetConfig): View {
        val isLight = cfg.theme == "light"
        val view = layoutInflater.inflate(R.layout.widget_clock_2x2, null)
        applyWidgetBg(view, cfg.theme)
        view.setOnClickListener { startActivity(Intent(this, MainActivity::class.java)) }

        if (cfg.clockStyle == "analog") {
            view.findViewById<View>(R.id.clock_digital_wrap).visibility = View.GONE
            view.findViewById<View>(R.id.clock_analog_wrap).visibility = View.VISIBLE
            view.findViewById<View>(R.id.ac_clock_analog_dark).visibility = if (isLight) View.GONE else View.VISIBLE
            view.findViewById<View>(R.id.ac_clock_analog_light).visibility = if (isLight) View.VISIBLE else View.GONE
        } else {
            val tc = view.findViewById<TextClock>(R.id.tc_clock_time)
            tc.setTextColor(if (isLight) Color.parseColor("#111113") else Color.WHITE)
            val cal = Calendar.getInstance()
            val day = arrayOf("ВОСКРЕСЕНЬЕ", "ПОНЕДЕЛЬНИК", "ВТОРНИК", "СРЕДА", "ЧЕТВЕРГ", "ПЯТНИЦА", "СУББОТА")[cal.get(Calendar.DAY_OF_WEEK) - 1]
            view.findViewById<TextView>(R.id.tv_clock_day).apply {
                text = day
                setTextColor(Color.parseColor(cfg.accent))
            }
            view.findViewById<TextView>(R.id.tv_clock_bat).visibility = View.GONE
            view.findViewById<TextView>(R.id.tv_clock_sub).apply {
                text = cfg.note
                setTextColor(if (isLight) Color.parseColor("#636366") else Color.parseColor("#CCFFFFFF"))
            }
        }
        return view
    }

    private fun buildNativeCalendarCard(cfg: WidgetConfig): View {
        val isLight = cfg.theme == "light"
        val view = layoutInflater.inflate(R.layout.widget_calendar_2x2, null)
        applyWidgetBg(view, cfg.theme)
        view.setOnClickListener { startActivity(Intent(this, MainActivity::class.java)) }

        val cal = Calendar.getInstance()
        val dayName = arrayOf("ВОСКРЕСЕНЬЕ", "ПОНЕДЕЛЬНИК", "ВТОРНИК", "СРЕДА", "ЧЕТВЕРГ", "ПЯТНИЦА", "СУББОТА")[cal.get(Calendar.DAY_OF_WEEK) - 1]
        val monthShort = arrayOf("ЯНВ.", "ФЕВР.", "МАРТА", "АПР.", "МАЯ", "ИЮНЯ", "ИЮЛЯ", "АВГ.", "СЕНТ.", "ОКТ.", "НОЯБ.", "ДЕК.")[cal.get(Calendar.MONTH)]
        val primary = if (isLight) Color.parseColor("#111113") else Color.WHITE
        val muted = if (isLight) Color.parseColor("#636366") else Color.parseColor("#B3FFFFFF")

        view.findViewById<TextView>(R.id.tv_cal_weekday).text = dayName
        view.findViewById<TextView>(R.id.tv_cal_month).apply {
            text = monthShort
            setTextColor(muted)
        }
        view.findViewById<TextView>(R.id.tv_cal_day).apply {
            text = cal.get(Calendar.DAY_OF_MONTH).toString()
            setTextColor(primary)
        }
        view.findViewById<TextView>(R.id.tv_cal_note).apply {
            text = cfg.note.ifBlank { "Событий больше нет" }
            setTextColor(primary)
        }
        return view
    }

    private fun buildNativeLessonsCard(): View {
        val view = layoutInflater.inflate(R.layout.widget_lessons_4x2, null)
        bindLessonsCard(view)
        view.setOnClickListener { showScheduleSheet() }
        lessonsCardViews.add(view)
        return view
    }

    private fun refreshAllLessonsCards(force: Boolean) {
        val now = Calendar.getInstance()
        val key = "${now.get(Calendar.DAY_OF_YEAR)}_${now.get(Calendar.HOUR_OF_DAY)}_${now.get(Calendar.MINUTE)}"
        if (!force && key == lastLessonsMinuteKey) return
        lastLessonsMinuteKey = key
        for (v in lessonsCardViews) {
            if (v.isAttachedToWindow) {
                bindLessonsCard(v, now)
            }
        }
    }

    private fun bindLessonsCard(view: View, now: Calendar = Calendar.getInstance()) {
        val data = SchoolScheduleHelper.load(this)
        val state = SchoolScheduleHelper.computeState(now, data)
        val isLight = data.widgetTheme == "light"
        val primary = if (isLight) Color.parseColor("#111113") else Color.WHITE
        val muted = if (isLight) Color.parseColor("#636366") else Color.parseColor("#CCFFFFFF")
        val accentEyebrow = when {
            state.phase == SchedulePhase.LIVE && !isLight -> Color.parseColor("#FFD60A")
            state.phase == SchedulePhase.LIVE -> Color.parseColor("#FF9500")
            else -> muted
        }

        view.setBackgroundResource(WidgetRenderer.lessonsSurfaceRes(data.widgetTheme))

        view.findViewById<TextView>(R.id.tv_lessons_eyebrow).apply {
            text = state.eyebrow
            setTextColor(accentEyebrow)
        }
        view.findViewById<TextView>(R.id.tv_lesson_emoji).text = state.activeLesson.emoji
        view.findViewById<TextView>(R.id.tv_lesson_subject).apply {
            text = state.activeLesson.subject
            setTextColor(primary)
        }
        view.findViewById<TextView>(R.id.tv_lesson_slot).apply {
            text = "${state.activeLesson.index} урок"
            setTextColor(muted)
        }
        view.findViewById<TextView>(R.id.tv_lesson_time).apply {
            text = state.activeLesson.timeRange
            setTextColor(primary)
        }
        view.findViewById<TextView>(R.id.tv_lesson_sub).apply {
            text = state.subLine
            setTextColor(muted)
        }
        view.findViewById<TextView>(R.id.tv_lesson_dots).apply {
            text = WidgetRenderer.formatLessonsDots(state.totalLessons, state.progressDotIndex)
            setTextColor(primary)
        }
        view.findViewById<TextView>(R.id.tv_next_header).setTextColor(muted)

        val rowIds = intArrayOf(R.id.next_row_0, R.id.next_row_1, R.id.next_row_2)
        val titleIds = intArrayOf(R.id.next_title_0, R.id.next_title_1, R.id.next_title_2)
        val timeIds = intArrayOf(R.id.next_time_0, R.id.next_time_1, R.id.next_time_2)
        for (i in 0 until 3) {
            val row = view.findViewById<View>(rowIds[i])
            val item = state.upcoming.getOrNull(i)
            if (item == null) {
                row.visibility = View.GONE
            } else {
                row.visibility = View.VISIBLE
                view.findViewById<TextView>(titleIds[i]).apply {
                    text = "${item.emoji} ${item.subject}"
                    setTextColor(primary)
                }
                view.findViewById<TextView>(timeIds[i]).apply {
                    text = item.timeRange
                    setTextColor(muted)
                }
            }
        }
        view.findViewById<TextView>(R.id.tv_lessons_last_msg).apply {
            visibility = if (state.upcoming.isEmpty()) View.VISIBLE else View.GONE
            setTextColor(muted)
        }
    }

    private fun parseMinutesInput(raw: String, fallback: Int): Int {
        val parts = raw.trim().split(":")
        if (parts.size != 2) return fallback
        val h = parts[0].toIntOrNull() ?: return fallback
        val m = parts[1].toIntOrNull() ?: return fallback
        if (h !in 0..23 || m !in 0..59) return fallback
        return h * 60 + m
    }

    private fun showScheduleSheet() {
        var data = SchoolScheduleHelper.load(this)
        val liveStateNow = SchoolScheduleHelper.computeState(Calendar.getInstance(), data)
        var selectedDay = liveStateNow.activeDayOfWeek
        var editMode = false

        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#B808090E"))
            isClickable = true
            alpha = 0f
        }
        val dismiss: () -> Unit = {
            backdrop.animate().alpha(0f).setDuration(150).withEndAction {
                rootFrame.removeView(backdrop)
            }.start()
        }
        backdrop.setOnClickListener { dismiss() }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_widget_dark)
            setPadding(dp(18), dp(18), dp(18), dp(16))
            isClickable = true
            setOnClickListener { /* consume */ }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val titleTv = TextView(this).apply {
            text = "📚 Расписание уроков"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val editBtn = makeGlassChip("✏ Изменить") {}
        val closeBtn = makeGlassChip("✕") { dismiss() }
        closeBtn.apply {
            (layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = dp(6)
        }
        header.addView(titleTv)
        header.addView(editBtn)
        header.addView(closeBtn)
        card.addView(header)

        // Theme chips row
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        val themes = listOf(
            "amber_glass" to "Янтарь",
            "liquid_glass" to "Стекло",
            "sunset" to "Закат",
            "dark" to "Тёмный",
            "oled" to "OLED"
        )
        fun rebuildThemes() {
            themeRow.removeAllViews()
            for ((key, label) in themes) {
                val active = data.widgetTheme == key
                val chip = TextView(this).apply {
                    text = label
                    setTextColor(if (active) Color.BLACK else Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.parseColor(if (active) "#FFD60A" else "#26FFFFFF"))
                    }
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(4)
                    }
                    setOnClickListener {
                        data = data.copy(widgetTheme = key)
                        SchoolScheduleHelper.save(this@LauncherActivity, data)
                        refreshAllLessonsCards(force = true)
                        WidgetRenderer.refreshAll(this@LauncherActivity)
                        rebuildThemes()
                    }
                }
                themeRow.addView(chip)
            }
        }
        rebuildThemes()
        card.addView(themeRow)

        // Day selector row
        val dayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        val bodyScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360))
            isVerticalScrollBarEnabled = false
        }
        val bodyList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        bodyScroll.addView(bodyList)

        val footerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(10), 0, 0)
        }

        val subjectInputs = mutableListOf<EditText>()
        val startInputs = mutableListOf<EditText>()
        val endInputs = mutableListOf<EditText>()

        lateinit var renderBody: () -> Unit

        fun renderDays() {
            dayRow.removeAllViews()
            for (d in SchoolScheduleHelper.SCHOOL_DAYS) {
                val selected = d == selectedDay
                val chip = TextView(this).apply {
                    text = SchoolScheduleHelper.dayShortName(d)
                    setTextColor(if (selected) Color.WHITE else Color.parseColor("#B3FFFFFF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.parseColor(if (selected) "#D98A3A" else "#1FFFFFFF"))
                    }
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(5)
                    }
                    setOnClickListener {
                        selectedDay = d
                        renderDays()
                        renderBody()
                    }
                }
                dayRow.addView(chip)
            }
        }

        renderBody = {
            bodyList.removeAllViews()
            footerRow.removeAllViews()
            subjectInputs.clear()
            startInputs.clear()
            endInputs.clear()

            val live = SchoolScheduleHelper.computeState(Calendar.getInstance(), data)
            val list = SchoolScheduleHelper.lessonsForDay(data, selectedDay)
            editBtn.text = if (editMode) "Просмотр" else "✏ Изменить"

            for ((idx, item) in list.withIndex()) {
                val isHighlighted = selectedDay == live.activeDayOfWeek && item.index == live.activeLesson.index
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(14).toFloat()
                        setColor(Color.parseColor(if (isHighlighted) "#3BD98A3A" else "#16FFFFFF"))
                        if (isHighlighted) setStroke(dp(1), Color.parseColor("#FFD60A"))
                    }
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(7)
                    }
                }

                row.addView(TextView(this).apply {
                    text = "${item.index}"
                    setTextColor(if (isHighlighted) Color.parseColor("#FFD60A") else Color.parseColor("#8E8E93"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(dp(20), ViewGroup.LayoutParams.WRAP_CONTENT)
                })

                if (!editMode) {
                    row.addView(TextView(this).apply {
                        text = "${item.emoji} ${item.subject}"
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        typeface = if (isHighlighted) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(8)
                        }
                    })
                    val statusTag = when {
                        isHighlighted && live.phase == SchedulePhase.LIVE -> "Идёт сейчас\n${item.timeRange}"
                        isHighlighted && live.phase == SchedulePhase.BREAK -> "Следующий\n${item.timeRange}"
                        isHighlighted -> "Далее\n${item.timeRange}"
                        else -> item.timeRange
                    }
                    row.addView(TextView(this).apply {
                        text = statusTag
                        gravity = Gravity.END
                        setTextColor(if (isHighlighted) Color.parseColor("#FFD60A") else Color.parseColor("#CCFFFFFF"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        typeface = if (isHighlighted) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    })
                } else {
                    val subEt = EditText(this).apply {
                        setText(item.subject)
                        setTextColor(Color.WHITE)
                        setHintTextColor(Color.parseColor("#80FFFFFF"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(6)
                        }
                    }
                    val startEt = EditText(this).apply {
                        setText(formatTime(item.startMin))
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT)
                    }
                    val endEt = EditText(this).apply {
                        setText(formatTime(item.endMin))
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT)
                    }
                    subjectInputs.add(subEt)
                    startInputs.add(startEt)
                    endInputs.add(endEt)
                    row.addView(subEt)
                    row.addView(startEt)
                    row.addView(endEt)
                }
                bodyList.addView(row)
            }

            if (editMode) {
                val resetChip = makeGlassChip("↺ По умолчанию") {
                    data = SchoolScheduleHelper.reset(this@LauncherActivity)
                    refreshAllLessonsCards(force = true)
                    WidgetRenderer.refreshAll(this@LauncherActivity)
                    renderBody()
                    Toast.makeText(this@LauncherActivity, "Расписание восстановлено", Toast.LENGTH_SHORT).show()
                }
                val saveChip = makeGlassChip("💾 Сохранить") {
                    val newSubjects = subjectInputs.mapIndexed { idx, et ->
                        et.text.toString().trim().ifEmpty { list[idx].subject }
                    }
                    val newBells = data.bells.mapIndexed { idx, bell ->
                        val s = parseMinutesInput(startInputs[idx].text.toString(), bell.startMin)
                        val e = maxOf(s + 5, parseMinutesInput(endInputs[idx].text.toString(), bell.endMin))
                        BellSlot(bell.index, s, e)
                    }
                    val updatedDays = data.days.toMutableMap()
                    updatedDays[selectedDay] = newSubjects
                    data = data.copy(bells = newBells, days = updatedDays)
                    SchoolScheduleHelper.save(this@LauncherActivity, data)
                    refreshAllLessonsCards(force = true)
                    WidgetRenderer.refreshAll(this@LauncherActivity)
                    editMode = false
                    renderBody()
                    Toast.makeText(this@LauncherActivity, "Расписание сохранено", Toast.LENGTH_SHORT).show()
                }
                footerRow.addView(resetChip.apply {
                    (layoutParams as? ViewGroup.MarginLayoutParams)?.marginEnd = dp(8)
                })
                footerRow.addView(saveChip)
            }
        }

        editBtn.setOnClickListener {
            editMode = !editMode
            renderBody()
        }

        card.addView(dayRow)
        card.addView(bodyScroll)
        card.addView(footerRow)

        renderDays()
        renderBody()

        backdrop.addView(
            card,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                marginStart = dp(14)
                marginEnd = dp(14)
            }
        )
        rootFrame.addView(backdrop, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        backdrop.animate().alpha(1f).setDuration(180).start()
    }

    private fun buildNativeStackCard(cfg: WidgetConfig): View {
        val isLight = cfg.theme == "light"
        val tel = TelemetryHelper.collect(this, includeRootCheck = false)
        val view = layoutInflater.inflate(R.layout.widget_stack_4x2, null)
        applyWidgetBg(view, cfg.theme)
        view.setOnClickListener { startActivity(Intent(this, MainActivity::class.java)) }

        val primary = if (isLight) Color.parseColor("#111113") else Color.WHITE
        val muted = if (isLight) Color.parseColor("#636366") else Color.parseColor("#CCFFFFFF")
        view.findViewById<TextClock>(R.id.tc_stack_time).setTextColor(primary)
        view.findViewById<TextView>(R.id.tv_stack_note).apply {
            text = "${tel.batteryPct}% • ${cfg.note.ifBlank { "AuraOS" }}"
            setTextColor(muted)
        }
        view.findViewById<ImageView>(R.id.iv_stack_calendar)
            .setImageBitmap(WidgetRenderer.renderMiniCalendarBitmap(isLight))
        return view
    }

    private fun buildNativeBatteryTelemetryCard(cfg: WidgetConfig): View {
        val tel = TelemetryHelper.collect(this, includeRootCheck = false)
        val isLight = cfg.theme == "light"
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            setOnClickListener { startActivity(Intent(this@LauncherActivity, MainActivity::class.java)) }
        }
        applyWidgetBg(card, cfg.theme)

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        left.addView(TextView(this).apply {
            text = "БАТАРЕЯ И ПАМЯТЬ"
            setTextColor(Color.parseColor("#30D158"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
        })
        left.addView(TextView(this).apply {
            text = "${tel.batteryPct}%"
            setTextColor(if (isLight) Color.parseColor("#111113") else Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.DEFAULT_BOLD
        })
        left.addView(TextView(this).apply {
            text = "${tel.batteryTemp}°C • RAM ${tel.ramUsedGb}/${tel.ramTotalGb} GB"
            setTextColor(if (isLight) Color.parseColor("#636366") else Color.parseColor("#CCFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        })

        val geminiBtn = TextView(this).apply {
            text = "✦ Gemini"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setBackgroundResource(R.drawable.bg_gemini_pill)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnClickListener { launchGemini() }
        }
        card.addView(left)
        card.addView(geminiBtn)
        return card
    }

    private fun applyWidgetBg(view: View, theme: String) {
        when (theme) {
            "dark" -> view.setBackgroundResource(R.drawable.bg_widget_dark)
            "light" -> view.setBackgroundResource(R.drawable.bg_widget_light)
            "sunset" -> view.setBackgroundResource(R.drawable.bg_widget_sunset)
            "oled" -> view.setBackgroundResource(R.drawable.bg_widget_oled)
            else -> view.setBackgroundResource(R.drawable.bg_widget_liquid_glass)
        }
    }

    private fun makeActionCard(title: String, sub: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener { onClick() }
            addView(TextView(this@LauncherActivity).apply {
                text = title
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@LauncherActivity).apply {
                text = sub
                setTextColor(Color.parseColor("#CCFFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(3), 0, 0)
            })
        }
    }

    private fun buildSpotlightOverlay(): FrameLayout {
        lateinit var resultsScroll: ScrollView
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val minFlingVel = ViewConfiguration.get(this).scaledMinimumFlingVelocity

        var dragStartX = 0f
        var dragStartY = 0f
        var draggingDismiss = false
        var dragVelocityTracker: VelocityTracker? = null

        val overlay = object : FrameLayout(this) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dragStartX = ev.rawX
                        dragStartY = ev.rawY
                        draggingDismiss = false
                        dragVelocityTracker?.recycle()
                        dragVelocityTracker = VelocityTracker.obtain()?.apply { addMovement(ev) }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        dragVelocityTracker?.addMovement(ev)
                        val dx = ev.rawX - dragStartX
                        val dy = ev.rawY - dragStartY
                        if (!draggingDismiss && abs(dy) > touchSlop * 1.6f && abs(dy) > abs(dx) * 1.4f) {
                            val atTopPullDown = dy > 0f && !resultsScroll.canScrollVertically(-1)
                            val atBottomPullUp = dy < 0f && !resultsScroll.canScrollVertically(1)
                            val outsideScroll = ev.rawY < resultsScroll.top || ev.rawY > resultsScroll.bottom
                            if (atTopPullDown || atBottomPullUp || outsideScroll) {
                                draggingDismiss = true
                                val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                                super.dispatchTouchEvent(cancel)
                                cancel.recycle()
                            }
                        }
                        if (draggingDismiss) {
                            spotlightBox.translationY = dy
                            val progress = (abs(dy) / dp(220).toFloat()).coerceIn(0f, 0.75f)
                            alpha = 1f - progress
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (draggingDismiss) {
                            dragVelocityTracker?.addMovement(ev)
                            dragVelocityTracker?.computeCurrentVelocity(1000)
                            val vy = dragVelocityTracker?.yVelocity ?: 0f
                            dragVelocityTracker?.recycle()
                            dragVelocityTracker = null
                            draggingDismiss = false

                            val dy = spotlightBox.translationY
                            val threshold = dp(84).toFloat()
                            val flingDismiss = (dy < -dp(24) && vy < -minFlingVel * 3f) ||
                                (dy > dp(24) && vy > minFlingVel * 3f)
                            if (abs(dy) > threshold || flingDismiss) {
                                val exitTarget = if (dy < 0f) -dp(220).toFloat() else dp(220).toFloat()
                                spotlightBox.animate()
                                    .translationY(exitTarget)
                                    .setDuration(140)
                                    .start()
                                showSpotlight(false)
                            } else {
                                spotlightBox.animate()
                                    .translationY(0f)
                                    .setDuration(180)
                                    .setInterpolator(OvershootInterpolator(0.9f))
                                    .start()
                                animate().alpha(1f).setDuration(160).start()
                            }
                            return true
                        }
                        dragVelocityTracker?.recycle()
                        dragVelocityTracker = null
                    }
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            setBackgroundColor(Color.parseColor("#D90B0B10"))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { showSpotlight(false) }
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(50), dp(16), dp(22))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        spotlightBox = box

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val searchInput = EditText(this).apply {
            hint = "Поиск приложений (Spotlight)…"
            setHintTextColor(Color.parseColor("#80FFFFFF"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(16), dp(11), dp(16), dp(11))
            setBackgroundResource(R.drawable.bg_dock_liquid_glass)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        spotlightSearchInput = searchInput

        val cancelBtn = TextView(this).apply {
            text = "Отмена"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_dock_liquid_glass)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                showSpotlight(false)
            }
        }
        searchRow.addView(searchInput)
        searchRow.addView(cancelBtn)

        resultsScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { topMargin = dp(12) }
        }
        val resultsGrid = GridLayout(this).apply {
            columnCount = 4
            setOnClickListener { showSpotlight(false) }
        }
        resultsScroll.addView(resultsGrid)

        val geminiQuick = TextView(this).apply {
            text = "✦ Спросить Gemini вместо поиска"
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setBackgroundResource(R.drawable.bg_gemini_pill)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                showSpotlight(false)
                launchGemini()
            }
        }

        val dismissHintRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(12), 0, dp(4))
            setOnClickListener { showSpotlight(false) }
        }
        dismissHintRow.addView(TextView(this).apply {
            text = "↑ Потяни вверх или нажми «Отмена», чтобы выйти"
            setTextColor(Color.parseColor("#8CFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            gravity = Gravity.CENTER
        })
        dismissHintRow.addView(View(this).apply {
            setBackgroundResource(R.drawable.bg_ios_home_pill)
            alpha = 0.65f
            layoutParams = LinearLayout.LayoutParams(dp(96), dp(4)).apply { topMargin = dp(6) }
        })

        fun fillResults(q: String) {
            resultsGrid.removeAllViews()
            val cfg = WidgetPrefs.load(this)
            val query = q.trim().lowercase(Locale.getDefault())
            val list = allApps.filter { query.isEmpty() || it.label.lowercase(Locale.getDefault()).contains(query) }.take(24)
            for (app in list) {
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                    layoutParams = GridLayout.LayoutParams().apply {
                        width = 0
                        columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    }
                    setOnClickListener {
                        showSpotlight(false)
                        launchPackage(app.pkg, it)
                    }
                }
                val iv = ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
                    val bmp = AppHelper.loadSquircleIcon(this@LauncherActivity, app.pkg, app.label, cfg.iconPack, 112)
                    if (bmp != null) setImageBitmap(bmp)
                }
                val tv = TextView(this).apply {
                    text = app.label
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(4), 0, 0)
                }
                cell.addView(iv)
                cell.addView(tv)
                resultsGrid.addView(cell)
            }
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                fillResults(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        overlay.tag = Runnable {
            searchInput.setText("")
            fillResults("")
        }

        box.addView(searchRow)
        box.addView(resultsScroll)
        box.addView(geminiQuick)
        box.addView(dismissHintRow)
        overlay.addView(box)
        return overlay
    }

    private fun buildControlCenterOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#D908080C"))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { showControlCenter(false) }
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(52), dp(18), dp(30))
            setOnClickListener { /* consume */ }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(14))
        }
        headerRow.addView(TextView(this).apply {
            text = "Пункт управления iOS"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headerRow.addView(makeGlassChip("✕ Закрыть") { showControlCenter(false) })
        panel.addView(headerRow)

        // Top 2-card row: Connectivity + Media Player
        val topCards = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(12))
        }

        val connCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, dp(140), 1f).apply { marginEnd = dp(10) }
        }
        val connRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = dp(8) }
        }
        connRow1.addView(makeCcTile("Wi-Fi", "#0A84FF") {
            runRootOrFallback("toggle_wifi") { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(8) } })
        connRow1.addView(makeCcTile("Сеть", "#30D158") {
            runRootOrFallback("toggle_data") { startActivity(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)) }
        }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f) })

        val connRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        connRow2.addView(makeCcTile("BT", "#5E5CE6") {
            runRootOrFallback("toggle_bt") { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(8) } })
        connRow2.addView(makeCcTile("Экран🔒", "#FF9F0A") {
            showControlCenter(false)
            showLockscreen(true)
        }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f) })

        connCard.addView(connRow1)
        connCard.addView(connRow2)

        // Media Card
        val mediaCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(0, dp(140), 1f)
        }
        mediaCard.addView(TextView(this).apply {
            text = "Медиаплеер"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(12))
        })
        val mediaBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
        }
        mediaBtns.addView(makeCcTile("⏮", "#2C2C34") { AuraNotificationListener.sendMediaAction(this, 1) }
            .apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(6) } })
        mediaBtns.addView(makeCcTile("⏯", "#FFFFFF", "#111113") { AuraNotificationListener.sendMediaAction(this, 2) }
            .apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.2f).apply { marginEnd = dp(6) } })
        mediaBtns.addView(makeCcTile("⏭", "#2C2C34") { AuraNotificationListener.sendMediaAction(this, 3) }
            .apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f) })
        mediaCard.addView(mediaBtns)

        topCards.addView(connCard)
        topCards.addView(mediaCard)
        panel.addView(topCards)

        // Sliders Card (Brightness + Volume)
        val slidersCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }

        val curBright = try {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        } catch (_: Exception) { 140 }
        val brightSeek = SeekBar(this).apply {
            max = 255
            progress = curBright
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val v = p.coerceIn(10, 255)
                    if (Settings.System.canWrite(this@LauncherActivity)) {
                        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val v = (sb?.progress ?: 140).coerceIn(10, 255)
                    if (!Settings.System.canWrite(this@LauncherActivity)) {
                        bgExecutor.execute { RootBridge.setBrightness(v) }
                    }
                }
            })
        }
        slidersCard.addView(TextView(this).apply {
            text = "☀ Яркость"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, 0, dp(4))
        })
        slidersCard.addView(brightSeek)

        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val volSeek = SeekBar(this).apply {
            max = maxVol
            progress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        slidersCard.addView(TextView(this).apply {
            text = "🔊 Громкость"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), dp(8), 0, dp(4))
        })
        slidersCard.addView(volSeek)
        panel.addView(slidersCard)

        // Bottom 6 quick tools
        val grid = GridLayout(this).apply {
            columnCount = 3
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val tools = listOf(
            Triple("🔦 Фонарь", "#FF9F0A") { toggleTorch() },
            Triple("✦ ИИ-Связь", "#8E63F6") { showControlCenter(false); showAiConnectSheet() },
            Triple("📸 Скриншот", "#30D158") {
                showControlCenter(false)
                bgExecutor.execute { RootBridge.applyTweak("take_screenshot") }
            },
            Triple("📷 Камера", "#2C2C32") {
                showControlCenter(false)
                try { startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            },
            Triple("⏱ Таймер 5м", "#0A84FF") {
                showControlCenter(false)
                val cfg = WidgetPrefs.load(this)
                if (cfg.islandEnabled && Settings.canDrawOverlays(this)) {
                    startForegroundService(Intent(this, AuraOverlayService::class.java).apply {
                        action = AuraOverlayService.ACTION_START_TIMER
                        putExtra("seconds", 300)
                    })
                    Toast.makeText(this, "Таймер 5 мин запущен в Островке", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Включи Островок в Студии для таймера", Toast.LENGTH_SHORT).show()
                }
            },
            Triple("⚙ Студия", "#3A3A40") {
                showControlCenter(false)
                startActivity(Intent(this, MainActivity::class.java))
            }
        )
        for ((txt, colHex, act) in tools) {
            val tile = makeCcTile(txt, colHex) { act() }.apply {
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(64)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
            }
            grid.addView(tile)
        }
        panel.addView(grid)

        val btRescuePill = makeActionCard(
            "🎧 BT-наушники / Прямой коннект",
            "Прямое подключение по MAC (${BluetoothRescueSheet.DEFAULT_MAC}) + скан скрытых TWS"
        ) {
            showControlCenter(false)
            openBluetoothRescueSheet()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
        }
        panel.addView(btRescuePill)

        scroll.addView(panel)
        overlay.addView(scroll)
        return overlay
    }

    private fun buildLockscreenOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#B305060A"))
            visibility = View.GONE
            isClickable = true
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(72), dp(24), dp(36))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val cal = Calendar.getInstance()
        val days = arrayOf("Воскресенье", "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота")
        val months = arrayOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря")
        val dateStr = "${days[cal.get(Calendar.DAY_OF_WEEK) - 1]}, ${cal.get(Calendar.DAY_OF_MONTH)} ${months[cal.get(Calendar.MONTH)]}"

        box.addView(TextView(this).apply {
            text = dateStr
            setTextColor(Color.parseColor("#E5FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
        })
        box.addView(TextClock(this).apply {
            format24Hour = "HH:mm"
            format12Hour = "hh:mm"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 84f)
            fontFeatureSettings = "tnum"
            typeface = Typeface.create("sans-serif-light", Typeface.BOLD)
            gravity = Gravity.CENTER
        })

        val tel = TelemetryHelper.collect(this, includeRootCheck = false)
        box.addView(TextView(this).apply {
            text = "🔋 ${tel.batteryPct}%  •  ${tel.batteryTemp}°C  •  RAM ${tel.ramPct}%"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setBackgroundResource(R.drawable.bg_dock_liquid_glass)
            setPadding(dp(16), dp(8), dp(16), dp(8))
        })

        box.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 0, 1f) })

        val bottomBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        bottomBtns.addView(makeGlassChip("🔦 Фонарь") { toggleTorch() })
        bottomBtns.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        bottomBtns.addView(makeGlassChip("Разблокировать ↑") { showLockscreen(false) })
        bottomBtns.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        bottomBtns.addView(makeGlassChip("📷 Камера") {
            showLockscreen(false)
            try { startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        })
        box.addView(bottomBtns)

        overlay.addView(box)
        overlay.setOnClickListener { showLockscreen(false) }
        return overlay
    }

    private fun runRootOrFallback(tweakId: String, fallback: () -> Unit) {
        bgExecutor.execute {
            val res = RootBridge.applyTweak(tweakId)
            uiHandler.post {
                if (res.contains("\"ok\":true")) {
                    Toast.makeText(this, "Переключено", Toast.LENGTH_SHORT).show()
                } else {
                    fallback()
                }
            }
        }
    }

    private fun makeCcTile(label: String, colorHex: String, textColorHex: String = "#FFFFFF", onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(textColorHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = dp(20).toFloat()
            }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            }
        }
    }

    private fun makeGlassChip(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setBackgroundResource(R.drawable.bg_dock_liquid_glass)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { onClick() }
        }
    }

    private fun showSpotlight(show: Boolean) {
        spotlightOverlay.animate().cancel()
        spotlightBox.animate().cancel()
        if (show) {
            (spotlightOverlay.tag as? Runnable)?.run()
            spotlightBox.translationY = 0f
            spotlightOverlay.alpha = 0f
            spotlightOverlay.visibility = View.VISIBLE
            spotlightOverlay.animate().alpha(1f).setDuration(180).start()
        } else {
            spotlightSearchInput.clearFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(spotlightOverlay.windowToken, 0)
            spotlightOverlay.animate().alpha(0f).setDuration(140).withEndAction {
                spotlightOverlay.visibility = View.GONE
                spotlightBox.translationY = 0f
            }.start()
        }
    }

    private fun showControlCenter(show: Boolean) {
        if (show) {
            controlCenterOverlay.alpha = 0f
            controlCenterOverlay.visibility = View.VISIBLE
            controlCenterOverlay.animate().alpha(1f).setDuration(180).start()
        } else {
            controlCenterOverlay.animate().alpha(0f).setDuration(140).withEndAction {
                controlCenterOverlay.visibility = View.GONE
            }.start()
        }
    }

    private fun showLockscreen(show: Boolean) {
        if (show) {
            lockscreenOverlay.alpha = 0f
            lockscreenOverlay.visibility = View.VISIBLE
            lockscreenOverlay.animate().alpha(1f).setDuration(220).start()
        } else {
            lockscreenOverlay.animate().alpha(0f).setDuration(180).withEndAction {
                lockscreenOverlay.visibility = View.GONE
            }.start()
        }
    }

    private fun updateDots() {
        val count = pager.childCount
        dotsContainer.removeAllViews()
        for (i in 0 until count) {
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (i == currentPage) Color.WHITE else Color.parseColor("#66FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply {
                    marginStart = dp(3)
                    marginEnd = dp(3)
                }
            }
            dotsContainer.addView(dot)
        }
    }

    private fun showAppContextMenu(pkg: String, label: String) {
        val cfg = WidgetPrefs.load(this)
        val inDock = cfg.dockApps.contains(pkg)

        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#8C000000"))
            isClickable = true
            alpha = 0f
        }

        val dismissMenu: () -> Unit = {
            backdrop.animate().alpha(0f).setDuration(140).withEndAction {
                rootFrame.removeView(backdrop)
            }.start()
        }
        backdrop.setOnClickListener { dismissMenu() }

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), 0, dp(24), 0)
            scaleX = 0.90f
            scaleY = 0.90f
            setOnClickListener { /* consume */ }
        }

        val headerCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            setPadding(dp(14), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(dp(264), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        val iconView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) }
            val bmp = AppHelper.loadSquircleIcon(this@LauncherActivity, pkg, label, cfg.iconPack, 96)
            if (bmp != null) setImageBitmap(bmp)
        }
        val titleView = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerCard.addView(iconView)
        headerCard.addView(titleView)

        val menuCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            layoutParams = LinearLayout.LayoutParams(dp(264), ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val items = listOf(
            Triple(if (inDock) "Убрать из Дока" else "Закрепить в Доке", "#FFFFFF") {
                val updated = cfg.dockApps.toMutableList()
                if (inDock) updated.remove(pkg)
                else {
                    if (updated.size >= 4) updated.removeAt(updated.lastIndex)
                    updated.add(pkg)
                }
                val nextCfg = cfg.copy(dockApps = updated)
                WidgetPrefs.save(this, nextCfg.toJson())
                WidgetRenderer.refreshAll(this)
                reloadDesktop(force = true)
            },
            Triple("Переименовать ярлык", "#FFFFFF") {
                showRenameAppDialog(pkg, label)
            },
            Triple("Скрыть с экрана", "#FFFFFF") {
                val hidden = cfg.hiddenApps.toMutableList()
                if (!hidden.contains(pkg)) hidden.add(pkg)
                val nextDock = cfg.dockApps.filter { it != pkg }
                val nextCfg = cfg.copy(hiddenApps = hidden, dockApps = nextDock)
                WidgetPrefs.save(this, nextCfg.toJson())
                WidgetRenderer.refreshAll(this)
                reloadDesktop(force = true)
            },
            Triple("О приложении", "#FFFFFF") {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$pkg")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            },
            Triple("Студия AuraOS", "#FFFFFF") {
                startActivity(Intent(this, MainActivity::class.java))
            },
            Triple("Удалить приложение", "#FF453A") {
                @Suppress("DEPRECATION")
                val intent = Intent(Intent.ACTION_DELETE).apply {
                    data = Uri.parse("package:$pkg")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
        )

        items.forEachIndexed { idx, (text, colorHex, action) ->
            val row = TextView(this).apply {
                this.text = text
                setTextColor(Color.parseColor(colorHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = if (idx == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setPadding(dp(18), dp(13), dp(18), dp(13))
                setOnClickListener {
                    dismissMenu()
                    action()
                }
            }
            menuCard.addView(row)
            if (idx < items.lastIndex) {
                menuCard.addView(View(this).apply {
                    setBackgroundColor(Color.parseColor("#29FFFFFF"))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                })
            }
        }

        sheet.addView(headerCard)
        sheet.addView(menuCard)
        backdrop.addView(sheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        rootFrame.addView(backdrop, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        backdrop.animate().alpha(1f).setDuration(160).start()
        sheet.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(OvershootInterpolator(1.05f)).start()
    }

    private fun showRenameAppDialog(pkg: String, currentLabel: String) {
        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            isClickable = true
        }
        val dismiss = { rootFrame.removeView(backdrop) }
        backdrop.setOnClickListener { dismiss() }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            setPadding(dp(18), dp(16), dp(18), dp(16))
            layoutParams = FrameLayout.LayoutParams(dp(290), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            setOnClickListener { /* consume */ }
        }

        val title = TextView(this).apply {
            text = "Переименовать ярлык"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(10))
        }

        val input = EditText(this).apply {
            setText(currentLabel)
            setSelection(text.length)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#80FFFFFF"))
            hint = "Новое название"
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#33FFFFFF"))
                cornerRadius = dp(12).toFloat()
            }
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }

        val resetBtn = makeCcTile("Сбросить", "#3A3A40") {
            val cfg = WidgetPrefs.load(this)
            val nextLabels = cfg.customLabels.toMutableMap().apply { remove(pkg) }
            WidgetPrefs.save(this, cfg.copy(customLabels = nextLabels).toJson())
            dismiss()
            reloadDesktop(force = true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(8) }
        }

        val saveBtn = makeCcTile("Сохранить", "#0A84FF") {
            val newName = input.text.toString().trim()
            val cfg = WidgetPrefs.load(this)
            val nextLabels = cfg.customLabels.toMutableMap()
            if (newName.isNotEmpty()) nextLabels[pkg] = newName else nextLabels.remove(pkg)
            WidgetPrefs.save(this, cfg.copy(customLabels = nextLabels).toJson())
            dismiss()
            reloadDesktop(force = true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
        }

        btnRow.addView(resetBtn)
        btnRow.addView(saveBtn)
        card.addView(title)
        card.addView(input)
        card.addView(btnRow)
        backdrop.addView(card)
        rootFrame.addView(backdrop, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun launchPackage(pkg: String, sourceView: View? = null) {
        try {
            val appInfo = allApps.firstOrNull { it.pkg == pkg }
            val opts = sourceView?.let {
                ActivityOptions.makeClipRevealAnimation(it, 0, 0, it.width, it.height)
            }
            val user = appInfo?.userHandle
            val comp = appInfo?.componentName
            if (user != null && comp != null && user != Process.myUserHandle()) {
                val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
                if (launcherApps != null) {
                    launcherApps.startMainActivity(comp, user, null, opts?.toBundle())
                    return
                }
            }
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (opts != null) startActivity(intent, opts.toBundle())
                else startActivity(intent)
            } else if (comp != null) {
                val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
                if (launcherApps != null) {
                    launcherApps.startMainActivity(comp, user ?: Process.myUserHandle(), null, opts?.toBundle())
                }
            }
        } catch (_: Exception) {}
    }

    private fun showAiConnectSheet() {
        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            isClickable = true
        }
        val dismiss = { rootFrame.removeView(backdrop) }
        backdrop.setOnClickListener { dismiss() }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            setPadding(dp(18), dp(16), dp(18), dp(16))
            layoutParams = FrameLayout.LayoutParams(dp(310), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            setOnClickListener { /* consume */ }
        }

        card.addView(TextView(this).apply {
            text = "✦ Связь с ИИ и ПК"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
        })
        card.addView(TextView(this).apply {
            text = "Когда ПК не рядом: встроенный Gemini-чат работает автономно 24/7. Для доступа к этому же ПК нажми Удалённый ПК."
            setTextColor(Color.parseColor("#CCFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(6), 0, dp(12))
        })

        val actions = listOf(
            Triple("💬 Встроенный ИИ-чат (AuraOS)", "#0A84FF") {
                dismiss()
                startActivity(Intent(this, MainActivity::class.java).putExtra("open_tab", "ai"))
            },
            Triple("🦀 Открыть RustRush (ИИ + задачи)", "#F74C00") {
                dismiss()
                val rr = packageManager.getLaunchIntentForPackage("com.rustrush.app")
                if (rr != null) startActivity(rr.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                else Toast.makeText(this, "Установи APK RustRush на телефон", Toast.LENGTH_SHORT).show()
            },
            Triple("✦ Открыть Google Gemini", "#7C5CFF") {
                dismiss()
                launchGemini()
            },
            Triple("🖥 Удалённый рабочий стол (ПК)", "#30D158") {
                dismiss()
                val rdp = packageManager.getLaunchIntentForPackage("com.google.chromeremotedesktop")
                    ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://remotedesktop.google.com/access")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { startActivity(rdp) } catch (_: Exception) {}
            },
            Triple("Закрыть", "#3A3A40") { dismiss() }
        )

        for ((label, col, act) in actions) {
            card.addView(makeCcTile(label, col) { act() }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                    bottomMargin = dp(8)
                }
            })
        }

        backdrop.addView(card)
        rootFrame.addView(backdrop, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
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

    private fun toggleTorch() {
        try {
            val cm = getSystemService(CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull() ?: return
            torchOn = !torchOn
            cm.setTorchMode(camId, torchOn)
        } catch (_: Exception) {}
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    private class IosSnapPager(
        context: Context,
        private val onPageChanged: (Int) -> Unit,
        private val onSwipeDown: (startX: Float) -> Unit
    ) : ViewGroup(context) {

        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private val minFlingVel = ViewConfiguration.get(context).scaledMinimumFlingVelocity
        private val scroller = OverScroller(context, PathInterpolator(0.22f, 1f, 0.36f, 1f))
        private var velocityTracker: VelocityTracker? = null
        private var lastX = 0f
        private var downX = 0f
        private var downY = 0f
        private var isDragging = false
        private var activePage = 1
        private var swipeDownHandled = false

        private val scrollTicker = object : Runnable {
            override fun run() {
                if (scroller.computeScrollOffset()) {
                    scrollTo(scroller.currX, 0)
                    postOnAnimation(this)
                } else {
                    setChildrenLayerType(LAYER_TYPE_NONE)
                }
            }
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val h = MeasureSpec.getSize(heightMeasureSpec)
            setMeasuredDimension(w, h)
            val cw = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
            val ch = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
            for (i in 0 until childCount) {
                getChildAt(i).measure(cw, ch)
            }
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w > 0 && w != oldw && childCount > 0) {
                val clamped = activePage.coerceIn(0, childCount - 1)
                post { scrollTo(clamped * w, 0) }
            }
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val w = r - l
            val h = b - t
            for (i in 0 until childCount) {
                getChildAt(i).layout(i * w, 0, (i + 1) * w, h)
            }
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (childCount <= 1) return false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!scroller.isFinished) scroller.abortAnimation()
                    downX = ev.x
                    downY = ev.y
                    lastX = ev.x
                    isDragging = false
                    swipeDownHandled = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = abs(ev.x - downX)
                    val dy = ev.y - downY
                    if (!swipeDownHandled && activePage in 1 until (childCount - 1) && dy > touchSlop * 3f && dy > dx * 1.6f) {
                        swipeDownHandled = true
                        onSwipeDown(downX)
                        return true
                    }
                    if (dx > touchSlop && dx > abs(dy) * 1.15f) {
                        isDragging = true
                        setChildrenLayerType(LAYER_TYPE_HARDWARE)
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                }
            }
            return isDragging
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (childCount <= 1) return false
            if (swipeDownHandled) return true
            if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
            velocityTracker?.addMovement(ev)

            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!scroller.isFinished) scroller.abortAnimation()
                    lastX = ev.x
                    downX = ev.x
                    downY = ev.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (lastX - ev.x).toInt()
                    lastX = ev.x
                    val maxScroll = (childCount - 1) * width
                    val target = (scrollX + dx).coerceIn(0, maxScroll)
                    scrollTo(target, 0)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = velocityTracker?.xVelocity ?: 0f
                    velocityTracker?.recycle()
                    velocityTracker = null
                    isDragging = false

                    val w = width.coerceAtLeast(1)
                    val currentOffset = scrollX.toFloat() / w
                    val targetPage = when {
                        vx < -minFlingVel * 2 -> (activePage + 1).coerceAtMost(childCount - 1)
                        vx > minFlingVel * 2 -> (activePage - 1).coerceAtLeast(0)
                        else -> (currentOffset + 0.5f).toInt().coerceIn(0, childCount - 1)
                    }
                    smoothSnapTo(targetPage)
                }
            }
            return true
        }

        fun smoothSnapTo(page: Int) {
            if (childCount == 0) return
            val clamped = page.coerceIn(0, childCount - 1)
            activePage = clamped
            onPageChanged(clamped)
            val targetX = clamped * width
            val dx = targetX - scrollX
            if (dx == 0) {
                setChildrenLayerType(LAYER_TYPE_NONE)
                return
            }
            setChildrenLayerType(LAYER_TYPE_HARDWARE)
            scroller.abortAnimation()
            scroller.startScroll(scrollX, 0, dx, 0, 320)
            postOnAnimation(scrollTicker)
        }

        fun jumpToPage(page: Int) {
            if (childCount == 0) return
            val clamped = page.coerceIn(0, childCount - 1)
            activePage = clamped
            post { scrollTo(clamped * width, 0) }
        }

        private fun setChildrenLayerType(type: Int) {
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child.layerType != type) child.setLayerType(type, null)
            }
        }
    }
}
