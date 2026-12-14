package com.auraos.customizer

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class AuraNotificationListener : NotificationListenerService() {

    private var lastNotifKey = ""
    private var lastNotifTimeMs = 0L
    private var lastMediaKey = ""
    private var lastMediaTimeMs = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val cfg = WidgetPrefs.load(this)
        if (!cfg.islandEnabled) return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val isMedia = extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
        val isOngoing = sbn.isOngoing ||
            (notification.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE)) != 0
        if (isOngoing && !isMedia) return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        val now = System.currentTimeMillis()
        val key = "${sbn.packageName}|$title|$text"
        if (isMedia) {
            if (key == lastMediaKey && (now - lastMediaTimeMs) < 10_000L) return
            lastMediaKey = key
            lastMediaTimeMs = now
        } else {
            if (key == lastNotifKey && (now - lastNotifTimeMs) < 2500L) return
            lastNotifKey = key
            lastNotifTimeMs = now
        }

        val appLabel = try {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            sbn.packageName
        }

        val intent = Intent(this, AuraOverlayService::class.java).apply {
            action = if (isMedia) AuraOverlayService.ACTION_MEDIA_UPDATE else AuraOverlayService.ACTION_NOTIF_POSTED
            putExtra("pkg", sbn.packageName)
            putExtra("app", appLabel)
            putExtra("title", title)
            putExtra("text", text)
        }
        try {
            startService(intent)
        } catch (_: Exception) {}
    }

    companion object {
        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val cn = ComponentName(context, AuraNotificationListener::class.java).flattenToString()
            return flat.contains(cn) || flat.contains(context.packageName)
        }

        fun sendMediaAction(context: Context, keyCode: Int) {
            try {
                val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val cn = ComponentName(context, AuraNotificationListener::class.java)
                val controllers = msm.getActiveSessions(cn)
                val ctrl: MediaController = controllers.firstOrNull {
                    val st = it.playbackState?.state
                    st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_PAUSED
                } ?: controllers.firstOrNull() ?: return

                when (keyCode) {
                    1 -> ctrl.transportControls.skipToPrevious()
                    2 -> {
                        val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
                        if (playing) ctrl.transportControls.pause() else ctrl.transportControls.play()
                    }
                    3 -> ctrl.transportControls.skipToNext()
                }
            } catch (_: Exception) {}
        }
    }
}
