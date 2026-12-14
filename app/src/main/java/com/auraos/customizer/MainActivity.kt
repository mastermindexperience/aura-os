package com.auraos.customizer

import android.annotation.SuppressLint
import android.app.Activity
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageInstaller
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {

    private var webView: WebView? = null
    private var pendingTab: String = ""

    @Suppress("DEPRECATION")
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingTab = intent?.getStringExtra("open_tab").orEmpty()

        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        val wv = WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                cacheMode = WebSettings.LOAD_NO_CACHE
            }
            webViewClient = WebViewClient()
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
            loadUrl("file:///android_asset/www/index.html")
        }
        webView = wv
        setContentView(wv)
        handleInstallIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val tab = intent.getStringExtra("open_tab").orEmpty()
        if (tab == "ai") {
            webView?.evaluateJavascript("window.openAuraAiDialog && window.openAuraAiDialog();", null)
        }
        handleInstallIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun handleInstallIntent(intent: Intent?) {
        if (intent?.action != "com.auraos.customizer.INSTALL_COMPLETE") return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            if (confirmIntent != null) {
                startActivity(confirmIntent)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        webView?.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
        val cfg = WidgetPrefs.load(this)
        if (cfg.autoKeepWallpaper) {
            Thread { RootBridge.ensureTendiesWallpaper(this@MainActivity, forceSet = false) }.start()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 602 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            var name: String? = null
            try {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) name = c.getString(0)
                }
            } catch (_: Exception) {}
            val imported = TendiesRepository.importFromUri(this, uri, name)
            if (imported != null) {
                sendBroadcast(Intent(TendiesWallpaperService.ACTION_RELOAD_TENDIES).setPackage(packageName))
                webView?.evaluateJavascript("window.onTendiesUpdated && window.onTendiesUpdated(true);", null)
            } else {
                webView?.evaluateJavascript("window.onTendiesUpdated && window.onTendiesUpdated(false);", null)
            }
        }
    }

    override fun onDestroy() {
        webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.removeJavascriptInterface("AndroidBridge")
            wv.destroy()
        }
        webView = null
        super.onDestroy()
    }

    private fun applyOverlayState(cfg: WidgetConfig) {
        val intent = Intent(this, AuraOverlayService::class.java)
        if ((cfg.islandEnabled || cfg.homeBarEnabled) && Settings.canDrawOverlays(this)) {
            startForegroundService(intent)
        } else {
            stopService(intent)
        }
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun getConfig(): String = WidgetPrefs.load(this@MainActivity).toJson()

        @JavascriptInterface
        fun saveConfig(json: String) {
            AppHelper.clearCache()
            val cfg = WidgetPrefs.save(this@MainActivity, json)
            WidgetRenderer.refreshAll(this@MainActivity)
            sendBroadcast(Intent(TendiesWallpaperService.ACTION_REFRESH_PREFS).setPackage(packageName))
            if (cfg.autoKeepWallpaper && !RootBridge.isTendiesWallpaperActive(this@MainActivity)) {
                Thread { RootBridge.ensureTendiesWallpaper(this@MainActivity, forceSet = false) }.start()
            }
            runOnUiThread { applyOverlayState(cfg) }
        }

        @JavascriptInterface
        fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(this@MainActivity)

        @JavascriptInterface
        fun requestOverlayPermission() {
            runOnUiThread {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
        }

        @JavascriptInterface
        fun hasNotificationAccess(): Boolean = AuraNotificationListener.isEnabled(this@MainActivity)

        @JavascriptInterface
        fun requestNotificationAccess() {
            runOnUiThread {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }

        @JavascriptInterface
        fun hasWriteSettings(): Boolean = Settings.System.canWrite(this@MainActivity)

        @JavascriptInterface
        fun requestWriteSettings() {
            runOnUiThread {
                val intent = Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:$packageName")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
        }

        @JavascriptInterface
        fun startIslandTimer(seconds: Int) {
            runOnUiThread {
                val intent = Intent(this@MainActivity, AuraOverlayService::class.java).apply {
                    action = AuraOverlayService.ACTION_START_TIMER
                    putExtra("seconds", seconds)
                }
                startForegroundService(intent)
            }
        }

        @JavascriptInterface
        fun getAppVersion(): String = UpdateManager.getCurrentVersion(this@MainActivity)

        @JavascriptInterface
        fun checkUpdates(repoSlug: String): String =
            UpdateManager.checkLatest(this@MainActivity, repoSlug)

        @JavascriptInterface
        fun installUpdate(apkUrl: String): String =
            UpdateManager.downloadAndInstall(this@MainActivity, apkUrl)

        @JavascriptInterface
        fun getTelemetry(): String = TelemetryHelper.collect(this@MainActivity).toJson()

        @JavascriptInterface
        fun getInstalledApps(): String = AppHelper.getInstalledLauncherAppsJson(this@MainActivity)

        @JavascriptInterface
        fun pinWidget(widgetType: String): Boolean {
            val awm = AppWidgetManager.getInstance(this@MainActivity)
            if (!awm.isRequestPinAppWidgetSupported) return false
            val cls = when (widgetType) {
                "battery" -> BatteryWidgetProvider::class.java
                "calendar" -> CalendarWidgetProvider::class.java
                "stack" -> SmartStackWidgetProvider::class.java
                "dock" -> DockWidgetProvider::class.java
                else -> ClockWidgetProvider::class.java
            }
            val provider = ComponentName(this@MainActivity, cls)
            return awm.requestPinAppWidget(provider, null, null)
        }

        @JavascriptInterface
        fun applyTweak(tweakId: String): String = RootBridge.applyTweak(tweakId, this@MainActivity)

        @JavascriptInterface
        fun getRomTweakState(): String = RootBridge.getRomTweakStateJson(this@MainActivity)

        @JavascriptInterface
        fun getRootIsolationState(): String = RootBridge.getRootIsolationStateJson(this@MainActivity)

        @JavascriptInterface
        fun applyRootIsolation(selectedJson: String, prevJson: String): String =
            RootBridge.applyRootIsolation(this@MainActivity, selectedJson, prevJson)

        @JavascriptInterface
        fun openAppPackage(pkg: String): Boolean {
            return try {
                val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runOnUiThread { startActivity(intent) }
                true
            } catch (_: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun setDefaultLauncher(): String {
            if (RootBridge.hasRoot()) {
                val res = RootBridge.applyTweak("set_default_launcher")
                if (res.contains("\"ok\":true")) {
                    runOnUiThread {
                        startActivity(Intent(this@MainActivity, LauncherActivity::class.java))
                    }
                    return res
                }
            }
            runOnUiThread {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val rm = getSystemService(RoleManager::class.java)
                        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                            @Suppress("DEPRECATION")
                            startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 501)
                            return@runOnUiThread
                        }
                    }
                    startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                }
            }
            return "{\"ok\":true,\"message\":\"Выбери AuraOS в системном окне\"}"
        }

        @JavascriptInterface
        fun openLauncherPreview() {
            runOnUiThread {
                startActivity(Intent(this@MainActivity, LauncherActivity::class.java))
            }
        }

        @JavascriptInterface
        fun getTendiesPacks(): String = TendiesRepository.listPacksJson(this@MainActivity)

        @JavascriptInterface
        fun selectTendiesPack(id: String): Boolean {
            TendiesRepository.setActivePackId(this@MainActivity, id)
            sendBroadcast(Intent(TendiesWallpaperService.ACTION_RELOAD_TENDIES).setPackage(packageName))
            return true
        }

        @JavascriptInterface
        fun importTendiesFile() {
            runOnUiThread {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                @Suppress("DEPRECATION")
                startActivityForResult(intent, 602)
            }
        }

        @JavascriptInterface
        fun applyTendiesWallpaper() {
            runOnUiThread {
                try {
                    val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                        putExtra(
                            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                            ComponentName(this@MainActivity, TendiesWallpaperService::class.java)
                        )
                    }
                    startActivity(intent)
                } catch (_: Exception) {
                    try {
                        startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                    } catch (_: Exception) {}
                }
            }
        }

        @JavascriptInterface
        fun exportMagiskModule(): String {
            return try {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, "aura-ios-module.zip")
                    put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return ""
                assets.open("aura-ios-module.zip").use { input ->
                    contentResolver.openOutputStream(uri)?.use { output ->
                        input.copyTo(output)
                    }
                }
                "Download/aura-ios-module.zip"
            } catch (_: Exception) {
                ""
            }
        }

        @JavascriptInterface
        fun consumeInitialTab(): String {
            val t = pendingTab
            pendingTab = ""
            return t
        }

        @JavascriptInterface
        fun openExternalUrl(url: String) {
            runOnUiThread {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun askAiMentor(apiKey: String, prompt: String): String {
            val key = apiKey.trim()
            if (key.isEmpty()) {
                return org.json.JSONObject().apply {
                    put("ok", false)
                    put("message", "Вставь бесплатный API-ключ Google AI Studio или открой Gemini в браузере.")
                }.toString()
            }
            return try {
                val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + java.net.URLEncoder.encode(key, "UTF-8")
                val conn = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 25000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                val body = org.json.JSONObject().apply {
                    put("contents", org.json.JSONArray().put(org.json.JSONObject().apply {
                        put("parts", org.json.JSONArray().put(org.json.JSONObject().apply {
                            put("text", "Ты — дружелюбный ИИ-наставник в телефоне пользователя (AuraOS / Infinix Note 30 Pro / Rust). Отвечай кратко и по делу на русском.\n\nЗапрос пользователя:\n$prompt")
                        }))
                    }))
                }.toString()
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader()?.readText().orEmpty()
                if (code !in 200..299) {
                    org.json.JSONObject().apply {
                        put("ok", false)
                        put("message", "Ошибка Gemini ($code): проверь ключ или сеть.")
                    }.toString()
                } else {
                    val j = org.json.JSONObject(raw)
                    val text = j.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        .orEmpty()
                    org.json.JSONObject().apply {
                        put("ok", text.isNotBlank())
                        put("text", text.ifBlank { "Пустой ответ от модели" })
                    }.toString()
                }
            } catch (e: Exception) {
                org.json.JSONObject().apply {
                    put("ok", false)
                    put("message", "Нет соединения с Gemini: ${e.message}")
                }.toString()
            }
        }
    }
}
