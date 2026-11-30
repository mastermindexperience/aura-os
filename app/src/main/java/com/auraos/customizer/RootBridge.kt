package com.auraos.customizer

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

    fun applyTweak(tweakId: String): String {
        val cmd = when (tweakId) {
            "ios_anim" ->
                "settings put global window_animation_scale 1.15 && settings put global transition_animation_scale 1.15 && settings put global animator_duration_scale 1.0"
            "fast_anim" ->
                "settings put global window_animation_scale 0.75 && settings put global transition_animation_scale 0.75 && settings put global animator_duration_scale 0.75"
            "clean_statusbar" ->
                "settings put secure icon_blacklist alarm_clock,headset,nfc,volte,vowifi"
            "ios_gestural_bar" ->
                "settings put system gesture_navbar_length_mode 2 2>/dev/null; settings put system navigation_bar_hint 0 2>/dev/null; cmd overlay enable com.android.internal.systemui.navbar.gestural_wide_back 2>/dev/null || cmd overlay enable com.android.internal.systemui.navbar.gestural 2>/dev/null || true"
            "hide_sys_pill" ->
                "settings put system navigation_bar_hint 0 2>/dev/null; settings put secure navigation_bar_hint 0 2>/dev/null; settings put secure gesture_navbar_length_mode 0 2>/dev/null; settings put system gesture_navbar_length_mode 0 2>/dev/null; for o in \$(cmd overlay list 2>/dev/null | grep -E 'gestural.*no_hint|navbar.*hide' | sed 's/\\[.*\\] //'); do cmd overlay enable \"\$o\" 2>/dev/null; done; true"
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
                "settings put system haptic_feedback_enabled 1 && settings put system vibrate_on 1"
            "reset_all" ->
                "settings put global window_animation_scale 1.0 && settings put global transition_animation_scale 1.0 && settings put global animator_duration_scale 1.0 && settings delete secure icon_blacklist && settings put system navigation_bar_hint 1 2>/dev/null; settings put system gesture_navbar_length_mode 1 2>/dev/null; true"
            else -> return resultJson(false, "Неизвестный твик: $tweakId")
        }

        return runSu(cmd, when (tweakId) {
            "ios_anim" -> "Плавные анимации (1.15×) применены"
            "fast_anim" -> "Быстрые анимации (0.75×) применены"
            "clean_statusbar" -> "Статус-бар очищен в стиле iOS"
            "ios_gestural_bar" -> "Широкий режим жестов применён"
            "hide_sys_pill" -> "Скрытие штатной полоски отправлено"
            "hz_120" -> "Зафиксировано 120 Гц"
            "hz_auto" -> "Включена адаптивная частота 60–120 Гц"
            "set_default_launcher" -> "AuraOS назначен лаунчером по умолчанию!"
            "toggle_wifi" -> "Wi-Fi переключён"
            "toggle_bt" -> "Bluetooth переключён"
            "toggle_data" -> "Мобильная сеть переключена"
            "take_screenshot" -> "Скриншот сделан"
            "haptic_ios" -> "Тактильный отклик включён"
            "reset_all" -> "Системные твики сброшены"
            else -> "Готово"
        })
    }

    fun setBrightness(level: Int): Boolean {
        val clamped = level.coerceIn(10, 255)
        val res = runSu("settings put system screen_brightness_mode 0 && settings put system screen_brightness $clamped", "OK")
        return res.contains("\"ok\":true")
    }

    private fun runSu(cmd: String, successMsg: String): String {
        if (!hasRoot()) {
            return resultJson(false, "Нужен Root-доступ (выдай права в Magisk / KernelSU)")
        }
        return try {
            val proc = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val done = proc.waitFor(3500, TimeUnit.MILLISECONDS)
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
