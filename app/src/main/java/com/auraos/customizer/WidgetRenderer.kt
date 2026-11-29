package com.auraos.customizer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WidgetRenderer {

    private val DAYS_RU = arrayOf(
        "ВОСКРЕСЕНЬЕ", "ПОНЕДЕЛЬНИК", "ВТОРНИК", "СРЕДА", "ЧЕТВЕРГ", "ПЯТНИЦА", "СУББОТА"
    )
    private val MONTHS_SHORT = arrayOf(
        "янв.", "февр.", "марта", "апр.", "мая", "июня",
        "июля", "авг.", "сент.", "окт.", "нояб.", "дек."
    )
    private val MONTHS_FULL = arrayOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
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

        val cal = java.util.Calendar.getInstance()
        val dayName = DAYS_RU[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1]
        val dayNum = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val monthShort = MONTHS_SHORT[cal.get(java.util.Calendar.MONTH)]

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
        val accentColor = parseColorSafe(cfg.accent, "#0A84FF")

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

        val cal = java.util.Calendar.getInstance()
        val dayName = DAYS_RU[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1]
        val dayNum = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val monthShort = MONTHS_SHORT[cal.get(java.util.Calendar.MONTH)].uppercase(Locale.getDefault())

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
        val accentColor = parseColorSafe(cfg.accent, "#0A84FF")

        val cal = java.util.Calendar.getInstance()
        val dayName = DAYS_RU[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1]
        val dayNum = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val monthShort = MONTHS_SHORT[cal.get(java.util.Calendar.MONTH)].uppercase(Locale.getDefault())

        rv.setTextViewText(R.id.tv_stack_day, "$dayName, $dayNum $monthShort")
        rv.setTextColor(R.id.tv_stack_day, accentColor)
        rv.setTextColor(R.id.tc_stack_time, primaryColor)
        val format = if (cfg.use24h) "HH:mm" else "hh:mm"
        rv.setCharSequence(R.id.tc_stack_time, "setFormat24Hour", format)
        rv.setCharSequence(R.id.tc_stack_time, "setFormat12Hour", format)

        rv.setTextViewText(R.id.tv_stack_note, cfg.note.ifBlank { "Focus • Zero Drain" })
        rv.setTextColor(R.id.tv_stack_note, mutedColor)

        rv.setTextColor(R.id.tv_stack_bat_lbl, mutedColor)
        rv.setTextViewText(R.id.tv_stack_bat, "${tel.batteryPct}%")
        rv.setTextColor(R.id.tv_stack_bat, primaryColor)

        rv.setTextColor(R.id.tv_stack_ram_lbl, mutedColor)
        rv.setTextViewText(R.id.tv_stack_ram, "${tel.ramPct}%")
        rv.setTextColor(R.id.tv_stack_ram, primaryColor)

        rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
        return rv
    }

    fun buildDockViews(context: Context, cfg: WidgetConfig): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_dock_4x1)
        val bgRes = when (cfg.dockTheme) {
            "glass_light" -> R.drawable.bg_dock_ios_light
            "oled" -> R.drawable.bg_widget_oled
            "sunset" -> R.drawable.bg_widget_sunset
            else -> R.drawable.bg_dock_ios_dark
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

    private fun applySurface(rv: RemoteViews, theme: String) {
        val bgRes = when (theme) {
            "dark" -> R.drawable.bg_widget_dark
            "light" -> R.drawable.bg_widget_light
            "sunset" -> R.drawable.bg_widget_sunset
            else -> R.drawable.bg_widget_oled
        }
        rv.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
    }

    private fun primaryTextColor(theme: String): Int =
        if (theme == "light") Color.parseColor("#111113") else Color.parseColor("#F5F5F7")

    private fun mutedTextColor(theme: String): Int =
        if (theme == "light") Color.parseColor("#636366") else Color.parseColor("#B3FFFFFF")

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
