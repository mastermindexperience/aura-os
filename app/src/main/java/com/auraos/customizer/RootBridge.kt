package com.auraos.customizer

import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object RootBridge {

    fun hasRoot(): Boolean {
        return try {
            val proc = ProcessBuilder("su", "-c", "id").start()
            val finished = proc.waitFor(2500, TimeUnit.MILLISECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return false
            }
            val out = proc.inputStream.bufferedReader().readText()
            proc.exitValue() == 0 && out.contains("uid=0")
        } catch (_: Exception) {
            false
        }
    }

    fun isTendiesWallpaperActive(context: Context): Boolean {
        return try {
            val wm = WallpaperManager.getInstance(context)
            val sysInfo = wm.getWallpaperInfo(WallpaperManager.FLAG_SYSTEM)
            val lockInfo = wm.getWallpaperInfo(WallpaperManager.FLAG_LOCK)
            val sysOk = sysInfo?.packageName == context.packageName &&
                sysInfo.serviceName.endsWith("TendiesWallpaperService")
            val lockOk = lockInfo?.packageName == context.packageName &&
                lockInfo.serviceName.endsWith("TendiesWallpaperService")
            sysOk && lockOk
        } catch (_: Exception) {
            false
        }
    }

    fun ensureTendiesWallpaper(context: Context, forceSet: Boolean = false): String {
        if (!forceSet && isTendiesWallpaperActive(context)) {
            return resultJson(true, "Живые обои MINECRAFT уже активны")
        }
        TendiesRepository.ensureBuiltIn(context)
        val cmd = """
            APK=${'$'}(pm path com.auraos.customizer 2>/dev/null | head -n 1 | sed 's/package://')
            [ -n "${'$'}APK" ] && su 1000 -c "CLASSPATH=\"${'$'}APK\" /system/bin/app_process /system/bin com.auraos.customizer.RootWallpaperCli com.auraos.customizer com.auraos.customizer.TendiesWallpaperService"
        """.trimIndent()
        return runSu(cmd, "Живые обои MINECRAFT (.tendies) включены!", timeoutMs = 6000)
    }

    fun getRomTweakStateJson(context: Context): String {
        val wpActive = isTendiesWallpaperActive(context)
        if (!hasRoot()) {
            return JSONObject().apply {
                put("wallpaperActive", wpActive)
                put("hasRoot", false)
            }.toString()
        }
        val cmd = """
            echo "amoled=${'$'}(cmd overlay list 2>/dev/null | grep -c '\[x\] com.android.system.theme.black')"
            echo "hideclock=${'$'}(cmd overlay list 2>/dev/null | grep -c '\[x\] com.android.systemui.clocks.hideclock')"
            echo "transnav=${'$'}(cmd overlay list 2>/dev/null | grep -c '\[x\] com.android.internal.systemui.navbar.transparent')"
            echo "split=${'$'}(settings get system qs_split_shade 2>/dev/null)"
            echo "screenoff=${'$'}(settings get system screen_off_animation 2>/dev/null)"
            echo "charge=${'$'}(settings get system charging_animation_enabled 2>/dev/null)"
            echo "edge=${'$'}(settings get system notification_light_pulse 2>/dev/null)"
            echo "sbbright=${'$'}(settings get system status_bar_brightness_control 2>/dev/null)"
            echo "aod=${'$'}(settings get secure doze_always_on 2>/dev/null)"
            echo "dt2s=${'$'}(settings get secure double_tap_to_sleep 2>/dev/null)"
            echo "minhz=${'$'}(settings get system min_refresh_rate 2>/dev/null)"
        """.trimIndent()
        val out = execSuRaw(cmd, 3000) ?: ""
        val map = mutableMapOf<String, String>()
        for (line in out.lines()) {
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }
        return JSONObject().apply {
            put("wallpaperActive", wpActive)
            put("hasRoot", true)
            put("amoled", map["amoled"] == "1")
            put("hideclock", map["hideclock"] == "1")
            put("transnav", map["transnav"] == "1")
            put("split", map["split"] == "1")
            put("screenoff", map["screenoff"] ?: "0")
            put("charge", map["charge"] == "1")
            put("edge", map["edge"] == "1")
            put("sbbright", map["sbbright"] == "1")
            put("aod", map["aod"] == "1")
            put("dt2s", map["dt2s"] == "1")
            put("minhz", map["minhz"] ?: "60.0")
        }.toString()
    }

    fun applyTweak(tweakId: String, context: Context? = null): String {
        if (tweakId == "apply_minecraft_wallpaper" && context != null) {
            TendiesRepository.setActivePackId(context, TendiesRepository.BUILTIN_ID)
            return ensureTendiesWallpaper(context, forceSet = true)
        }

        val cmd = when (tweakId) {
            "ios_anim" ->
                "settings put global window_animation_scale 1.15 && settings put global transition_animation_scale 1.15 && settings put global animator_duration_scale 1.0 && settings put system system_animation_style 1"
            "norm_anim" ->
                "settings put global window_animation_scale 1.0 && settings put global transition_animation_scale 1.0 && settings put global animator_duration_scale 1.0"
            "fast_anim" ->
                "settings put global window_animation_scale 0.75 && settings put global transition_animation_scale 0.75 && settings put global animator_duration_scale 0.75"
            "ultra_fast_anim" ->
                "settings put global window_animation_scale 0.5 && settings put global transition_animation_scale 0.5 && settings put global animator_duration_scale 0.5"
            "clean_statusbar" ->
                "settings put secure icon_blacklist alarm_clock,headset,nfc,volte,vowifi"
            "full_statusbar" ->
                "settings delete secure icon_blacklist"
            "ios_gestural_bar" ->
                "settings put system gesture_navbar_length_mode 2 2>/dev/null; settings put system navigation_bar_hint 0 2>/dev/null; cmd overlay enable com.android.internal.systemui.navbar.gestural_wide_back 2>/dev/null || cmd overlay enable com.android.internal.systemui.navbar.gestural 2>/dev/null || true"
            "hide_sys_pill" ->
                "settings put system navigation_bar_hint 0 2>/dev/null; settings put secure navigation_bar_hint 0 2>/dev/null; settings put secure gesture_navbar_length_mode 0 2>/dev/null; settings put system gesture_navbar_length_mode 0 2>/dev/null; cmd overlay enable com.android.internal.systemui.navbar.transparent 2>/dev/null; true"
            "show_sys_pill" ->
                "cmd overlay disable com.android.internal.systemui.navbar.transparent 2>/dev/null; settings put system gesture_navbar_length_mode 1 2>/dev/null; settings put system navigation_bar_hint 1 2>/dev/null; true"
            "hz_120" ->
                "settings put system peak_refresh_rate 120.0 && settings put system min_refresh_rate 120.0"
            "hz_auto" ->
                "settings put system peak_refresh_rate 120.0 && settings put system min_refresh_rate 60.0"
            "set_default_launcher" ->
                "cmd role add-role-holder android.app.role.HOME com.auraos.customizer 2>/dev/null || cmd package set-home-activity com.auraos.customizer/.LauncherActivity"
            "toggle_wifi" ->
                "if [ \"\$(settings get global wifi_on)\" = \"1\" ]; then svc wifi disable; else svc wifi enable; fi"
            "toggle_bt" ->
                "if [ \"\$(settings get global bluetooth_on)\" = \"1\" ]; then cmd bluetooth_manager disable 2>/dev/null || svc bluetooth disable; else cmd bluetooth_manager enable 2>/dev/null || svc bluetooth enable; fi"
            "toggle_data" ->
                "if [ \"\$(settings get global mobile_data)\" = \"1\" ]; then svc data disable; else svc data enable; fi"
            "take_screenshot" ->
                "sleep 0.35 && input keyevent 120"
            "haptic_ios" ->
                "settings put system haptic_feedback_enabled 1 && settings put system vibrate_on 1 && settings put system qs_tile_haptic 1 && settings put system qs_brightness_slider_haptic 1"
            // Project Infinity X 4.2 + Pixel + Nothing ROM Overlays & Settings
            "infinity_black_on" ->
                "cmd overlay enable com.android.system.theme.black"
            "infinity_black_off" ->
                "cmd overlay disable com.android.system.theme.black"
            "infinity_hide_lockclock" ->
                "cmd overlay enable com.android.systemui.clocks.hideclock"
            "infinity_show_lockclock" ->
                "cmd overlay disable com.android.systemui.clocks.hideclock"
            "infinity_signal_aa" ->
                "cmd overlay disable com.android.systemui.signalbar_ar 2>/dev/null; cmd overlay enable com.android.systemui.signalbar_aa"
            "infinity_signal_ar" ->
                "cmd overlay disable com.android.systemui.signalbar_aa 2>/dev/null; cmd overlay enable com.android.systemui.signalbar_ar"
            "infinity_cutout_default" ->
                "cmd overlay disable com.android.internal.display.cutout.emulation.notchbarkiller 2>/dev/null; cmd overlay disable com.android.internal.display.cutout.emulation.notchbarkillerleft 2>/dev/null; cmd overlay disable com.android.internal.display.cutout.emulation.corner 2>/dev/null; true"
            "infinity_cutout_hide" ->
                "cmd overlay disable com.android.internal.display.cutout.emulation.corner 2>/dev/null; cmd overlay enable com.android.internal.display.cutout.emulation.notchbarkiller"
            "infinity_cutout_corner" ->
                "cmd overlay disable com.android.internal.display.cutout.emulation.notchbarkiller 2>/dev/null; cmd overlay enable com.android.internal.display.cutout.emulation.corner"
            "infinity_edge_light_on" ->
                "settings put system notification_light_pulse 1"
            "infinity_edge_light_off" ->
                "settings put system notification_light_pulse 0"
            "infinity_sb_bright_on" ->
                "settings put system status_bar_brightness_control 1"
            "infinity_sb_bright_off" ->
                "settings put system status_bar_brightness_control 0"
            "infinity_sb_notif_on" ->
                "settings put system statusbar_notif_count 1 && settings put system statusbar_colored_icons 1"
            "infinity_sb_notif_off" ->
                "settings put system statusbar_notif_count 0 && settings put system statusbar_colored_icons 0"
            "infinity_qs_split_on" ->
                "settings put system qs_split_shade 1 && settings put system qs_panel_style 1"
            "infinity_qs_split_off" ->
                "settings put system qs_split_shade 0"
            "infinity_qs_shape_ios" ->
                "settings put system qs_tile_icon_shape ios_rounded_square && settings put system qs_tile_shape 0"
            "infinity_qs_shape_circle" ->
                "settings put system qs_tile_icon_shape circle && settings put system qs_tile_shape 1"
            "infinity_screenoff_default" ->
                "settings put system screen_off_animation 0"
            "infinity_screenoff_crt" ->
                "settings put system screen_off_animation 1"
            "infinity_screenoff_scale" ->
                "settings put system screen_off_animation 2"
            "infinity_charge_anim_on" ->
                "settings put system charging_animation_enabled 1 && settings put system charging_animation_style 3"
            "infinity_charge_anim_off" ->
                "settings put system charging_animation_enabled 0"
            "infinity_dt2s_on" ->
                "settings put secure double_tap_to_sleep 1 && settings put system double_tap_sleep_lockscreen 1"
            "infinity_dt2s_off" ->
                "settings put secure double_tap_to_sleep 0 && settings put system double_tap_sleep_lockscreen 0"
            "infinity_aod_on" ->
                "settings put secure doze_always_on 1"
            "infinity_aod_off" ->
                "settings put secure doze_always_on 0"
            "restart_systemui" ->
                "pkill -f com.android.systemui"
            "reset_all" ->
                "settings put global window_animation_scale 1.0 && settings put global transition_animation_scale 1.0 && settings put global animator_duration_scale 1.0 && settings delete secure icon_blacklist && settings put system navigation_bar_hint 1 2>/dev/null; settings put system gesture_navbar_length_mode 1 2>/dev/null; cmd overlay disable com.android.system.theme.black 2>/dev/null; cmd overlay disable com.android.internal.systemui.navbar.transparent 2>/dev/null; true"
            else -> return resultJson(false, "Неизвестный твик: $tweakId")
        }

        return runSu(cmd, when (tweakId) {
            "ios_anim" -> "Плавные анимации iOS (1.15×) применены"
            "norm_anim" -> "Стандартные анимации (1.0×) применены"
            "fast_anim" -> "Быстрые анимации (0.75×) применены"
            "ultra_fast_anim" -> "Турбо-анимации (0.5×) применены"
            "clean_statusbar" -> "Статус-бар очищен в стиле iOS"
            "full_statusbar" -> "Все значки статус-бара возвращены"
            "ios_gestural_bar" -> "Широкий режим жестов применён"
            "hide_sys_pill" -> "Полоска навигации скрыта / прозрачна"
            "show_sys_pill" -> "Полоска навигации возвращена"
            "hz_120" -> "Зафиксировано 120 Гц"
            "hz_auto" -> "Включена адаптивная частота 60–120 Гц"
            "set_default_launcher" -> "AuraOS назначен лаунчером по умолчанию!"
            "toggle_wifi" -> "Wi-Fi переключён"
            "toggle_bt" -> "Bluetooth переключён"
            "toggle_data" -> "Мобильная сеть переключена"
            "take_screenshot" -> "Скриншот сделан"
            "haptic_ios" -> "Taptic-отклик iOS включён"
            "infinity_black_on" -> "Чистая AMOLED чёрная тема системы включена"
            "infinity_black_off" -> "Стандартный тёмный фон ROM возвращён"
            "infinity_hide_lockclock" -> "Стоковые часы локскрина скрыты"
            "infinity_show_lockclock" -> "Стоковые часы локскрина возвращены"
            "infinity_signal_aa" -> "Иконка сети Signal A (Nothing/Pixel)"
            "infinity_signal_ar" -> "Иконка сети Signal R"
            "infinity_cutout_default" -> "Стандартный вырез камеры"
            "infinity_cutout_hide" -> "Чёлка камеры скрыта чёрной полосой"
            "infinity_cutout_corner" -> "Эмуляция углового выреза включена"
            "infinity_edge_light_on" -> "Подсветка краёв Edge Lighting включена"
            "infinity_edge_light_off" -> "Подсветка краёв отключена"
            "infinity_sb_bright_on" -> "Свайп яркости по статус-бару включён"
            "infinity_sb_bright_off" -> "Свайп яркости отключён"
            "infinity_sb_notif_on" -> "Цветные иконки и счётчик в статус-баре вкл."
            "infinity_sb_notif_off" -> "Обычные иконки в статус-баре"
            "infinity_qs_split_on" -> "Раздельная шторка iOS/HyperOS включена"
            "infinity_qs_split_off" -> "Классическая шторка Pixel включена"
            "infinity_qs_shape_ios" -> "Плитки шторки: сквирклы iOS"
            "infinity_qs_shape_circle" -> "Плитки шторки: круги Pixel"
            "infinity_screenoff_default" -> "Выключение экрана: обычное"
            "infinity_screenoff_crt" -> "Выключение экрана: эффект CRT телевизора!"
            "infinity_screenoff_scale" -> "Выключение экрана: плавное схлопывание"
            "infinity_charge_anim_on" -> "Анимация зарядки при подключении включена"
            "infinity_charge_anim_off" -> "Анимация зарядки отключена"
            "infinity_dt2s_on" -> "Двойной тап для блокировки включён"
            "infinity_dt2s_off" -> "Двойной тап для блокировки выключен"
            "infinity_aod_on" -> "Always-On Display включён"
            "infinity_aod_off" -> "Always-On Display выключен (экономия батареи)"
            "restart_systemui" -> "SystemUI перезагружен"
            "reset_all" -> "Системные твики сброшены"
            else -> "Готово"
        })
    }

    fun setBrightness(level: Int): Boolean {
        val clamped = level.coerceIn(10, 255)
        val res = runSu("settings put system screen_brightness_mode 0 && settings put system screen_brightness $clamped", "OK")
        return res.contains("\"ok\":true")
    }

    private val pkgRegex = Regex("^[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+$")

    private fun isPackageInstalled(context: Context, pkg: String): Boolean {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun findHmaPackage(context: Context): String {
        val candidates = listOf(
            "com.tsng.hidemyapplist",
            "com.tsng.hidemyapplist.beta",
            "io.github.huskydg.hidemyapplist",
            "org.lsposed.hidemyapplist"
        )
        return candidates.firstOrNull { isPackageInstalled(context, it) } ?: ""
    }

    fun getRootIsolationStateJson(context: Context): String {
        val hmaPkg = findHmaPackage(context)
        val sp = context.getSharedPreferences("auraos_root_isolation", Context.MODE_PRIVATE)
        val savedList = mutableListOf<String>()
        try {
            val arr = JSONArray(sp.getString("protected_pkgs", "[]"))
            for (i in 0 until arr.length()) {
                val p = arr.optString(i, "")
                if (pkgRegex.matches(p)) savedList.add(p)
            }
        } catch (_: Exception) {}

        if (!hasRoot()) {
            return JSONObject().apply {
                put("hasRoot", false)
                put("rootType", "none")
                put("zygiskEnabled", false)
                put("denyListEnforced", false)
                put("shamikoActive", false)
                put("hmaInstalled", hmaPkg.isNotEmpty())
                put("hmaPackage", hmaPkg)
                put("protectedApps", JSONArray(savedList))
                put("modules", JSONArray())
            }.toString()
        }

        val cmd = """
            if command -v magisk >/dev/null 2>&1; then
              echo "ROOT_TYPE=magisk"
              echo "MAGISK_VER=${'$'}(magisk -v 2>/dev/null | head -n1)"
              echo "ZYGISK=${'$'}(magisk --sqlite "SELECT value FROM settings WHERE key='zygisk'" 2>/dev/null | head -n1)"
              if magisk --denylist status >/dev/null 2>&1; then
                echo "DENYLIST_ENFORCED=1"
              else
                echo "DENYLIST_ENFORCED=0"
              fi
              echo "---DENYLIST_START---"
              magisk --denylist ls 2>/dev/null
              echo "---DENYLIST_END---"
            elif command -v ksud >/dev/null 2>&1 || [ -d /data/adb/ksu ]; then
              echo "ROOT_TYPE=kernelsu"
            elif command -v apd >/dev/null 2>&1 || [ -d /data/adb/ap ]; then
              echo "ROOT_TYPE=apatch"
            else
              echo "ROOT_TYPE=other"
            fi
            echo "---MODULES_START---"
            for d in /data/adb/modules/*; do
              [ -d "${'$'}d" ] || continue
              name=${'$'}(basename "${'$'}d")
              if [ -f "${'$'}d/disable" ] || [ -f "${'$'}d/remove" ]; then
                echo "off:${'$'}name"
              else
                echo "on:${'$'}name"
              fi
            done
            echo "---MODULES_END---"
        """.trimIndent()

        val out = execSuRaw(cmd, 4500) ?: ""
        var rootType = "unknown"
        var magiskVer = ""
        var zygiskEnabled = false
        var denyListEnforced = false
        val denyPackages = LinkedHashSet<String>()
        val activeModules = mutableListOf<String>()
        var shamikoActive = false

        var section = ""
        for (rawLine in out.lines()) {
            val line = rawLine.trim()
            when {
                line == "---DENYLIST_START---" -> { section = "denylist"; continue }
                line == "---DENYLIST_END---" -> { section = ""; continue }
                line == "---MODULES_START---" -> { section = "modules"; continue }
                line == "---MODULES_END---" -> { section = ""; continue }
            }
            if (section == "denylist") {
                val pkg = line.substringBefore('|').trim()
                if (pkgRegex.matches(pkg)) denyPackages.add(pkg)
            } else if (section == "modules") {
                if (line.startsWith("on:")) {
                    val mod = line.removePrefix("on:")
                    activeModules.add(mod)
                    val low = mod.lowercase()
                    if (low.contains("shamiko") || low.contains("zygisk_assistant") || low.contains("zygisk-assistant")) {
                        shamikoActive = true
                    }
                }
            } else {
                when {
                    line.startsWith("ROOT_TYPE=") -> rootType = line.removePrefix("ROOT_TYPE=")
                    line.startsWith("MAGISK_VER=") -> magiskVer = line.removePrefix("MAGISK_VER=")
                    line.startsWith("ZYGISK=") -> zygiskEnabled = line.removePrefix("ZYGISK=").contains("1")
                    line.startsWith("DENYLIST_ENFORCED=") -> denyListEnforced = line.removePrefix("DENYLIST_ENFORCED=") == "1"
                }
            }
        }

        val mergedProtected = if (rootType == "magisk") {
            val combined = LinkedHashSet<String>(denyPackages)
            combined.toList()
        } else {
            savedList
        }

        return JSONObject().apply {
            put("hasRoot", true)
            put("rootType", rootType)
            put("magiskVer", magiskVer)
            put("zygiskEnabled", zygiskEnabled)
            put("denyListEnforced", denyListEnforced)
            put("shamikoActive", shamikoActive)
            put("hmaInstalled", hmaPkg.isNotEmpty())
            put("hmaPackage", hmaPkg)
            put("protectedApps", JSONArray(mergedProtected))
            put("modules", JSONArray(activeModules))
        }.toString()
    }

    fun applyRootIsolation(context: Context, selectedJson: String, prevJson: String): String {
        val selected = LinkedHashSet<String>()
        val prev = LinkedHashSet<String>()
        try {
            val sArr = JSONArray(selectedJson)
            for (i in 0 until sArr.length()) {
                val p = sArr.optString(i, "").trim()
                if (pkgRegex.matches(p)) selected.add(p)
            }
            val pArr = JSONArray(prevJson)
            for (i in 0 until pArr.length()) {
                val p = pArr.optString(i, "").trim()
                if (pkgRegex.matches(p)) prev.add(p)
            }
        } catch (_: Exception) {
            return resultJson(false, "Некорректный список пакетов")
        }

        context.getSharedPreferences("auraos_root_isolation", Context.MODE_PRIVATE)
            .edit()
            .putString("protected_pkgs", JSONArray(selected.toList()).toString())
            .apply()

        if (!hasRoot()) {
            return resultJson(false, "Нужен Root-доступ (выдай права в Magisk / KernelSU)")
        }

        val toRemove = prev.filter { it !in selected }
        val sb = StringBuilder()
        sb.appendLine("ROOT_MODE=unknown")
        sb.appendLine("SHAMIKO=0")
        sb.appendLine("REBOOT_NEEDED=0")
        sb.appendLine("for d in /data/adb/modules/*; do")
        sb.appendLine("  [ -d \"\$d\" ] || continue")
        sb.appendLine("  [ -f \"\$d/disable\" ] || [ -f \"\$d/remove\" ] && continue")
        sb.appendLine("  bn=\$(basename \"\$d\" | tr 'A-Z' 'a-z')")
        sb.appendLine("  case \"\$bn\" in *shamiko*|*zygisk_assistant*|*zygisk-assistant*) SHAMIKO=1 ;; esac")
        sb.appendLine("done")
        sb.appendLine("if command -v magisk >/dev/null 2>&1; then")
        sb.appendLine("  ROOT_MODE=magisk")
        sb.appendLine("  ZVAL=\$(magisk --sqlite \"SELECT value FROM settings WHERE key='zygisk'\" 2>/dev/null)")
        sb.appendLine("  if ! echo \"\$ZVAL\" | grep -q '1'; then")
        sb.appendLine("    magisk --sqlite \"REPLACE INTO settings (key,value) VALUES('zygisk',1)\" 2>/dev/null || true")
        sb.appendLine("    REBOOT_NEEDED=1")
        sb.appendLine("  fi")
        sb.appendLine("  if [ \"\$SHAMIKO\" = \"1\" ]; then")
        sb.appendLine("    magisk --denylist disable >/dev/null 2>&1 || true")
        sb.appendLine("  else")
        sb.appendLine("    magisk --denylist enable >/dev/null 2>&1 || true")
        sb.appendLine("  fi")
        for (pkg in toRemove) {
            sb.appendLine("  magisk --denylist rm $pkg >/dev/null 2>&1 || true")
        }
        for (pkg in selected) {
            sb.appendLine("  magisk --denylist add $pkg >/dev/null 2>&1 || true")
            sb.appendLine("  am force-stop $pkg >/dev/null 2>&1 || true")
        }
        sb.appendLine("elif command -v ksud >/dev/null 2>&1 || [ -d /data/adb/ksu ]; then")
        sb.appendLine("  ROOT_MODE=kernelsu")
        for (pkg in selected) {
            sb.appendLine("  am force-stop $pkg >/dev/null 2>&1 || true")
        }
        sb.appendLine("else")
        for (pkg in selected) {
            sb.appendLine("  am force-stop $pkg >/dev/null 2>&1 || true")
        }
        sb.appendLine("fi")
        sb.appendLine("echo \"RES:\$ROOT_MODE:\$SHAMIKO:\$REBOOT_NEEDED\"")

        val out = execSuRaw(sb.toString(), 12000)
            ?: return resultJson(false, "Таймаут применения изоляции Root")
        val resLine = out.lines().firstOrNull { it.startsWith("RES:") } ?: "RES:unknown:0:0"
        val parts = resLine.split(":")
        val mode = parts.getOrNull(1) ?: "unknown"
        val shamiko = parts.getOrNull(2) == "1"
        val rebootNeeded = parts.getOrNull(3) == "1"

        val msg = when (mode) {
            "magisk" -> {
                val base = if (shamiko) {
                    "Изолировано ${selected.size} прил. (DenyList + Shamiko режим)"
                } else {
                    "Изолировано ${selected.size} прил. (Magisk DenyList включён)"
                }
                if (rebootNeeded) "$base. Включён Zygisk — нужна перезагрузка!" else base
            }
            "kernelsu" -> "Выбрано ${selected.size} прил. Процессы перезапущены (в KernelSU отключи выдачу su для них)"
            else -> "Сохранено ${selected.size} прил., процессы остановлены"
        }

        return JSONObject().apply {
            put("ok", true)
            put("message", msg)
            put("mode", mode)
            put("shamikoActive", shamiko)
            put("rebootNeeded", rebootNeeded)
            put("count", selected.size)
        }.toString()
    }

    private fun execSuRaw(cmd: String, timeoutMs: Long): String? {
        return try {
            val proc = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
            val done = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!done) {
                proc.destroyForcibly()
                return null
            }
            proc.inputStream.bufferedReader().readText()
        } catch (_: Exception) {
            null
        }
    }

    private fun runSu(cmd: String, successMsg: String, timeoutMs: Long = 3500): String {
        if (!hasRoot()) {
            return resultJson(false, "Нужен Root-доступ (выдай права в Magisk / KernelSU)")
        }
        return try {
            val proc = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val done = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!done) {
                proc.destroyForcibly()
                return resultJson(false, "Таймаут команды su")
            }
            if (proc.exitValue() == 0) {
                resultJson(true, successMsg)
            } else {
                val err = proc.inputStream.bufferedReader().readText().trim()
                resultJson(false, if (err.isNotEmpty()) err else "Ошибка выполнения команды")
            }
        } catch (e: Exception) {
            resultJson(false, "Ошибка su: ${e.message}")
        }
    }

    private fun resultJson(ok: Boolean, message: String): String {
        return JSONObject().apply {
            put("ok", ok)
            put("message", message)
        }.toString()
    }
}
