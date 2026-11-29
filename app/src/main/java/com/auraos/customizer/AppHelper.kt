package com.auraos.customizer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Base64
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

data class LauncherAppInfo(
    val pkg: String,
    val label: String,
    val category: String
)

object AppHelper {

    private val iconCache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun clearCache() {
        iconCache.evictAll()
    }

    fun getLauncherApps(context: Context): List<LauncherAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(mainIntent, 0)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
            .map { ri ->
                val pkg = ri.activityInfo.packageName
                val label = ri.loadLabel(pm).toString()
                LauncherAppInfo(pkg, label, categorize(pkg, label))
            }
            .sortedBy { it.label.lowercase() }
    }

    fun getInstalledLauncherAppsJson(context: Context): String {
        val cfg = WidgetPrefs.load(context)
        val apps = getLauncherApps(context)
        val arr = JSONArray()
        for (app in apps) {
            val iconB64 = try {
                val bmp = loadSquircleIcon(context, app.pkg, app.label, cfg.iconPack, 72)
                if (bmp != null) {
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.PNG, 85, out)
                    "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                } else ""
            } catch (_: Exception) {
                ""
            }
            arr.put(JSONObject().apply {
                put("pkg", app.pkg)
                put("label", app.label)
                put("icon", iconB64)
            })
        }
        return arr.toString()
    }

    fun resolveDefaultDockApps(context: Context): List<String> {
        val installed = getLauncherApps(context).map { it.pkg }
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

    fun loadSquircleIcon(
        context: Context,
        pkg: String,
        label: String = "",
        iconPack: String = "ios15",
        sizePx: Int = 96
    ): Bitmap? {
        val cacheKey = "$iconPack:$sizePx:$pkg"
        iconCache.get(cacheKey)?.let { if (!it.isRecycled) return it }

        val bmp = try {
            if (iconPack == "ios15") {
                IosIconPack.renderIfMatched(pkg, label, sizePx)
                    ?: drawableToSquircleBitmap(context.packageManager.getApplicationIcon(pkg), sizePx)
            } else {
                drawableToSquircleBitmap(context.packageManager.getApplicationIcon(pkg), sizePx)
            }
        } catch (_: Exception) {
            null
        }
        if (bmp != null) {
            iconCache.put(cacheKey, bmp)
        }
        return bmp
    }

    private fun categorize(pkg: String, label: String): String {
        val s = "$pkg $label".lowercase()
        return when {
            s.contains("telegram") || s.contains("whatsapp") || s.contains("discord") || s.contains("vk") || s.contains("instagram") || s.contains("dialer") || s.contains("messaging") -> "Социальные"
            s.contains("chrome") || s.contains("browser") || s.contains("youtube") || s.contains("music") || s.contains("spotify") || s.contains("camera") || s.contains("photos") || s.contains("gallery") -> "Медиа и веб"
            s.contains("settings") || s.contains("magisk") || s.contains("kernelsu") || s.contains("files") || s.contains("clock") || s.contains("calc") || s.contains("calendar") || s.contains("gemini") || s.contains("bard") -> "Утилиты"
            else -> "Прочее"
        }
    }

    private fun drawableToSquircleBitmap(drawable: Drawable, size: Int): Bitmap {
        val raw = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val rawCanvas = Canvas(raw)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            // Draw AdaptiveIcon background & foreground edge-to-edge without circular ROM mask
            val padBg = (size * 0.18f).toInt()
            drawable.background?.let { bg ->
                bg.setBounds(-padBg, -padBg, size + padBg, size + padBg)
                bg.draw(rawCanvas)
            } ?: run {
                rawCanvas.drawColor(android.graphics.Color.parseColor("#1C1C1E"))
            }
            val padFg = (size * 0.14f).toInt()
            drawable.foreground?.let { fg ->
                fg.setBounds(-padFg, -padFg, size + padFg, size + padFg)
                fg.draw(rawCanvas)
            }
        } else {
            // Wrap legacy/round icons inside an iOS white squircle card
            rawCanvas.drawColor(android.graphics.Color.parseColor("#F2F2F7"))
            val inset = (size * 0.12f).toInt()
            drawable.setBounds(inset, inset, size - inset, size - inset)
            drawable.draw(rawCanvas)
        }

        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val radius = size * 0.225f
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(raw, 0f, 0f, paint)
        raw.recycle()
        return output
    }
}
