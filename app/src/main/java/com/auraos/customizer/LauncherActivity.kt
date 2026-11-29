package com.auraos.customizer

import android.app.Activity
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
import android.view.View
import android.view.ViewGroup
import android.widget.AnalogClock
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors

class LauncherActivity : Activity() {

    private val bgExecutor = Executors.newFixedThreadPool(2)
    private val uiHandler = Handler(Looper.getMainLooper())

    private lateinit var rootFrame: FrameLayout
    private lateinit var pagerScroll: HorizontalScrollView
    private lateinit var pagesRow: LinearLayout
    private lateinit var dockContainer: LinearLayout
    private lateinit var dotsContainer: LinearLayout
    private lateinit var spotlightOverlay: FrameLayout
    private lateinit var controlCenterOverlay: FrameLayout

    private var allApps: List<LauncherAppInfo> = emptyList()
    private var currentPage = 1 // Start on Main Home Page (Page 0 = Today View, Page 1 = Home, Page 2+ = Apps, Last = App Library)
    private var totalPages = 3
    private var screenWidth = 1080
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

        screenWidth = resources.displayMetrics.widthPixels

        rootFrame = FrameLayout(this)

        pagerScroll = object : HorizontalScrollView(this) {
            override fun onTouchEvent(ev: MotionEvent): Boolean {
                val res = super.onTouchEvent(ev)
                if (ev.action == MotionEvent.ACTION_UP || ev.action == MotionEvent.ACTION_CANCEL) {
                    val targetPage = ((scrollX + screenWidth / 2) / screenWidth).coerceIn(0, totalPages - 1)
                    snapToPage(targetPage)
                }
                return res
            }
        }.apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }

        pagesRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        pagerScroll.addView(pagesRow)
        rootFrame.addView(pagerScroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Floating iOS 15 Page Dots + Search Pill + Dock at bottom
        val bottomChrome = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(14), 0, dp(14), dp(22))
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
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(80)
            )
        }

        bottomChrome.addView(searchControlBar)
        bottomChrome.addView(dockContainer)

        rootFrame.addView(bottomChrome, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ))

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

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            spotlightOverlay.visibility == View.VISIBLE -> showSpotlight(false)
            controlCenterOverlay.visibility == View.VISIBLE -> showControlCenter(false)
            currentPage != 1 -> snapToPage(1)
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

        bgExecutor.execute {
            val apps = AppHelper.getLauncherApps(this)
            uiHandler.post {
                allApps = apps
                renderPages(cfg)
                renderDock(cfg)
                pagerScroll.post {
                    pagerScroll.scrollTo(currentPage * screenWidth, 0)
                    updateDots()
                }
            }
        }
    }

    private fun renderPages(cfg: WidgetConfig) {
        pagesRow.removeAllViews()
        val dockSet = cfg.dockApps.toSet()
        val desktopApps = allApps.filter { it.pkg !in dockSet }

        // Page 0: Today View (Widgets + Quick Gemini)
        pagesRow.addView(buildTodayViewPage(cfg))

        // Page 1: iOS 15 Main Home Page (Top 2x2 Clock + 2x2 Calendar + 12 apps grid)
        val firstBatch = desktopApps.take(12)
        pagesRow.addView(buildMainHomePage(cfg, firstBatch))

        // Page 2+: Overflow app pages (20 apps per page, 4x5)
        val remaining = desktopApps.drop(12)
        val extraChunks = if (remaining.isEmpty()) emptyList() else remaining.chunked(20)
        for (chunk in extraChunks) {
            pagesRow.addView(buildAppsOnlyPage(cfg, chunk))
        }

        // Last Page: iOS 15 App Library
        pagesRow.addView(buildAppLibraryPage(cfg))

        totalPages = pagesRow.childCount
        currentPage = currentPage.coerceIn(0, totalPages - 1)
        updateDots()
    }

    private fun buildTodayViewPage(cfg: WidgetConfig): View {
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(screenWidth, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(48), dp(16), dp(145))
        }

        val header = TextView(this).apply {
            text = "Виджеты iOS 15"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(4f, 0f, 1f, Color.parseColor("#66000000"))
            setPadding(dp(4), 0, 0, dp(14))
        }
        col.addView(header)

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val clockCard = buildNativeClockCard(cfg).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(164), 1f).apply { marginEnd = dp(12) }
        }
        val calCard = buildNativeCalendarCard(cfg).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(164), 1f)
        }
        topRow.addView(clockCard)
        topRow.addView(calCard)
        col.addView(topRow)

        val stackCard = buildNativeBatteryTelemetryCard(cfg).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(132)).apply {
                topMargin = dp(12)
            }
        }
        col.addView(stackCard)

        val studioCard = makeActionCard("⚙ Студия AuraOS", "Настроить виджеты, иконки iOS 15 и Root-твики") {
            startActivity(Intent(this, MainActivity::class.java))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        }
        col.addView(studioCard)

        scroll.addView(col)
        return scroll
    }

    private fun buildMainHomePage(cfg: WidgetConfig, apps: List<LauncherAppInfo>): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(48), dp(16), dp(138))
            layoutParams = LinearLayout.LayoutParams(screenWidth, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // Top 2x2 iOS Clock + 2x2 iOS Calendar side-by-side
        val widgetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(16))
        }
        val clockCard = buildNativeClockCard(cfg).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(160), 1f).apply { marginEnd = dp(14) }
        }
        val calCard = buildNativeCalendarCard(cfg).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(160), 1f)
        }
        widgetsRow.addView(clockCard)
        widgetsRow.addView(calCard)
        col.addView(widgetsRow)

        col.addView(buildAppGrid(cfg, apps))
        return col
    }

    private fun buildAppsOnlyPage(cfg: WidgetConfig, apps: List<LauncherAppInfo>): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(50), dp(16), dp(138))
            layoutParams = LinearLayout.LayoutParams(screenWidth, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        col.addView(buildAppGrid(cfg, apps))
        return col
    }

    private fun buildAppLibraryPage(cfg: WidgetConfig): View {
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(screenWidth, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(48), dp(16), dp(145))
        }

        val title = TextView(this).apply {
            text = "Библиотека приложений"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(4f, 0f, 1f, Color.parseColor("#66000000"))
            setPadding(dp(4), 0, 0, dp(12))
        }
        col.addView(title)

        val grouped = allApps.groupBy { it.category }
        for ((cat, list) in grouped) {
            val catBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#8C1C1C22"))
                    cornerRadius = dp(24).toFloat()
                    setStroke(dp(1), Color.parseColor("#29FFFFFF"))
                }
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }

            val catTitle = TextView(this).apply {
                text = "$cat (${list.size})"
                setTextColor(Color.parseColor("#E5FFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), 0, 0, dp(10))
            }
            catBox.addView(catTitle)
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
                setPadding(dp(4), dp(6), dp(4), dp(10))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                setOnClickListener { launchPackage(app.pkg) }
                setOnLongClickListener {
                    startActivity(Intent(this@LauncherActivity, MainActivity::class.java))
                    true
                }
            }

            val iv = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            loadIconAsync(app.pkg, app.label, cfg.iconPack, iv)

            val tv = TextView(this).apply {
                text = app.label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setPadding(0, dp(5), 0, 0)
                setShadowLayer(4f, 0f, 1f, Color.parseColor("#B3000000"))
            }

            item.addView(iv)
            item.addView(tv)
            grid.addView(item)
        }
        return grid
    }

    private fun renderDock(cfg: WidgetConfig) {
        dockContainer.removeAllViews()
        val bgColor = when (cfg.dockTheme) {
            "glass_light" -> Color.parseColor("#55FFFFFF")
            "oled" -> Color.parseColor("#D9000000")
            "sunset" -> Color.parseColor("#A6261B47")
            else -> Color.parseColor("#991C1C22")
        }
        dockContainer.background = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = dp(28).toFloat()
            setStroke(dp(1), Color.parseColor("#38FFFFFF"))
        }

        val apps = cfg.dockApps.take(4)
        for (pkg in apps) {
            val info = allApps.firstOrNull { it.pkg == pkg }
            val slot = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { launchPackage(pkg) }
                setOnLongClickListener {
                    startActivity(Intent(this@LauncherActivity, MainActivity::class.java))
                    true
                }
            }
            val iv = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            loadIconAsync(pkg, info?.label ?: "", cfg.iconPack, iv)
            slot.addView(iv)
            dockContainer.addView(slot)
        }
    }

    private fun buildNativeClockCard(cfg: WidgetConfig): View {
        val isLight = cfg.theme == "light"
        val card = FrameLayout(this).apply {
            background = cardDrawable(cfg.theme)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setOnClickListener {
                startActivity(Intent(this@LauncherActivity, MainActivity::class.java))
            }
        }
        if (cfg.clockStyle == "analog") {
            @Suppress("DEPRECATION")
            val ac = AnalogClock(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            // Inflate full-bleed clock layout for guaranteed dial/hand resources
            val view = layoutInflater.inflate(R.layout.widget_clock_2x2, card, false)
            view.background = null
            view.findViewById<View>(R.id.clock_digital_wrap).visibility = View.GONE
            view.findViewById<View>(R.id.clock_analog_wrap).visibility = View.VISIBLE
            view.findViewById<View>(R.id.ac_clock_analog_dark).visibility = if (isLight) View.GONE else View.VISIBLE
            view.findViewById<View>(R.id.ac_clock_analog_light).visibility = if (isLight) View.VISIBLE else View.GONE
            card.addView(view)
            ac.visibility = View.GONE
        } else {
            val view = layoutInflater.inflate(R.layout.widget_clock_2x2, card, false)
            view.background = null
            val tc = view.findViewById<TextClock>(R.id.tc_clock_time)
            val txtColor = if (isLight) Color.parseColor("#111113") else Color.WHITE
            tc.setTextColor(txtColor)
            val cal = Calendar.getInstance()
            val day = arrayOf("ВОСКРЕСЕНЬЕ", "ПОНЕДЕЛЬНИК", "ВТОРНИК", "СРЕДА", "ЧЕТВЕРГ", "ПЯТНИЦА", "СУББОТА")[cal.get(Calendar.DAY_OF_WEEK) - 1]
            view.findViewById<TextView>(R.id.tv_clock_day).apply {
                text = day
                setTextColor(Color.parseColor(cfg.accent))
            }
            view.findViewById<TextView>(R.id.tv_clock_bat).visibility = View.GONE
            view.findViewById<TextView>(R.id.tv_clock_sub).apply {
                text = cfg.note
                setTextColor(if (isLight) Color.parseColor("#636366") else Color.parseColor("#B3FFFFFF"))
            }
            card.addView(view)
        }
        return card
    }

    private fun buildNativeCalendarCard(cfg: WidgetConfig): View {
        val isLight = cfg.theme == "light"
        val card = FrameLayout(this).apply {
            background = cardDrawable(cfg.theme)
            setOnClickListener {
                startActivity(Intent(this@LauncherActivity, MainActivity::class.java))
            }
        }
        val view = layoutInflater.inflate(R.layout.widget_calendar_2x2, card, false)
        view.background = null
        val cal = Calendar.getInstance()
        val dayName = arrayOf("ВОСКРЕСЕНЬЕ", "ПОНЕДЕЛЬНИК", "ВТОРНИК", "СРЕДА", "ЧЕТВЕРГ", "ПЯТНИЦА", "СУББОТА")[cal.get(Calendar.DAY_OF_WEEK) - 1]
        val monthShort = arrayOf("ЯНВ.", "ФЕВР.", "МАРТА", "АПР.", "МАЯ", "ИЮНЯ", "ИЮЛЯ", "АВГ.", "СЕНТ.", "ОКТ.", "НОЯБ.", "ДЕК.")[cal.get(Calendar.MONTH)]
        val primary = if (isLight) Color.parseColor("#111113") else Color.WHITE
        val muted = if (isLight) Color.parseColor("#636366") else Color.parseColor("#99FFFFFF")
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
        card.addView(view)
        return card
    }

    private fun buildNativeBatteryTelemetryCard(cfg: WidgetConfig): View {
        val tel = TelemetryHelper.collect(this, includeRootCheck = false)
        val isLight = cfg.theme == "light"
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = cardDrawable(cfg.theme)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            setOnClickListener {
                startActivity(Intent(this@LauncherActivity, MainActivity::class.java))
            }
        }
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f)
            typeface = Typeface.DEFAULT_BOLD
        })
        left.addView(TextView(this).apply {
            text = "${tel.batteryTemp}°C • RAM ${tel.ramUsedGb}/${tel.ramTotalGb} GB"
            setTextColor(if (isLight) Color.parseColor("#636366") else Color.parseColor("#B3FFFFFF"))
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

    private fun cardDrawable(theme: String): GradientDrawable {
        val bg = when (theme) {
            "light" -> Color.parseColor("#F2FFFFFF")
            "dark" -> Color.parseColor("#D91C1C1E")
            "sunset" -> Color.parseColor("#E62A1B54")
            else -> Color.parseColor("#F2000000")
        }
        val stroke = if (theme == "light") Color.parseColor("#1A000000") else Color.parseColor("#2EFFFFFF")
        return GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(26).toFloat()
            setStroke(dp(1), stroke)
        }
    }

    private fun makeActionCard(title: String, sub: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#B31C1C22"))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.parseColor("#2EFFFFFF"))
            }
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
                setTextColor(Color.parseColor("#B3FFFFFF"))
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
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2C2C32"))
                cornerRadius = dp(16).toFloat()
            }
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
                    layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
                }
                loadIconAsync(app.pkg, app.label, cfg.iconPack, iv)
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

        val title = TextView(this).apply {
            text = "Пункт управления iOS 15"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(16))
        }
        panel.addView(title)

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
                cornerRadius = dp(20).toFloat()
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
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#731C1C22"))
                cornerRadius = dp(99).toFloat()
                setStroke(dp(1), Color.parseColor("#2EFFFFFF"))
            }
            setPadding(dp(11), dp(5), dp(11), dp(5))
            setOnClickListener { onClick() }
        }
    }

    private fun showSpotlight(show: Boolean) {
        if (show) {
            (spotlightOverlay.tag as? Runnable)?.run()
            spotlightOverlay.visibility = View.VISIBLE
        } else {
            spotlightOverlay.visibility = View.GONE
        }
    }

    private fun showControlCenter(show: Boolean) {
        controlCenterOverlay.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun snapToPage(page: Int) {
        currentPage = page.coerceIn(0, totalPages - 1)
        pagerScroll.smoothScrollTo(currentPage * screenWidth, 0)
        updateDots()
    }

    private fun updateDots() {
        dotsContainer.removeAllViews()
        for (i in 0 until totalPages) {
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

    private fun loadIconAsync(pkg: String, label: String, iconPack: String, iv: ImageView) {
        iv.tag = pkg
        bgExecutor.execute {
            val bmp = AppHelper.loadSquircleIcon(this, pkg, label, iconPack, 112)
            uiHandler.post {
                if (iv.tag == pkg && bmp != null) {
                    iv.setImageBitmap(bmp)
                }
            }
        }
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
}
