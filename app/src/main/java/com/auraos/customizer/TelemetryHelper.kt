package com.auraos.customizer

import android.app.ActivityManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import org.json.JSONObject
import java.util.Locale

data class DeviceTelemetry(
    val isRoot: Boolean,
    val device: String,
    val rom: String,
    val batteryPct: Int,
    val batteryTemp: Double,
    val isCharging: Boolean,
    val ramUsedGb: String,
    val ramTotalGb: String,
    val ramPct: Int,
    val activeWidgets: Int
) {
    fun toJson(): String = JSONObject().apply {
        put("isRoot", isRoot)
        put("device", device)
        put("rom", rom)
        put("batteryPct", batteryPct)
        put("batteryTemp", batteryTemp)
        put("isCharging", isCharging)
        put("ramUsedGb", ramUsedGb)
        put("ramTotalGb", ramTotalGb)
        put("ramPct", ramPct)
        put("activeWidgets", activeWidgets)
    }.toString()
}

object TelemetryHelper {
    @Volatile
    private var cachedRomName: String? = null

    fun collect(context: Context, includeRootCheck: Boolean = true): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 85

        val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320
        val tempC = kotlin.math.round((tempRaw / 10.0) * 10.0) / 10.0

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val usedGb = (totalGb - availGb).coerceAtLeast(0.0)
        val ramPct = if (memInfo.totalMem > 0) ((usedGb / totalGb) * 100).toInt() else 50

        val awm = AppWidgetManager.getInstance(context)
        val widgetCount = listOf(
            ClockWidgetProvider::class.java,
            BatteryWidgetProvider::class.java,
            CalendarWidgetProvider::class.java,
            SmartStackWidgetProvider::class.java,
            DockWidgetProvider::class.java
        ).sumOf { awm.getAppWidgetIds(ComponentName(context, it)).size }

        val romName = cachedRomName ?: (
            readSystemProp("ro.infinity.version")
                ?: readSystemProp("ro.build.display.id")
                ?: "Android ${Build.VERSION.RELEASE}"
            ).also { cachedRomName = it }

        val isRoot = if (includeRootCheck) RootBridge.hasRoot() else false

        return DeviceTelemetry(
            isRoot = isRoot,
            device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            rom = romName,
            batteryPct = pct,
            batteryTemp = tempC,
            isCharging = charging,
            ramUsedGb = String.format(Locale.US, "%.1f", usedGb),
            ramTotalGb = String.format(Locale.US, "%.1f", totalGb),
            ramPct = ramPct,
            activeWidgets = widgetCount
        )
    }

    private fun readSystemProp(key: String): String? {
        return try {
            val proc = ProcessBuilder("getprop", key).start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            proc.waitFor()
            out.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}
