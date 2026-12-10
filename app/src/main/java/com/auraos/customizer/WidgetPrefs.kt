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
    val iconPack: String = "ios26",
    val customLabels: Map<String, String> = emptyMap(),
    val hiddenApps: List<String> = emptyList(),
    // v3.0.0 Mega Customization
    val autoKeepWallpaper: Boolean = true,
    val tendiesParticles: Boolean = true,
    val gridCols: Int = 4,
    val iconSizeDp: Int = 58,
    val hideIconLabels: Boolean = false,
    val dockStyle: String = "pill",       // pill | floating | hidden
    val headerWidget: String = "none",    // none | pixel_glance | nothing_matrix
    val wallpaperDim: Int = 0,            // 0 | 20 | 40
    val islandStyle: String = "ios"       // ios | nothing | pixel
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
        put("customLabels", JSONObject(customLabels))
        put("hiddenApps", JSONArray(hiddenApps))
        put("autoKeepWallpaper", autoKeepWallpaper)
        put("tendiesParticles", tendiesParticles)
        put("gridCols", gridCols)
        put("iconSizeDp", iconSizeDp)
        put("hideIconLabels", hideIconLabels)
        put("dockStyle", dockStyle)
        put("headerWidget", headerWidget)
        put("wallpaperDim", wallpaperDim)
        put("islandStyle", islandStyle)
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
                val labelsObj = j.optJSONObject("customLabels")
                val labels = mutableMapOf<String, String>()
                if (labelsObj != null) {
                    val keys = labelsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = labelsObj.optString(k, "").trim()
                        if (v.isNotEmpty()) labels[k] = v
                    }
                }
                val hiddenArr = j.optJSONArray("hiddenApps")
                val hidden = mutableListOf<String>()
                if (hiddenArr != null) {
                    for (i in 0 until hiddenArr.length()) {
                        val pkg = hiddenArr.optString(i, "")
                        if (pkg.isNotBlank()) hidden.add(pkg)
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
                    iconPack = j.optString("iconPack", "ios26"),
                    customLabels = labels,
                    hiddenApps = hidden,
                    autoKeepWallpaper = j.optBoolean("autoKeepWallpaper", true),
                    tendiesParticles = j.optBoolean("tendiesParticles", true),
                    gridCols = j.optInt("gridCols", 4).coerceIn(4, 5),
                    iconSizeDp = j.optInt("iconSizeDp", 58).coerceIn(48, 68),
                    hideIconLabels = j.optBoolean("hideIconLabels", false),
                    dockStyle = j.optString("dockStyle", "pill"),
                    headerWidget = j.optString("headerWidget", "none"),
                    wallpaperDim = j.optInt("wallpaperDim", 0).coerceIn(0, 60),
                    islandStyle = j.optString("islandStyle", "ios")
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
        if (cfg.dockApps.isEmpty()) {
            val defaults = AppHelper.resolveDefaultDockApps(context)
            if (defaults.isNotEmpty()) {
                val updated = cfg.copy(dockApps = defaults)
                save(context, updated)
                return updated
            }
        }
        return cfg
    }

    fun save(context: Context, json: String): WidgetConfig {
        val cfg = WidgetConfig.fromJson(json)
        save(context, cfg)
        return cfg
    }

    fun save(context: Context, cfg: WidgetConfig) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONFIG, cfg.toJson())
            .apply()
    }
}
