package com.auraos.customizer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

object UpdateManager {

    fun checkLatest(context: Context, repoSlug: String): String {
        val cleanRepo = repoSlug.trim().removePrefix("https://github.com/").trim('/')
        if (!cleanRepo.contains("/") || cleanRepo.contains(" ")) {
            return errJson("Укажи репозиторий в формате username/repo")
        }

        return try {
            val url = URL("https://api.github.com/repos/$cleanRepo/releases/latest")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "AuraOS-Android-Updater")
            }

            val code = conn.responseCode
            if (code == 404) {
                return errJson("Релизы не найдены в $cleanRepo (создай Release на GitHub)")
            }
            if (code !in 200..299) {
                return errJson("GitHub API вернул код $code")
            }

            val body = conn.inputStream.bufferedReader().readText()
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").trim()
            val remoteVer = tag.removePrefix("v").removePrefix("V")
            val currentVer = getCurrentVersion(context)
            val notes = json.optString("body", "").take(300)

            var apkUrl = ""
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val name = a.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = a.optString("browser_download_url", "")
                        break
                    }
                }
            }

            val hasUpdate = isNewerVersion(remoteVer, currentVer)
            JSONObject().apply {
                put("ok", true)
                put("currentVersion", currentVer)
                put("latestVersion", remoteVer.ifEmpty { tag })
                put("hasUpdate", hasUpdate)
                put("apkUrl", apkUrl)
                put("notes", notes)
            }.toString()
        } catch (e: Exception) {
            errJson("Ошибка проверки: ${e.message ?: "нет сети"}")
        }
    }

    fun downloadAndInstall(context: Context, apkUrl: String): String {
        if (!apkUrl.startsWith("https://")) {
            return errJson("Некорректная ссылка на APK")
        }
        return try {
            val outFile = File(context.cacheDir, "auraos-update.apk")
            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10000
                readTimeout = 30000
                setRequestProperty("User-Agent", "AuraOS-Android-Updater")
            }
            if (conn.responseCode !in 200..299) {
                return errJson("Не удалось скачать APK (код ${conn.responseCode})")
            }
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            }

            // Try clean root install first if root is available, else native PackageInstaller
            if (RootBridge.hasRoot()) {
                val proc = ProcessBuilder("su", "-c", "pm install -r \"${outFile.absolutePath}\"")
                    .redirectErrorStream(true)
                    .start()
                val done = proc.waitFor(30000, TimeUnit.MILLISECONDS)
                if (done && proc.exitValue() == 0) {
                    return JSONObject().apply {
                        put("ok", true)
                        put("message", "Обновление установлено через Root!")
                    }.toString()
                }
            }

            installViaPackageInstaller(context, outFile)
            JSONObject().apply {
                put("ok", true)
                put("message", "APK скачан — подтверди установку на экране")
            }.toString()
        } catch (e: Exception) {
            errJson("Ошибка загрузки: ${e.message}")
        }
    }

    private fun installViaPackageInstaller(context: Context, apkFile: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("auraos_update", 0, apkFile.length()).use { out ->
                apkFile.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                action = "com.auraos.customizer.INSTALL_COMPLETE"
            }
            val pending = PendingIntent.getActivity(
                context,
                sessionId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            session.commit(pending.intentSender)
        }
    }

    fun getCurrentVersion(context: Context): String {
        return try {
            val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pi.versionName ?: "1.1.0"
        } catch (_: Exception) {
            "1.1.0"
        }
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val r = remote.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val c = current.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val max = maxOf(r.size, c.size)
        for (i in 0 until max) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    private fun errJson(msg: String): String = JSONObject().apply {
        put("ok", false)
        put("message", msg)
    }.toString()
}
