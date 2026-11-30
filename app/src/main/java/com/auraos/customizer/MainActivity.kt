package com.auraos.customizer

import android.annotation.SuppressLint
import android.app.Activity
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
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {

    private var webView: WebView? = null

    @Suppress("DEPRECATION")
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
            val cfg = WidgetPrefs.save(this@MainActivity, json)
            WidgetRenderer.refreshAll(this@MainActivity)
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
        fun applyTweak(tweakId: String): String = RootBridge.applyTweak(tweakId)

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
    }
}
