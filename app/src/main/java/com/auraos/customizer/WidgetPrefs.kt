package com.auraos.customizer

import android.content.Context
import org.json.JSONObject

data class WidgetConfig(
    val widgetType: String = "clock",
    val theme: String = "oled",
    val accent: String = "#0A84FF",
    val clockStyle: String = "digital",
    val use24h: Boolean = true,
    val showBattery: Boolean = true,
    val note: String = "Focus • Zero Drain Mode",
    val islandEnabled: Boolean = false,
    val homeBarEnabled: Boolean = false,
    val updateRepo: String = "mastermindexperience/aura-os"
) {
    fun toJson(): String = JSONObject().apply {
        put("widgetType", widgetType)
        put("theme", theme)
        put("accent", accent)
        put("clockStyle", clockStyle)
        put("use24h", use24h)
        put("showBattery", showBattery)
        put("note", note)
        put("islandEnabled", islandEnabled)
        put("homeBarEnabled", homeBarEnabled)
        put("updateRepo", updateRepo)
    }.toString()

    companion object {
        fun fromJson(raw: String?): WidgetConfig {
            if (raw.isNullOrBlank()) return WidgetConfig()
            return try {
                val j = JSONObject(raw)
                WidgetConfig(
                    widgetType = j.optString("widgetType", "clock"),
                    theme = j.optString("theme", "oled"),
                    accent = j.optString("accent", "#0A84FF"),
                    clockStyle = j.optString("clockStyle", "digital"),
                    use24h = j.optBoolean("use24h", true),
                    showBattery = j.optBoolean("showBattery", true),
                    note = j.optString("note", "Focus • Zero Drain Mode"),
                    islandEnabled = j.optBoolean("islandEnabled", false),
                    homeBarEnabled = j.optBoolean("homeBarEnabled", false),
                    updateRepo = j.optString("updateRepo", "mastermindexperience/aura-os")
                )
            } catch (_: Exception) {
                WidgetConfig()
            }
        }
    }
}

object WidgetPrefs {
    private const val PREF_NAME = "auraos_prefs"
    private const val KEY_CONFIG = "widget_config_json"

    fun load(context: Context): WidgetConfig {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return WidgetConfig.fromJson(sp.getString(KEY_CONFIG, null))
    }

    fun save(context: Context, json: String): WidgetConfig {
        val parsed = WidgetConfig.fromJson(json)
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONFIG, parsed.toJson())
            .apply()
        return parsed
    }
}
