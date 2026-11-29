package com.auraos.customizer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.OverScroller
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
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
    private lateinit var controlCenterOverlay: FrameLayout

    private var allApps: List<LauncherAppInfo> = emptyList()
    private var currentPage = 1 // 0 = Today View, 1 = Home iOS 15, 2..N-2 = Apps, N-1 = App Library
    private var torchOn = false
    private var lastConfigSig = ""

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )

        rootFrame = FrameLayout(this)

        pager = IosSnapPager(this) { newPage ->
            currentPage = newPage
            updateDots()
        }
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
        rootFrame.addView(spotlightOverlay)
        rootFrame.addView(controlCenterOverlay)

        setContentView(rootFrame)
        reloadDesktop(force = true)
    }

    override fun onResume() {
        super.onResume()
        reloadDesktop(force = false)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            spotlightOverlay.visibility == View.VISIBLE -> showSpotlight(false)
            controlCenterOverlay.visibility == View.VISIBLE -> showControlCenter(false)
            currentPage != 1 -> pager.smoothSnapTo(1)
        }
    }

    override fun onDestroy() {
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun reloadDesktop(force: Boolean) {
        val cfg = WidgetPrefs.load(this)
        val sig = cfg.toJson()
        if (!force && sig == lastConfigSig) return
        lastConfigSig = sig

        // Preload all squircle bitmaps in ONE background pass so scrolling hits 120Hz with zero GC/layout churn
        bgExecutor.execute {
            val rawApps = AppHelper.getLauncherApps(this)
            val apps = rawApps.map { app ->
                val custom = cfg.customLabels[app.pkg]
                if (!custom.isNullOrBlank()) app.copy(label = custom) else app
            }
            for (app in apps) {
                AppHelper.loadSquircleIcon(this, app.pkg, app.label, cfg.iconPack, 112)
            }
            for (pkg in cfg.dockApps) {
                val lbl = apps.firstOrNull { it.pkg == pkg }?.label ?: ""
                AppHelper.loadSquircleIcon(this, pkg, lbl, cfg.iconPack, 112)
            }
            uiHandler.post {
                allApps = apps
                renderPages(cfg)
                renderDock(cfg)
                pager.jumpToPage(currentPage.coerceIn(0, (pager.childCount - 1).coerceAtLeast(0)))
                updateDots()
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

        // Page 1: iOS 15 Reference Home Page (Clock + Calendar 2x2, MD-Clock 4x2 Liquid Glass, 4 apps)
        val firstRowApps = desktopApps.take(4)
        pager.addView(buildMainHomePage(cfg, firstRowApps))

        // Page 2+: App pages (4x5 = 20 square icons per page)
        val remaining = desktopApps.drop(4)
        val chunks = if (remaining.isEmpty()) emptyList() else remaining.chunked(20)
        for (chunk in chunks) {
            pager.addView(buildAppsOnlyPage(cfg, chunk))
        }

        // Last Page: App Library
        pager.addView(buildAppLibraryPage(cfg))

        currentPage = currentPage.coerceIn(0, pager.childCount - 1)
        updateDots()
    }

    private fun buildTodayViewPage(cfg: WidgetConfig): View {
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(48), dp(16), dp(150))
        }

        val header = TextView(this).apply {
            text = "Виджеты"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, 0, dp(14))
        }
        col.addView(header)

        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        topRow.addView(wrapWithCaption(buildNativeClockCard(cfg), "Clock", dp(164)).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(14) }
        })
        topRow.addView(wrapWithCaption(buildNativeCalendarCard(cfg), "Calendar", dp(164)).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        col.addView(topRow)

        col.addView(wrapWithCaption(buildNativeBatteryTelemetryCard(cfg), "Batteries", dp(128)).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        })

        col.addView(makeActionCard("⚙ Студия AuraOS", "Темы Liquid Glass, иконки и Root-твики") {
            startActivity(Intent(this, MainActivity::class.java))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(14)
            }
        })

        scroll.addView(col)
        return scroll
    }

    private fun buildMainHomePage(cfg: WidgetConfig, apps: List<LauncherAppInfo>): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(46), dp(16), dp(140))
        }

        // Top 2x2 iOS Clock + 2x2 iOS Calendar (matches reference photos)
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        row1.addView(wrapWithCaption(buildNativeClockCard(cfg), "Clock", dp(156)).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(14) }
        })
        row1.addView(wrapWithCaption(buildNativeCalendarCard(cfg), "Calendar", dp(156)).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        col.addView(row1)

        // Middle 4x2 Liquid Glass MD-Clock + Mini Month Calendar (matches reference photo 1)
        col.addView(wrapWithCaption(buildNativeStackCard(cfg), "MD Clock", dp(138)).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        })

        // Bottom row of 4 square squircle icons
        if (apps.isNotEmpty()) {
            col.addView(buildAppGrid(cfg, apps))
        }
        return col
    }

    private fun buildAppsOnlyPage(cfg: WidgetConfig, apps: List<LauncherAppInfo>): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(50), dp(16), dp(140))
        }
        col.addView(buildAppGrid(cfg, apps))
        return col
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

    private fun buildAppGrid(cfg: WidgetConfig, apps: List<LauncherAppInfo>): GridLayout {
        val grid = GridLayout(this).apply {
            columnCount = 4
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        for (app in apps) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(5), dp(4), dp(8))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                setOnClickListener { launchPackage(app.pkg) }
                setOnLongClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    showAppContextMenu(app.pkg, app.label)
                    true
                }
            }

            val iv = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(58), dp(58))
                scaleType = ImageView.ScaleType.FIT_CENTER
                val bmp = AppHelper.loadSquircleIcon(this@LauncherActivity, app.pkg, app.label, cfg.iconPack, 112)
                if (bmp != null) setImageBitmap(bmp)
            }

            val tv = TextView(this).apply {
                text = app.label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            }

            item.addView(iv)
            item.addView(tv)
            grid.addView(item)
        }
        return grid
    }

    private fun renderDock(cfg: WidgetConfig) {
        dockContainer.removeAllViews()
        when (cfg.dockTheme) {
            "glass_light" -> dockContainer.setBackgroundResource(R.drawable.bg_dock_ios_light)
            "glass_dark" -> dockContainer.setBackgroundResource(R.drawable.bg_dock_ios_dark)
            "oled" -> dockContainer.setBackgroundResource(R.drawable.bg_widget_oled)
            "sunset" -> dockContainer.setBackgroundResource(R.drawable.bg_widget_sunset)
            else -> dockContainer.setBackgroundResource(R.drawable.bg_dock_liquid_glass)
        }

        val apps = cfg.dockApps.take(4)
        for (pkg in apps) {
            val info = allApps.firstOrNull { it.pkg == pkg }
            val slot = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { launchPackage(pkg) }
                setOnLongClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    showAppContextMenu(pkg, info?.label ?: pkg)
                    true
                }
            }
            val iv = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val bmp = AppHelper.loadSquircleIcon(this@LauncherActivity, pkg, info?.label ?: "", cfg.iconPack, 112)
                if (bmp != null) setImageBitmap(bmp)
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
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#D90B0B10"))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { showSpotlight(false) }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(52), dp(16), dp(24))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { /* consume */ }
        }
        val searchInput = EditText(this).apply {
            hint = "Поиск приложений (Spotlight)…"
            setHintTextColor(Color.parseColor("#80FFFFFF"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundResource(R.drawable.bg_dock_liquid_glass)
        }
        val resultsScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { topMargin = dp(12) }
        }
        val resultsGrid = GridLayout(this).apply { columnCount = 4 }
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
                        launchPackage(app.pkg)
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

        box.addView(searchInput)
        box.addView(resultsScroll)
        box.addView(geminiQuick)
        overlay.addView(box)
        return overlay
    }

    private fun buildControlCenterOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#CC0A0A0E"))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { showControlCenter(false) }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(64), dp(20), dp(24))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
            setOnClickListener { /* consume */ }
        }

        panel.addView(TextView(this).apply {
            text = "Пункт управления"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(16))
        })

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(makeCcTile("Wi-Fi", "#0A84FF") {
            showControlCenter(false)
            startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(76), 1f).apply { marginEnd = dp(10) }
        })
        row1.addView(makeCcTile("Bluetooth", "#0A84FF") {
            showControlCenter(false)
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(76), 1f)
        })
        panel.addView(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        row2.addView(makeCcTile("Фонарик", "#FF9F0A") { toggleTorch() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(76), 1f).apply { marginEnd = dp(10) }
        })
        row2.addView(makeCcTile("✦ Gemini", "#8E63F6") {
            showControlCenter(false)
            launchGemini()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(76), 1f)
        })
        panel.addView(row2)

        val row3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        row3.addView(makeCcTile("Студия AuraOS", "#2C2C32") {
            showControlCenter(false)
            startActivity(Intent(this@LauncherActivity, MainActivity::class.java))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(68), 1f).apply { marginEnd = dp(10) }
        })
        row3.addView(makeCcTile("Закрыть", "#3A3A40") { showControlCenter(false) }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(68), 1f)
        })
        panel.addView(row3)

        overlay.addView(panel)
        return overlay
    }

    private fun makeCcTile(label: String, colorHex: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = dp(22).toFloat()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeGlassChip(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setBackgroundResource(R.drawable.bg_dock_liquid_glass)
            setPadding(dp(12), dp(5), dp(12), dp(5))
            setOnClickListener { onClick() }
        }
    }

    private fun showSpotlight(show: Boolean) {
        if (show) {
            (spotlightOverlay.tag as? Runnable)?.run()
            spotlightOverlay.alpha = 0f
            spotlightOverlay.visibility = View.VISIBLE
            spotlightOverlay.animate().alpha(1f).setDuration(180).start()
        } else {
            spotlightOverlay.animate().alpha(0f).setDuration(140).withEndAction {
                spotlightOverlay.visibility = View.GONE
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

        // Top App Preview Card (Liquid Glass)
        val headerCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            setPadding(dp(14), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(dp(260), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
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

        // Translucent iOS Liquid Glass Action List
        val menuCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_widget_liquid_glass)
            layoutParams = LinearLayout.LayoutParams(dp(260), ViewGroup.LayoutParams.WRAP_CONTENT)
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
                setPadding(dp(18), dp(14), dp(18), dp(14))
                setOnClickListener {
                    dismissMenu()
                    action()
                }
            }
            menuCard.addView(row)
            if (idx < items.lastIndex) {
                val divider = View(this).apply {
                    setBackgroundColor(Color.parseColor("#29FFFFFF"))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                }
                menuCard.addView(divider)
            }
        }

        sheet.addView(headerCard)
        sheet.addView(menuCard)
        backdrop.addView(
            sheet,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        rootFrame.addView(
            backdrop,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        backdrop.animate().alpha(1f).setDuration(160).start()
        sheet.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(220)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.05f))
            .start()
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
        rootFrame.addView(backdrop, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
    }

    private fun launchPackage(pkg: String) {
        try {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
        } catch (_: Exception) {}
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

    /**
     * Custom 120Hz VSync-locked horizontal pager with iOS cubic-bezier spring deceleration,
     * VelocityTracker fling detection, and GPU hardware-layer caching during scroll.
     */
    private class IosSnapPager(
        context: Context,
        private val onPageChanged: (Int) -> Unit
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
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = abs(ev.x - downX)
                    val dy = abs(ev.y - downY)
                    if (dx > touchSlop && dx > dy * 1.15f) {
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
            if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
            velocityTracker?.addMovement(ev)

            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!scroller.isFinished) scroller.abortAnimation()
                    lastX = ev.x
                    downX = ev.x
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
