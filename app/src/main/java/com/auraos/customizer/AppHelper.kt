package com.auraos.customizer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.Base64
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

data class LauncherAppInfo(
    val pkg: String,
    val label: String,
    val category: String,
    val componentName: ComponentName? = null,
    val userHandle: UserHandle? = null
)

object AppHelper {

    private val excludedPkgKeywords = listOf(
        "revanced",
        "rvx",
        "vanced",
        "microg",
        "gmscore",
        "magisk",
        "kernelsu",
        "ksunext",
        "sukisu",
        "apatch",
        "lsposed",
        "edxposed",
        "xposed",
        "zygisk",
        "shamiko",
        "hidemyapplist",
        "trickystore",
        "playintegrity",
        "integritycheck",
        "keyattestation",
        "superuser",
        "supersu",
        "rootchecker",
        "rootcheck",
        "sota.quiet"
    )

    private val excludedLabelKeywords = listOf(
        "revanced",
        "vanced",
        "microg",
        "gmscore",
        "magisk",
        "kernelsu",
        "apatch",
        "lsposed",
        "xposed",
        "zygisk",
        "shamiko",
        "hide my applist",
        "tricky store",
        "trickystore",
        "play integrity",
        "key attestation",
        "superuser",
        "supersu",
        "root checker",
        "root check"
    )

    fun isExcludedApp(pkg: String, label: String): Boolean {
        val p = pkg.lowercase()
        val l = label.lowercase()
        return excludedPkgKeywords.any { p.contains(it) } ||
            excludedLabelKeywords.any { l.contains(it) }
    }

    private val iconCache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun clearCache() {
        iconCache.evictAll()
    }

    fun getLauncherApps(context: Context): List<LauncherAppInfo> {
        val pm = context.packageManager
        val discovered = LinkedHashMap<String, LauncherAppInfo>()

        // 1. Query via LauncherApps across all user profiles (main, cloned, work)
        try {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
            val profiles = userManager?.userProfiles ?: listOf(Process.myUserHandle())
            if (launcherApps != null) {
                for (profile in profiles) {
                    val activities = try {
                        launcherApps.getActivityList(null, profile)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    for (lai in activities) {
                        val comp = lai.componentName
                        val pkg = comp.packageName
                        if (pkg == context.packageName) continue
                        val label = lai.label?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                        if (isExcludedApp(pkg, label)) continue
                        val key = "$pkg@${profile.hashCode()}"
                        if (!discovered.containsKey(key) && !discovered.containsKey(pkg)) {
                            val mapKey = if (profile == Process.myUserHandle()) pkg else key
                            discovered[mapKey] = LauncherAppInfo(
                                pkg = pkg,
                                label = label,
                                category = categorize(pkg, label),
                                componentName = comp,
                                userHandle = profile
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 2. Fallback / merge with PackageManager MATCH_ALL so nothing launchable is missed
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) PackageManager.MATCH_ALL else 0
        for (ri in pm.queryIntentActivities(mainIntent, flags)) {
            val ai = ri.activityInfo ?: continue
            val pkg = ai.packageName
            if (pkg == context.packageName) continue
            if (discovered.containsKey(pkg)) continue
            val label = ri.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
            if (isExcludedApp(pkg, label)) continue
            discovered[pkg] = LauncherAppInfo(
                pkg = pkg,
                label = label,
                category = categorize(pkg, label),
                componentName = ComponentName(pkg, ai.name),
                userHandle = Process.myUserHandle()
            )
        }

        return discovered.values.sortedBy { it.label.lowercase() }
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
        sizePx: Int = 96,
        accentHex: String = "#0A84FF"
    ): Bitmap? {
        val cacheKey = "$iconPack:$sizePx:$accentHex:$pkg"
        iconCache.get(cacheKey)?.let { if (!it.isRecycled) return it }

        val bmp = try {
            when (iconPack) {
                "ios26" -> {
                    IosIconPack.renderIos26IfMatched(pkg, label, sizePx)
                        ?: drawableToStyledMonochromeBitmap(context.packageManager.getApplicationIcon(pkg), sizePx, "ios26", accentHex)
                }
                "nothing" -> {
                    IosIconPack.renderNothingIfMatched(pkg, label, sizePx)
                        ?: drawableToStyledMonochromeBitmap(context.packageManager.getApplicationIcon(pkg), sizePx, "nothing", accentHex)
                }
                "pixel" -> {
                    IosIconPack.renderPixelIfMatched(pkg, label, sizePx, accentHex)
                        ?: drawableToStyledMonochromeBitmap(context.packageManager.getApplicationIcon(pkg), sizePx, "pixel", accentHex)
                }
                "ios15" -> {
                    IosIconPack.renderIfMatched(pkg, label, sizePx)
                        ?: drawableToSquircleBitmap(context.packageManager.getApplicationIcon(pkg), sizePx)
                }
                else -> {
                    drawableToSquircleBitmap(context.packageManager.getApplicationIcon(pkg), sizePx)
                }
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

    private fun drawableToStyledMonochromeBitmap(
        drawable: Drawable,
        size: Int,
        style: String,
        accentHex: String
    ): Bitmap {
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val s = size.toFloat()
        val rect = RectF(0f, 0f, s, s)
        val radius = s * 0.225f
        val isCircle = style == "nothing" || style == "pixel"

        when (style) {
            "nothing" -> IosIconPack.drawNothingCircleBg(canvas, s)
            "pixel" -> IosIconPack.drawPixelCircleBg(canvas, s, accentHex)
            else -> IosIconPack.drawLiquidGlassSquircle(canvas, rect, radius, s)
        }

        val clip = Path().apply {
            if (isCircle) addCircle(s * 0.5f, s * 0.5f, s * 0.485f, Path.Direction.CW)
            else addRoundRect(rect, radius, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clip)

        val mono = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && drawable is AdaptiveIconDrawable) {
            drawable.monochrome
        } else null

        if (mono != null) {
            val pad = (size * 0.08f).toInt()
            mono.setBounds(-pad, -pad, size + pad, size + pad)
            mono.colorFilter = PorterDuffColorFilter(Color.parseColor("#EEF2F8"), PorterDuff.Mode.SRC_IN)
            mono.draw(canvas)
            mono.colorFilter = null
        } else {
            val fgBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val fgCanvas = Canvas(fgBitmap)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable && drawable.foreground != null) {
                val pad = (size * 0.09f).toInt()
                val fg = drawable.foreground
                fg.setBounds(-pad, -pad, size + pad, size + pad)
                fg.draw(fgCanvas)
            } else {
                val inset = (size * 0.18f).toInt()
                drawable.setBounds(inset, inset, size - inset, size - inset)
                drawable.draw(fgCanvas)
            }

            // Convert foreground to crisp silver-white monochrome glyph
            val cm = ColorMatrix().apply {
                setSaturation(0f)
                val boost = floatArrayOf(
                    1.15f, 0f, 0f, 0f, 55f,
                    0f, 1.15f, 0f, 0f, 58f,
                    0f, 0f, 1.18f, 0f, 65f,
                    0f, 0f, 0f, 0.96f, 0f
                )
                postConcat(ColorMatrix(boost))
            }
            val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(cm)
            }
            canvas.drawBitmap(fgBitmap, 0f, 0f, fgPaint)
            fgBitmap.recycle()
        }

        canvas.restore()
        if (!isCircle) {
            IosIconPack.drawLiquidGlassRim(canvas, rect, radius, s)
        }
        return output
    }
}
