package com.auraos.customizer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class WidgetConfig(
    val widgetType: String = "clock",
    val theme: String = "liquid_glass",
    val accent: String = "#0A84FF",
    val clockStyle: String = "analog",
    val use24h: Boolean = true,
    val showBattery: Boolean = true,
    val note: String = "Focus • Zero Drain Mode",
    val islandEnabled: Boolean = false,
    val homeBarEnabled: Boolean = false,
    val updateRepo: String = "mastermindexperience/aura-os",
    val dockTheme: String = "liquid_glass",
    val dockApps: List<String> = emptyList(),
    val iconPack: String = "ios15"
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
        put("dockTheme", dockTheme)
        put("dockApps", JSONArray(dockApps))
        put("iconPack", iconPack)
    }.toString()

    companion object {
        fun fromJson(raw: String?): WidgetConfig {
            if (raw.isNullOrBlank()) return WidgetConfig()
            return try {
                val j = JSONObject(raw)
                val arr = j.optJSONArray("dockApps")
                val apps = mutableListOf<String>()
                if (arr != null) {
                    for (i in 0 until minOf(arr.length(), 4)) {
                        val pkg = arr.optString(i, "")
                        if (pkg.isNotBlank()) apps.add(pkg)
                    }
                }
                WidgetConfig(
                    widgetType = j.optString("widgetType", "clock"),
                    theme = j.optString("theme", "liquid_glass"),
                    accent = j.optString("accent", "#0A84FF"),
                    clockStyle = j.optString("clockStyle", "analog"),
                    use24h = j.optBoolean("use24h", true),
                    showBattery = j.optBoolean("showBattery", true),
                    note = j.optString("note", "Focus • Zero Drain Mode"),
                    islandEnabled = j.optBoolean("islandEnabled", false),
                    homeBarEnabled = j.optBoolean("homeBarEnabled", false),
                    updateRepo = j.optString("updateRepo", "mastermindexperience/aura-os"),
                    dockTheme = j.optString("dockTheme", "liquid_glass"),
                    dockApps = apps,
                    iconPack = j.optString("iconPack", "ios15")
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
        val cfg = WidgetConfig.fromJson(sp.getString(KEY_CONFIG, null))
        return if (cfg.dockApps.isEmpty()) {
            cfg.copy(dockApps = AppHelper.resolveDefaultDockApps(context))
        } else {
            cfg
        }
    }

    fun save(context: Context, json: String): WidgetConfig {
        val parsed = WidgetConfig.fromJson(json)
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONFIG, parsed.toJson())
            .apply()
        AppHelper.clearCache()
        return parsed
    }
}
