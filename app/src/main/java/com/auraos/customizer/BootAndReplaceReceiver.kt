package com.auraos.customizer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

class BootAndReplaceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val pending = goAsync()
        Thread {
            try {
                val cfg = WidgetPrefs.load(context)
                if (cfg.autoKeepWallpaper) {
                    TendiesRepository.ensureBuiltIn(context)
                    RootBridge.ensureTendiesWallpaper(context, forceSet = true)
                }
                if ((cfg.islandEnabled || cfg.homeBarEnabled) && Settings.canDrawOverlays(context)) {
                    try {
                        context.startForegroundService(Intent(context, AuraOverlayService::class.java))
                    } catch (_: Exception) {}
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
