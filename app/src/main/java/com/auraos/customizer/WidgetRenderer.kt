package com.auraos.customizer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import java.util.Locale

object WidgetRenderer {

    private val DAYS_RU = arrayOf(
        "ВОСКРЕСЕНЬЕ", "ПОНЕДЕЛЬНИК", "ВТОРНИК", "СРЕДА", "ЧЕТВЕРГ", "ПЯТНИЦА", "СУББОТА"
    )
    private val MONTHS_SHORT = arrayOf(
        "янв.", "февр.", "марта", "апр.", "мая", "июня",
        "июля", "авг.", "сент.", "окт.", "нояб.", "дек."
    )
    private val MONTHS_UPPER = arrayOf(
        "ЯНВАРЬ", "ФЕВРАЛЬ", "МАРТ", "АПРЕЛЬ", "МАЙ", "ИЮНЬ",
        "ИЮЛЬ", "АВГУСТ", "СЕНТЯБРЬ", "ОКТЯБРЬ", "НОЯБРЬ", "ДЕКАБРЬ"
    )

    fun refreshAll(context: Context) {
        val awm = AppWidgetManager.getInstance(context)
        val cfg = WidgetPrefs.load(context)
        val tel = TelemetryHelper.collect(context, includeRootCheck = false)

        updateIds(context, awm, ClockWidgetProvider::class.java) { id ->
            awm.updateAppWidget(id, buildClockViews(context, cfg, tel))
        }
        updateIds(context, awm, BatteryWidgetProvider::class.java) { id ->
            awm.updateAppWidget(id, buildBatteryViews(context, cfg, tel))
        }
        updateIds(context, awm, CalendarWidgetProvider::class.java) { id ->
            awm.updateAppWidget(id, buildCalendarViews(context, cfg))
        }
        updateIds(context, awm, SmartStackWidgetProvider::class.java) { id ->
            awm.updateAppWidget(id, buildStackViews(context, cfg, tel))
        }
        updateIds(context, awm, DockWidgetProvider::class.java) { id ->
            awm.updateAppWidget(id, buildDockViews(context, cfg))
        }
        updateIds(context, awm, LessonsWidgetProvider::class.java) { id ->
            awm.updateAppWidget(id, buildLessonsViews(context))
        }
    }

    private fun updateIds(
        context: Context,
        awm: AppWidgetManager,
        cls: Class<*>,
        updater: (Int) -> Unit
    ) {
        val ids = awm.getAppWidgetIds(ComponentName(context, cls))
        for (id in ids) updater(id)
    }

    fun buildClockViews(context: Context, cfg: WidgetConfig, tel: DeviceTelemetry): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_clock_2x2)
        applySurface(rv, cfg.theme)

        val primaryColor = primaryTextColor(cfg.theme)
        val mutedColor = mutedTextColor(cfg.theme)
        val accentColor = parseColorSafe(cfg.accent, "#0A84FF")

        val isAnalog = cfg.clockStyle == "analog"
        rv.setViewVisibility(R.id.clock_digital_wrap, if (isAnalog) View.GONE else View.VISIBLE)
        rv.setViewVisibility(R.id.clock_analog_wrap, if (isAnalog) View.VISIBLE else View.GONE)
        val isLight = cfg.theme == "light"
        rv.setViewVisibility(R.id.ac_clock_analog_dark, if (isLight) View.GONE else View.VISIBLE)
        rv.setViewVisibility(R.id.ac_clock_analog_light, if (isLight) View.VISIBLE else View.GONE)

        val cal = Calendar.getInstance()
        val dayName = DAYS_RU[cal.get(Calendar.DAY_OF_WEEK) - 1]
        val dayNum = cal.get(Calendar.DAY_OF_MONTH)
        val monthShort = MONTHS_SHORT[cal.get(Calendar.MONTH)]

        rv.setTextViewText(R.id.tv_clock_day, dayName)
        rv.setTextColor(R.id.tv_clock_day, accentColor)
        rv.setTextViewText(R.id.tv_clock_bat, "${tel.batteryPct}%")
        rv.setTextColor(R.id.tv_clock_bat, mutedColor)
        rv.setViewVisibility(R.id.tv_clock_bat, if (cfg.showBattery) View.VISIBLE else View.GONE)

        rv.setTextColor(R.id.tc_clock_time, primaryColor)
        val format = if (cfg.use24h) "HH:mm" else "hh:mm"
        rv.setCharSequence(R.id.tc_clock_time, "setFormat24Hour", format)
        rv.setCharSequence(R.id.tc_clock_time, "setFormat12Hour", format)

        val subText = if (cfg.note.isNotBlank()) "$dayNum $monthShort • ${cfg.note}" else "$dayNum $monthShort"
        rv.setTextViewText(R.id.tv_clock_sub, subText)
        rv.setTextColor(R.id.tv_clock_sub, mutedColor)

        rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
        return rv
    }

    fun buildBatteryViews(context: Context, cfg: WidgetConfig, tel: DeviceTelemetry): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_battery_2x2)
        applySurface(rv, cfg.theme)

        val primaryColor = primaryTextColor(cfg.theme)
        val mutedColor = mutedTextColor(cfg.theme)
        val accentColor = parseColorSafe(cfg.accent, "#30D158")

        rv.setTextColor(R.id.tv_bat_tag, accentColor)
        rv.setTextViewText(R.id.tv_bat_state, if (tel.isCharging) "⚡ Заряд" else "●")
        rv.setTextColor(R.id.tv_bat_state, if (tel.isCharging) Color.parseColor("#30D158") else mutedColor)

        rv.setTextViewText(R.id.tv_bat_pct, "${tel.batteryPct}%")
        rv.setTextColor(R.id.tv_bat_pct, primaryColor)
        rv.setProgressBar(R.id.pb_battery, 100, tel.batteryPct, false)

        rv.setTextViewText(R.id.tv_bat_meta, "${tel.batteryTemp}°C • RAM ${tel.ramPct}%")
        rv.setTextColor(R.id.tv_bat_meta, mutedColor)

        rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
        return rv
    }

    fun buildCalendarViews(context: Context, cfg: WidgetConfig): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_calendar_2x2)
        applySurface(rv, cfg.theme)

        val primaryColor = primaryTextColor(cfg.theme)
        val mutedColor = mutedTextColor(cfg.theme)

        val cal = Calendar.getInstance()
        val dayName = DAYS_RU[cal.get(Calendar.DAY_OF_WEEK) - 1]
        val dayNum = cal.get(Calendar.DAY_OF_MONTH)
        val monthShort = MONTHS_SHORT[cal.get(Calendar.MONTH)].uppercase(Locale.getDefault())

        rv.setTextViewText(R.id.tv_cal_weekday, dayName)
        rv.setTextColor(R.id.tv_cal_weekday, Color.parseColor("#FF3B30"))
        rv.setTextViewText(R.id.tv_cal_month, monthShort)
        rv.setTextColor(R.id.tv_cal_month, mutedColor)
        rv.setTextViewText(R.id.tv_cal_day, dayNum.toString())
        rv.setTextColor(R.id.tv_cal_day, primaryColor)
        rv.setTextViewText(R.id.tv_cal_note, cfg.note.ifBlank { "Событий больше нет" })
        rv.setTextColor(R.id.tv_cal_note, primaryColor)

        rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
        return rv
    }

    fun buildStackViews(context: Context, cfg: WidgetConfig, tel: DeviceTelemetry): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_stack_4x2)
        applySurface(rv, cfg.theme)

        val primaryColor = primaryTextColor(cfg.theme)
        val mutedColor = mutedTextColor(cfg.theme)

        rv.setTextColor(R.id.tc_stack_time, primaryColor)
        val format = if (cfg.use24h) "HH:mm" else "hh:mm"
        rv.setCharSequence(R.id.tc_stack_time, "setFormat24Hour", format)
        rv.setCharSequence(R.id.tc_stack_time, "setFormat12Hour", format)

        val sub = if (cfg.note.isNotBlank()) "${tel.batteryPct}% • ${cfg.note}" else "${tel.batteryPct}% • RAM ${tel.ramPct}%"
        rv.setTextViewText(R.id.tv_stack_note, sub)
        rv.setTextColor(R.id.tv_stack_note, mutedColor)

        rv.setImageViewBitmap(R.id.iv_stack_calendar, renderMiniCalendarBitmap(cfg.theme == "light"))
        rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
        return rv
    }

    fun renderMiniCalendarBitmap(isLight: Boolean): Bitmap {
        val w = 340
        val h = 230
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val cal = Calendar.getInstance()
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val monthTitle = MONTHS_UPPER[cal.get(Calendar.MONTH)]
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val firstDay = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        // Monday-first offset (0..6)
        val dow = firstDay.get(Calendar.DAY_OF_WEEK)
        val startOffset = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY

        val primary = if (isLight) Color.parseColor("#111113") else Color.WHITE
        val muted = if (isLight) Color.parseColor("#8E8E93") else Color.parseColor("#A6FFFFFF")
        val invText = if (isLight) Color.WHITE else Color.parseColor("#111113")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primary
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
        }
        c.drawText(monthTitle, 8f, 24f, titlePaint)

        val hdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primary
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primary
        }

        val colW = w / 7f
        val headers = arrayOf("П", "В", "С", "Ч", "П", "С", "В")
        for (col in 0 until 7) {
            c.drawText(headers[col], col * colW + colW / 2f, 54f, hdrPaint)
        }

        val rowStartY = 84f
        val rowStepY = 30f
        for (d in 1..daysInMonth) {
            val idx = startOffset + (d - 1)
            val row = idx / 7
            val col = idx % 7
            val cx = col * colW + colW / 2f
            val cy = rowStartY + row * rowStepY

            if (d == today) {
                c.drawCircle(cx, cy - 6f, 13f, circlePaint)
                numPaint.color = invText
            } else {
                numPaint.color = primary
            }
            c.drawText(d.toString(), cx, cy, numPaint)
        }
        return bmp
    }

    fun buildDockViews(context: Context, cfg: WidgetConfig): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_dock_4x1)
        val bgRes = when (cfg.dockTheme) {
            "glass_light" -> R.drawable.bg_dock_ios_light
            "glass_dark" -> R.drawable.bg_dock_ios_dark
            "oled" -> R.drawable.bg_widget_oled
            "sunset" -> R.drawable.bg_widget_sunset
            else -> R.drawable.bg_dock_liquid_glass
        }
        rv.setInt(R.id.widget_root, "setBackgroundResource", bgRes)

        val slotIds = intArrayOf(R.id.dock_slot_0, R.id.dock_slot_1, R.id.dock_slot_2, R.id.dock_slot_3)
        val iconIds = intArrayOf(R.id.dock_icon_0, R.id.dock_icon_1, R.id.dock_icon_2, R.id.dock_icon_3)
        val apps = cfg.dockApps.take(4)

        for (i in 0 until 4) {
            val pkg = apps.getOrNull(i)
            if (pkg.isNullOrBlank()) {
                rv.setViewVisibility(slotIds[i], View.GONE)
                continue
            }
            rv.setViewVisibility(slotIds[i], View.VISIBLE)
            val appLabel = try {
                val ai = context.packageManager.getApplicationInfo(pkg, 0)
                context.packageManager.getApplicationLabel(ai).toString()
            } catch (_: Exception) { "" }
            val bmp = AppHelper.loadSquircleIcon(context, pkg, appLabel, cfg.iconPack, 96)
            if (bmp != null) {
                rv.setImageViewBitmap(iconIds[i], bmp)
            } else {
                rv.setImageViewResource(iconIds[i], R.drawable.ic_gemini_sparkle)
            }
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pi = if (launch != null) {
                PendingIntent.getActivity(
                    context,
                    300 + i,
                    launch,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                openAppIntent(context)
            }
            rv.setOnClickPendingIntent(slotIds[i], pi)
        }

        return rv
    }

    fun lessonsSurfaceRes(theme: String): Int = when (theme) {
        "liquid_glass" -> R.drawable.bg_widget_liquid_glass
        "dark" -> R.drawable.bg_widget_dark
        "light" -> R.drawable.bg_widget_light
        "sunset" -> R.drawable.bg_widget_sunset
        "oled" -> R.drawable.bg_widget_oled
        else -> R.drawable.bg_widget_lessons_amber
    }

    fun formatLessonsDots(total: Int, activeIndex: Int): String =
        (0 until total).joinToString(" ") { idx -> if (idx <= activeIndex) "●" else "○" }

    fun buildLessonsViews(context: Context): RemoteViews {
        val data = SchoolScheduleHelper.load(context)
        val state = SchoolScheduleHelper.computeState(Calendar.getInstance(), data)
        val theme = data.widgetTheme
        val primaryColor = primaryTextColor(theme)
        val mutedColor = mutedTextColor(theme)

        val rv = RemoteViews(context.packageName, R.layout.widget_lessons_4x2)
        rv.setInt(R.id.widget_root, "setBackgroundResource", lessonsSurfaceRes(theme))

        rv.setTextViewText(R.id.tv_lessons_eyebrow, state.eyebrow)
        rv.setTextColor(R.id.tv_lessons_eyebrow, if (state.phase == SchedulePhase.LIVE) Color.parseColor("#FFD60A") else mutedColor)

        rv.setTextViewText(R.id.tv_lesson_emoji, state.activeLesson.emoji)
        rv.setTextViewText(R.id.tv_lesson_subject, state.activeLesson.subject)
        rv.setTextColor(R.id.tv_lesson_subject, primaryColor)
        rv.setTextViewText(R.id.tv_lesson_slot, "${state.activeLesson.index} урок")
        rv.setTextColor(R.id.tv_lesson_slot, mutedColor)

        rv.setTextViewText(R.id.tv_lesson_time, state.activeLesson.timeRange)
        rv.setTextColor(R.id.tv_lesson_time, primaryColor)

        rv.setTextViewText(R.id.tv_lesson_sub, state.subLine)
        rv.setTextColor(R.id.tv_lesson_sub, mutedColor)

        rv.setTextViewText(R.id.tv_lesson_dots, formatLessonsDots(state.totalLessons, state.progressDotIndex))
        rv.setTextColor(R.id.tv_lesson_dots, primaryColor)

        rv.setTextColor(R.id.tv_next_header, mutedColor)
        val rowIds = intArrayOf(R.id.next_row_0, R.id.next_row_1, R.id.next_row_2)
        val titleIds = intArrayOf(R.id.next_title_0, R.id.next_title_1, R.id.next_title_2)
        val timeIds = intArrayOf(R.id.next_time_0, R.id.next_time_1, R.id.next_time_2)

        for (i in 0 until 3) {
            val item = state.upcoming.getOrNull(i)
            if (item == null) {
                rv.setViewVisibility(rowIds[i], View.GONE)
            } else {
                rv.setViewVisibility(rowIds[i], View.VISIBLE)
                rv.setTextViewText(titleIds[i], "${item.emoji} ${item.subject}")
                rv.setTextColor(titleIds[i], primaryColor)
                rv.setTextViewText(timeIds[i], item.timeRange)
                rv.setTextColor(timeIds[i], mutedColor)
            }
        }
        rv.setViewVisibility(R.id.tv_lessons_last_msg, if (state.upcoming.isEmpty()) View.VISIBLE else View.GONE)
        rv.setTextColor(R.id.tv_lessons_last_msg, mutedColor)

        val launchLauncher = Intent(context, LauncherActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_schedule", true)
        }
        val pi = PendingIntent.getActivity(
            context,
            401,
            launchLauncher,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        rv.setOnClickPendingIntent(R.id.widget_root, pi)
        return rv
    }

    private fun applySurface(rv: RemoteViews, theme: String) {
        val bgRes = when (theme) {
            "liquid_glass" -> R.drawable.bg_widget_liquid_glass
            "dark" -> R.drawable.bg_widget_dark
            "light" -> R.drawable.bg_widget_light
            "sunset" -> R.drawable.bg_widget_sunset
            else -> R.drawable.bg_widget_oled
        }
        rv.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
    }

    private fun primaryTextColor(theme: String): Int =
        if (theme == "light") Color.parseColor("#111113") else Color.parseColor("#FFFFFFFF")

    private fun mutedTextColor(theme: String): Int =
        if (theme == "light") Color.parseColor("#636366") else Color.parseColor("#CCFFFFFF")

    private fun parseColorSafe(hex: String, fallback: String): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            Color.parseColor(fallback)
        }
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
