package com.auraos.customizer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

object AppHelper {

    fun getInstalledLauncherAppsJson(context: Context): String {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(mainIntent, 0)
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }

        val arr = JSONArray()
        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (pkg == context.packageName) continue
            val label = ri.loadLabel(pm).toString()
            val iconB64 = try {
                val bmp = drawableToSquircleBitmap(ri.loadIcon(pm), 72)
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 85, out)
                bmp.recycle()
                "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            } catch (_: Exception) {
                ""
            }
            arr.put(JSONObject().apply {
                put("pkg", pkg)
                put("label", label)
                put("icon", iconB64)
            })
        }
        return arr.toString()
    }

    fun resolveDefaultDockApps(context: Context): List<String> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed = pm.queryIntentActivities(mainIntent, 0)
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName }
            .distinct()

        val preferred = listOf(
            listOf("com.google.android.dialer", "com.android.dialer", "com.android.contacts"),
            listOf("org.telegram.messenger", "com.google.android.apps.messaging", "com.android.mms", "com.whatsapp"),
            listOf("com.android.chrome", "com.brave.browser", "org.mozilla.firefox", "com.google.android.googlequicksearchbox"),
            listOf("com.android.camera2", "com.mediatek.camera", "com.transsion.camera", "com.google.android.GoogleCamera", "com.android.camera")
        )

        val picked = mutableListOf<String>()
        for (group in preferred) {
            val match = group.firstOrNull { it in installed }
            if (match != null) picked.add(match)
        }
        for (pkg in installed) {
            if (picked.size >= 4) break
            if (pkg !in picked) picked.add(pkg)
        }
        return picked.take(4)
    }

    fun loadSquircleIcon(context: Context, pkg: String, sizePx: Int = 96): Bitmap? {
        return try {
            val drawable = context.packageManager.getApplicationIcon(pkg)
            drawableToSquircleBitmap(drawable, sizePx)
        } catch (_: Exception) {
            null
        }
    }

    private fun drawableToSquircleBitmap(drawable: Drawable, size: Int): Bitmap {
        val raw = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val rawCanvas = Canvas(raw)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(rawCanvas)

        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val radius = size * 0.24f
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(raw, 0f, 0f, paint)
        raw.recycle()
        return output
    }
}
