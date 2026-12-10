package com.auraos.customizer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

object IosIconPack {

    fun resolveType(pkg: String, label: String): String? {
        val p = pkg.lowercase()
        val key = "$p ${label.lowercase()}"
        return when {
            p.contains("auraos") -> "auraos"
            key.contains("rustrush") -> "rustrush"
            key.contains("whatsapp") -> "whatsapp"
            p.contains("dialer") || key.contains("phone") || key.contains("телефон") -> "phone"
            p.contains("contacts") || key.contains("контакт") -> "contacts"
            key.contains("telegram") || p.contains("ayugram") -> "telegram"
            p.contains("messaging") || p.contains("mms") || key.contains("сообщен") -> "messages"
            p.contains("chrome") -> "chrome"
            p.contains("firefox") -> "firefox"
            key.contains("browser") || key.contains("safari") || key.contains("браузер") -> "safari"
            p.contains("aperture") || key.contains("camera") || key.contains("камера") -> "camera"
            p.contains("glimpse") || p.contains("photos") || key.contains("gallery") || key.contains("галерея") || key.contains("фото") -> "photos"
            p.contains("settings") || key.contains("настройк") -> "settings"
            p.contains("youtube.music") -> "ytmusic"
            p.contains("youtube") -> "youtube"
            p.contains("googlequicksearchbox") -> "google"
            p.contains("apps.bard") || key.contains("gemini") -> "gemini"
            p.contains("android.gm") || key.contains("mail") || key.contains("почт") -> "mail"
            p.contains("apps.docs") -> "drive"
            p.contains("apps.tachyon") -> "meet"
            p.contains("android.videos") -> "tv"
            p.contains("musically") || key.contains("tiktok") -> "tiktok"
            p.contains("sberbank") || key.contains("сбер") -> "sberbank"
            p.contains("gosuslugi.school") -> "school"
            p.contains("rostel") || key.contains("госуслуг") -> "gosuslugi"
            p.contains("ozon") -> "ozon"
            p.contains("vk.store") || key.contains("rustore") -> "rustore"
            p.contains("interhive.sota") -> "sota"
            p.contains("brawlstars") || p.contains("bsd.suitcase") -> "brawlstars"
            p.contains("block.juggle") -> "blockblast"
            p.contains("subwaysurf") -> "subwaysurf"
            p == "com.chess" -> "chess"
            p.contains("suno") -> "suno"
            p.contains("pinterest") -> "pinterest"
            p.contains("bin.mt.plus") -> "mtmanager"
            p.contains("revanced") -> "revanced"
            p.contains("hidemyapplist") -> "hidemyapplist"
            p.contains("gamespace") -> "gamespace"
            p.contains("dolby") || p.contains("dtsaudio") -> "audio"
            p.contains("ledlamppro") -> "lamp"
            p.contains("blescanner") -> "ble"
            p.contains("axion.sandbox") -> "sandbox"
            key.contains("music") || key.contains("spotify") || key.contains("музык") -> "music"
            key.contains("notes") || key.contains("keep") || key.contains("заметк") -> "notes"
            p.contains("deskclock") || key.contains("clock") || key.contains("часы") -> "clock"
            key.contains("calendar") || key.contains("календар") -> "calendar"
            key.contains("calculator") || key.contains("калькулятор") -> "calc"
            p.contains("documentsui") || key.contains("files") || key.contains("файл") -> "files"
            p.contains("omnijaws") || key.contains("weather") || key.contains("погод") -> "weather"
            p.contains("vending") || key.contains("play store") || key.contains("маркет") -> "appstore"
            key.contains("maps") || key.contains("карт") || key.contains("yandexmaps") || key.contains("2gis") -> "maps"
            p.contains("magisk") || key.contains("kernelsu") || key.contains("apatch") -> "root"
            key.contains("github") -> "github"
            p.contains("recorder") || key.contains("диктофон") -> "recorder"
            key.contains("translate") || key.contains("перевод") -> "translate"
            p.contains("discord") -> "discord"
            key.contains("vkontakte") || key.contains("vk.") -> "vk"
            else -> null
        }
    }

    fun isClockIcon(pkg: String, label: String): Boolean = resolveType(pkg, label) == "clock"

    fun renderLiveClock(sizePx: Int, iconPack: String = "ios15", accentHex: String = "#0A84FF"): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = sizePx.toFloat()
        val rect = RectF(0f, 0f, s, s)
        val r = s * 0.225f
        when (iconPack) {
            "ios26" -> drawIos26ClockIcon(c, rect, r, s)
            "nothing" -> drawNothingClockIcon(c, s)
            "pixel" -> drawPixelClockIcon(c, s, accentHex)
            else -> drawClockIcon(c, rect, r, s)
        }
        return bmp
    }

    fun drawLiquidGlassSquircle(c: Canvas, rect: RectF, r: Float, s: Float) {
        val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        c.save()
        c.clipPath(clip)

        // Deep smoked iOS 26 Liquid Glass gradient
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, s * 0.85f, s,
                intArrayOf(
                    Color.parseColor("#343740"),
                    Color.parseColor("#1D1F25"),
                    Color.parseColor("#101115")
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(rect, basePaint)

        // Subtle diagonal frosted sheen across upper-left glass
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                s * 0.22f, s * 0.16f, s * 0.78f,
                Color.parseColor("#2AFFFFFF"),
                Color.parseColor("#00FFFFFF"),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(rect, sheenPaint)
        c.restore()
    }

    fun drawLiquidGlassRim(c: Canvas, rect: RectF, r: Float, s: Float) {
        val strokeW = (s * 0.022f).coerceAtLeast(1.5f)
        val inset = strokeW * 0.5f
        val rimRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            shader = LinearGradient(
                0f, 0f, s, s,
                intArrayOf(
                    Color.parseColor("#88FFFFFF"),
                    Color.parseColor("#2EFFFFFF"),
                    Color.parseColor("#4DFFFFFF")
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRoundRect(rimRect, (r - inset).coerceAtLeast(0f), (r - inset).coerceAtLeast(0f), rimPaint)
    }

    private fun glassFillPaint(s: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, s * 0.15f, 0f, s * 0.85f,
            Color.parseColor("#F7F9FC"),
            Color.parseColor("#AEB6C2"),
            Shader.TileMode.CLAMP
        )
        setShadowLayer(s * 0.03f, 0f, s * 0.018f, Color.parseColor("#66000000"))
    }

    private fun glassStrokePaint(s: Float, widthRatio: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = s * widthRatio
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        shader = LinearGradient(
            0f, s * 0.15f, 0f, s * 0.85f,
            Color.parseColor("#F7F9FC"),
            Color.parseColor("#AEB6C2"),
            Shader.TileMode.CLAMP
        )
        setShadowLayer(s * 0.03f, 0f, s * 0.018f, Color.parseColor("#66000000"))
    }

    fun renderIos26IfMatched(pkg: String, label: String, sizePx: Int): Bitmap? {
        val type = resolveType(pkg, label) ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = sizePx.toFloat()
        val rect = RectF(0f, 0f, s, s)
        val r = s * 0.225f

        if (type == "clock") {
            drawIos26ClockIcon(c, rect, r, s)
            return bmp
        }

        drawLiquidGlassSquircle(c, rect, r, s)
        if (!drawGlassGlyphBody(c, type, s)) return null
        drawLiquidGlassRim(c, rect, r, s)
        return bmp
    }

    fun renderNothingIfMatched(pkg: String, label: String, sizePx: Int): Bitmap? {
        val type = resolveType(pkg, label) ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = sizePx.toFloat()
        if (type == "clock") {
            drawNothingClockIcon(c, s)
            return bmp
        }
        drawNothingCircleBg(c, s)
        if (!drawGlassGlyphBody(c, type, s)) return null
        return bmp
    }

    fun renderPixelIfMatched(pkg: String, label: String, sizePx: Int, accentHex: String = "#0A84FF"): Bitmap? {
        val type = resolveType(pkg, label) ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = sizePx.toFloat()
        if (type == "clock") {
            drawPixelClockIcon(c, s, accentHex)
            return bmp
        }
        drawPixelCircleBg(c, s, accentHex)
        if (!drawGlassGlyphBody(c, type, s)) return null
        return bmp
    }

    fun drawNothingCircleBg(c: Canvas, s: Float) {
        val cx = s / 2f
        val cy = s / 2f
        val rad = s * 0.495f
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy * 0.6f, rad * 1.2f,
                intArrayOf(Color.parseColor("#23252C"), Color.parseColor("#111216"), Color.parseColor("#0A0B0E")),
                floatArrayOf(0f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(cx, cy, rad, bg)
        val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#34FFFFFF") }
        val dotRingR = rad * 0.87f
        for (i in 0 until 24) {
            val a = Math.toRadians(i * 15.0)
            c.drawCircle(
                cx + (cos(a) * dotRingR).toFloat(),
                cy + (sin(a) * dotRingR).toFloat(),
                s * 0.011f,
                dotP
            )
        }
        c.drawCircle(cx, cy, rad - s * 0.01f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = s * 0.016f
            color = Color.parseColor("#33FFFFFF")
        })
        // Signature Nothing red dot accent at top-right edge
        c.drawCircle(cx + rad * 0.56f, cy - rad * 0.56f, s * 0.036f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF2A36")
        })
    }

    fun drawPixelCircleBg(c: Canvas, s: Float, accentHex: String) {
        val accent = try { Color.parseColor(accentHex) } catch (_: Exception) { Color.parseColor("#0A84FF") }
        val rComp = (Color.red(accent) * 0.34f + 22f).toInt().coerceIn(18, 120)
        val gComp = (Color.green(accent) * 0.34f + 24f).toInt().coerceIn(18, 120)
        val bComp = (Color.blue(accent) * 0.34f + 30f).toInt().coerceIn(22, 130)
        val tintDark = Color.rgb(rComp, gComp, bComp)
        val tintTop = Color.rgb((rComp + 26).coerceAtMost(160), (gComp + 28).coerceAtMost(160), (bComp + 32).coerceAtMost(170))
        val cx = s / 2f
        val cy = s / 2f
        val rad = s * 0.495f
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, s, s, tintTop, tintDark, Shader.TileMode.CLAMP)
        }
        c.drawCircle(cx, cy, rad, bg)
        c.drawCircle(cx, cy, rad - s * 0.012f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = s * 0.024f
            color = Color.argb(95, Color.red(accent), Color.green(accent), Color.blue(accent))
        })
    }

    private fun drawGlassGlyphBody(c: Canvas, type: String, s: Float): Boolean {
        val fill = glassFillPaint(s)
        val cx = s / 2f
        val cy = s / 2f

        when (type) {
            "phone" -> drawPhoneGlyph(c, s, Color.parseColor("#EEF2F8"))
            "whatsapp" -> {
                val bubble = glassStrokePaint(s, 0.066f)
                c.drawCircle(cx, s * 0.49f, s * 0.26f, bubble)
                val tail = Path().apply {
                    moveTo(s * 0.30f, s * 0.67f)
                    lineTo(s * 0.23f, s * 0.78f)
                    lineTo(s * 0.38f, s * 0.72f)
                    close()
                }
                c.drawPath(tail, fill)
                drawSmallPhoneGlyph(c, s)
            }
            "messages" -> {
                c.drawOval(RectF(s * 0.19f, s * 0.23f, s * 0.81f, s * 0.70f), fill)
                val tail = Path().apply {
                    moveTo(s * 0.35f, s * 0.65f)
                    quadTo(s * 0.29f, s * 0.77f, s * 0.21f, s * 0.80f)
                    quadTo(s * 0.36f, s * 0.77f, s * 0.46f, s * 0.69f)
                    close()
                }
                c.drawPath(tail, fill)
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#22242A")
                    strokeWidth = s * 0.036f
                    strokeCap = Paint.Cap.ROUND
                }
                c.drawLine(s * 0.33f, s * 0.41f, s * 0.67f, s * 0.41f, line)
                c.drawLine(s * 0.33f, s * 0.52f, s * 0.56f, s * 0.52f, line)
            }
            "contacts" -> {
                c.drawCircle(s * 0.46f, s * 0.37f, s * 0.125f, fill)
                c.drawArc(RectF(s * 0.24f, s * 0.53f, s * 0.68f, s * 0.88f), 180f, 180f, true, fill)
                val tab = glassFillPaint(s)
                c.drawRoundRect(RectF(s * 0.74f, s * 0.25f, s * 0.82f, s * 0.37f), s * 0.02f, s * 0.02f, tab)
                c.drawRoundRect(RectF(s * 0.74f, s * 0.42f, s * 0.82f, s * 0.54f), s * 0.02f, s * 0.02f, tab)
                c.drawRoundRect(RectF(s * 0.74f, s * 0.59f, s * 0.82f, s * 0.71f), s * 0.02f, s * 0.02f, tab)
            }
            "telegram" -> {
                val plane = Path().apply {
                    moveTo(s * 0.78f, s * 0.24f)
                    lineTo(s * 0.19f, s * 0.49f)
                    lineTo(s * 0.41f, s * 0.56f)
                    lineTo(s * 0.69f, s * 0.33f)
                    lineTo(s * 0.47f, s * 0.60f)
                    lineTo(s * 0.65f, s * 0.75f)
                    close()
                }
                c.drawPath(plane, fill)
            }
            "google" -> {
                val arc = glassStrokePaint(s, 0.11f)
                c.drawArc(RectF(s * 0.25f, s * 0.25f, s * 0.75f, s * 0.75f), 25f, 295f, false, arc)
                val bar = glassStrokePaint(s, 0.10f).apply { strokeCap = Paint.Cap.BUTT }
                c.drawLine(s * 0.50f, cy, s * 0.78f, cy, bar)
            }
            "chrome" -> {
                val ring = glassStrokePaint(s, 0.065f)
                c.drawCircle(cx, cy, s * 0.31f, ring)
                c.drawCircle(cx, cy, s * 0.125f, fill)
                val spoke = glassStrokePaint(s, 0.055f)
                c.drawLine(cx, cy - s * 0.125f, s * 0.77f, cy - s * 0.125f, spoke)
                c.drawLine(cx - s * 0.11f, cy + s * 0.06f, s * 0.32f, s * 0.23f, spoke)
                c.drawLine(cx + s * 0.11f, cy + s * 0.06f, s * 0.44f, s * 0.79f, spoke)
            }
            "firefox" -> {
                c.drawCircle(cx, cy, s * 0.28f, glassStrokePaint(s, 0.09f))
                c.drawCircle(cx + s * 0.04f, cy + s * 0.04f, s * 0.13f, fill)
            }
            "safari" -> {
                c.drawCircle(cx, cy, s * 0.33f, glassStrokePaint(s, 0.05f))
                val needle = Path().apply {
                    moveTo(s * 0.68f, s * 0.32f)
                    lineTo(s * 0.55f, s * 0.55f)
                    lineTo(s * 0.32f, s * 0.68f)
                    lineTo(s * 0.45f, s * 0.45f)
                    close()
                }
                c.drawPath(needle, fill)
                c.drawCircle(cx, cy, s * 0.045f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D1F25") })
            }
            "camera" -> {
                val body = glassStrokePaint(s, 0.055f)
                c.drawRoundRect(RectF(s * 0.17f, s * 0.30f, s * 0.83f, s * 0.75f), s * 0.09f, s * 0.09f, body)
                val bump = Path().apply {
                    moveTo(s * 0.34f, s * 0.30f)
                    lineTo(s * 0.40f, s * 0.22f)
                    lineTo(s * 0.60f, s * 0.22f)
                    lineTo(s * 0.66f, s * 0.30f)
                }
                c.drawPath(bump, body)
                c.drawCircle(cx, s * 0.525f, s * 0.145f, glassStrokePaint(s, 0.052f))
                c.drawCircle(cx, s * 0.525f, s * 0.06f, fill)
            }
            "photos" -> {
                val petalW = s * 0.135f
                val petalH = s * 0.23f
                for (i in 0 until 8) {
                    c.save()
                    c.rotate(i * 45f, cx, cy)
                    val p = Paint(fill).apply { alpha = if (i % 2 == 0) 240 else 165 }
                    c.drawRoundRect(RectF(cx - petalW / 2f, cy - s * 0.34f, cx + petalW / 2f, cy - s * 0.34f + petalH), petalW / 2f, petalW / 2f, p)
                    c.restore()
                }
            }
            "settings" -> {
                c.drawCircle(cx, cy, s * 0.26f, glassStrokePaint(s, 0.085f))
                val tooth = glassStrokePaint(s, 0.062f)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    c.drawLine(
                        cx + (cos(a) * s * 0.26f).toFloat(),
                        cy + (sin(a) * s * 0.26f).toFloat(),
                        cx + (cos(a) * s * 0.37f).toFloat(),
                        cy + (sin(a) * s * 0.37f).toFloat(),
                        tooth
                    )
                }
                c.drawCircle(cx, cy, s * 0.10f, fill)
            }
            "music" -> {
                c.drawOval(RectF(s * 0.25f, s * 0.59f, s * 0.43f, s * 0.74f), fill)
                c.drawOval(RectF(s * 0.53f, s * 0.54f, s * 0.71f, s * 0.69f), fill)
                val stem = glassStrokePaint(s, 0.058f)
                c.drawLine(s * 0.40f, s * 0.65f, s * 0.40f, s * 0.30f, stem)
                c.drawLine(s * 0.68f, s * 0.60f, s * 0.68f, s * 0.25f, stem)
                val beam = Path().apply {
                    moveTo(s * 0.375f, s * 0.27f)
                    lineTo(s * 0.705f, s * 0.21f)
                    lineTo(s * 0.705f, s * 0.31f)
                    lineTo(s * 0.375f, s * 0.37f)
                    close()
                }
                c.drawPath(beam, fill)
            }
            "ytmusic" -> {
                c.drawCircle(cx, cy, s * 0.31f, glassStrokePaint(s, 0.06f))
                c.drawCircle(cx, cy, s * 0.20f, glassStrokePaint(s, 0.03f))
                val play = Path().apply {
                    moveTo(s * 0.43f, s * 0.38f)
                    lineTo(s * 0.63f, cy)
                    lineTo(s * 0.43f, s * 0.62f)
                    close()
                }
                c.drawPath(play, fill)
            }
            "youtube" -> {
                c.drawRoundRect(RectF(s * 0.18f, s * 0.29f, s * 0.82f, s * 0.71f), s * 0.13f, s * 0.13f, glassStrokePaint(s, 0.058f))
                val play = Path().apply {
                    moveTo(s * 0.43f, s * 0.39f)
                    lineTo(s * 0.63f, cy)
                    lineTo(s * 0.43f, s * 0.61f)
                    close()
                }
                c.drawPath(play, fill)
            }
            "tiktok" -> {
                val p = glassStrokePaint(s, 0.082f)
                c.drawArc(RectF(s * 0.27f, s * 0.48f, s * 0.56f, s * 0.76f), 0f, 270f, false, p)
                c.drawLine(s * 0.56f, s * 0.62f, s * 0.56f, s * 0.23f, p)
                c.drawArc(RectF(s * 0.56f, s * 0.15f, s * 0.78f, s * 0.40f), 90f, 95f, false, p)
            }
            "notes" -> {
                c.drawRoundRect(RectF(s * 0.24f, s * 0.20f, s * 0.76f, s * 0.80f), s * 0.09f, s * 0.09f, glassStrokePaint(s, 0.052f))
                val line = glassStrokePaint(s, 0.042f)
                c.drawLine(s * 0.34f, s * 0.38f, s * 0.66f, s * 0.38f, line)
                c.drawLine(s * 0.34f, s * 0.51f, s * 0.66f, s * 0.51f, line)
                c.drawLine(s * 0.34f, s * 0.64f, s * 0.55f, s * 0.64f, line)
            }
            "calendar" -> {
                val cal = Calendar.getInstance()
                val day = cal.get(Calendar.DAY_OF_MONTH).toString()
                val wd = arrayOf("ВС", "ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ")[cal.get(Calendar.DAY_OF_WEEK) - 1]
                val wdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#B6BECB")
                    textSize = s * 0.175f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                val numPaint = glassFillPaint(s).apply {
                    textSize = s * 0.48f
                    typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                c.drawText(wd, cx, s * 0.31f, wdPaint)
                c.drawText(day, cx, s * 0.79f, numPaint)
            }
            "calc" -> {
                c.drawRoundRect(RectF(s * 0.23f, s * 0.18f, s * 0.77f, s * 0.33f), s * 0.05f, s * 0.05f, glassStrokePaint(s, 0.042f))
                val xs = floatArrayOf(0.30f, 0.50f, 0.70f)
                val ys = floatArrayOf(0.47f, 0.63f, 0.78f)
                for (row in 0 until 3) {
                    for (col in 0 until 3) {
                        val p = Paint(fill).apply { alpha = if (col == 2) 245 else 175 }
                        c.drawCircle(s * xs[col], s * ys[row], s * 0.062f, p)
                    }
                }
            }
            "files" -> {
                val st = glassStrokePaint(s, 0.054f)
                c.drawRoundRect(RectF(s * 0.19f, s * 0.34f, s * 0.81f, s * 0.74f), s * 0.085f, s * 0.085f, st)
                val tab = Path().apply {
                    moveTo(s * 0.20f, s * 0.34f)
                    lineTo(s * 0.24f, s * 0.25f)
                    lineTo(s * 0.46f, s * 0.25f)
                    lineTo(s * 0.51f, s * 0.34f)
                }
                c.drawPath(tab, st)
            }
            "gemini" -> {
                val star = Path().apply {
                    moveTo(cx, s * 0.17f)
                    quadTo(s * 0.54f, s * 0.46f, s * 0.83f, cy)
                    quadTo(s * 0.54f, s * 0.54f, cx, s * 0.83f)
                    quadTo(s * 0.46f, s * 0.54f, s * 0.17f, cy)
                    quadTo(s * 0.46f, s * 0.46f, cx, s * 0.17f)
                    close()
                }
                c.drawPath(star, fill)
            }
            "weather" -> {
                c.drawCircle(s * 0.36f, s * 0.37f, s * 0.13f, glassStrokePaint(s, 0.05f))
                c.drawCircle(s * 0.48f, s * 0.55f, s * 0.145f, fill)
                c.drawCircle(s * 0.64f, s * 0.58f, s * 0.115f, fill)
                c.drawCircle(s * 0.34f, s * 0.60f, s * 0.105f, fill)
                c.drawRoundRect(RectF(s * 0.26f, s * 0.54f, s * 0.75f, s * 0.71f), s * 0.08f, s * 0.08f, fill)
            }
            "appstore" -> {
                val p = glassStrokePaint(s, 0.072f)
                c.drawLine(cx, s * 0.24f, s * 0.28f, s * 0.72f, p)
                c.drawLine(cx, s * 0.24f, s * 0.72f, s * 0.72f, p)
                c.drawLine(s * 0.22f, s * 0.58f, s * 0.78f, s * 0.58f, p)
            }
            "mail" -> {
                val st = glassStrokePaint(s, 0.055f)
                c.drawRoundRect(RectF(s * 0.19f, s * 0.29f, s * 0.81f, s * 0.71f), s * 0.07f, s * 0.07f, st)
                val p = Path().apply {
                    moveTo(s * 0.21f, s * 0.33f)
                    lineTo(cx, s * 0.55f)
                    lineTo(s * 0.79f, s * 0.33f)
                }
                c.drawPath(p, st)
            }
            "drive" -> {
                val st = glassStrokePaint(s, 0.062f)
                val p = Path().apply {
                    moveTo(cx, s * 0.24f)
                    lineTo(s * 0.78f, s * 0.72f)
                    lineTo(s * 0.22f, s * 0.72f)
                    close()
                }
                c.drawPath(p, st)
            }
            "meet" -> {
                val st = glassStrokePaint(s, 0.058f)
                c.drawRoundRect(RectF(s * 0.18f, s * 0.32f, s * 0.64f, s * 0.68f), s * 0.08f, s * 0.08f, st)
                val tri = Path().apply {
                    moveTo(s * 0.66f, s * 0.43f)
                    lineTo(s * 0.83f, s * 0.33f)
                    lineTo(s * 0.83f, s * 0.67f)
                    lineTo(s * 0.66f, s * 0.57f)
                    close()
                }
                c.drawPath(tri, fill)
            }
            "tv" -> {
                val st = glassStrokePaint(s, 0.055f)
                c.drawRoundRect(RectF(s * 0.19f, s * 0.27f, s * 0.81f, s * 0.69f), s * 0.08f, s * 0.08f, st)
                c.drawLine(s * 0.35f, s * 0.77f, s * 0.65f, s * 0.77f, st)
                val play = Path().apply {
                    moveTo(s * 0.44f, s * 0.39f)
                    lineTo(s * 0.61f, s * 0.48f)
                    lineTo(s * 0.44f, s * 0.57f)
                    close()
                }
                c.drawPath(play, fill)
            }
            "maps" -> {
                c.drawCircle(cx, s * 0.40f, s * 0.16f, glassStrokePaint(s, 0.065f))
                val pin = Path().apply {
                    moveTo(s * 0.34f, s * 0.44f)
                    lineTo(cx, s * 0.79f)
                    lineTo(s * 0.66f, s * 0.44f)
                }
                c.drawPath(pin, glassStrokePaint(s, 0.065f))
                c.drawCircle(cx, s * 0.40f, s * 0.06f, fill)
            }
            "root" -> {
                val p = glassFillPaint(s).apply {
                    textSize = s * 0.46f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("#", cx, s * 0.66f, p)
            }
            "mtmanager" -> {
                val p = glassFillPaint(s).apply {
                    textSize = s * 0.36f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("MT", cx, s * 0.62f, p)
            }
            "revanced" -> {
                val st = glassStrokePaint(s, 0.075f)
                val v = Path().apply {
                    moveTo(s * 0.26f, s * 0.28f)
                    lineTo(cx, s * 0.74f)
                    lineTo(s * 0.74f, s * 0.28f)
                }
                c.drawPath(v, st)
            }
            "hidemyapplist" -> {
                val st = glassStrokePaint(s, 0.058f)
                c.drawOval(RectF(s * 0.20f, s * 0.34f, s * 0.80f, s * 0.66f), st)
                c.drawCircle(cx, cy, s * 0.08f, fill)
                c.drawLine(s * 0.24f, s * 0.74f, s * 0.76f, s * 0.26f, st)
            }
            "sberbank" -> {
                val st = glassStrokePaint(s, 0.078f)
                c.drawArc(RectF(s * 0.22f, s * 0.22f, s * 0.78f, s * 0.78f), 25f, 305f, false, st)
                val chk = Path().apply {
                    moveTo(s * 0.33f, s * 0.48f)
                    lineTo(s * 0.49f, s * 0.60f)
                    lineTo(s * 0.73f, s * 0.34f)
                }
                c.drawPath(chk, st)
            }
            "gosuslugi" -> {
                val st = glassStrokePaint(s, 0.056f)
                val shield = Path().apply {
                    moveTo(cx, s * 0.20f)
                    lineTo(s * 0.76f, s * 0.30f)
                    lineTo(s * 0.72f, s * 0.60f)
                    quadTo(cx, s * 0.80f, cx, s * 0.80f)
                    quadTo(cx, s * 0.80f, s * 0.28f, s * 0.60f)
                    lineTo(s * 0.24f, s * 0.30f)
                    close()
                }
                c.drawPath(shield, st)
                val tp = glassFillPaint(s).apply {
                    textSize = s * 0.24f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("ГУ", cx, s * 0.58f, tp)
            }
            "school" -> {
                val st = glassStrokePaint(s, 0.055f)
                val cap = Path().apply {
                    moveTo(cx, s * 0.25f)
                    lineTo(s * 0.82f, s * 0.42f)
                    lineTo(cx, s * 0.58f)
                    lineTo(s * 0.18f, s * 0.42f)
                    close()
                }
                c.drawPath(cap, fill)
                c.drawArc(RectF(s * 0.30f, s * 0.46f, s * 0.70f, s * 0.72f), 0f, 180f, false, st)
            }
            "ozon" -> {
                c.drawCircle(cx, cy, s * 0.25f, glassStrokePaint(s, 0.10f))
            }
            "rustore" -> {
                val st = glassStrokePaint(s, 0.056f)
                c.drawRoundRect(RectF(s * 0.24f, s * 0.32f, s * 0.76f, s * 0.78f), s * 0.08f, s * 0.08f, st)
                c.drawArc(RectF(s * 0.36f, s * 0.18f, s * 0.64f, s * 0.44f), 180f, 180f, false, st)
                val tp = glassFillPaint(s).apply {
                    textSize = s * 0.27f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("R", cx, s * 0.65f, tp)
            }
            "sota" -> {
                // Пчела Sota в оттенках iOS 26 Liquid Glass (серебристо-белый металлик + дымчатое стекло)
                val brightWing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        s * 0.22f, s * 0.25f, s * 0.65f, s * 0.52f,
                        Color.parseColor("#FFFFFF"),
                        Color.parseColor("#CFD6E2"),
                        Shader.TileMode.CLAMP
                    )
                    alpha = 232
                    setShadowLayer(s * 0.025f, 0f, s * 0.015f, Color.parseColor("#55000000"))
                }
                val midSegment = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        s * 0.35f, s * 0.42f, s * 0.72f, s * 0.76f,
                        Color.parseColor("#DCE2EC"),
                        Color.parseColor("#8D96A6"),
                        Shader.TileMode.CLAMP
                    )
                    setShadowLayer(s * 0.028f, 0f, s * 0.016f, Color.parseColor("#66000000"))
                }

                // Большое левое крыло (капля влево-вверх)
                val leftWing = Path().apply {
                    moveTo(s * 0.49f, s * 0.46f)
                    cubicTo(s * 0.39f, s * 0.30f, s * 0.23f, s * 0.24f, s * 0.20f, s * 0.35f)
                    cubicTo(s * 0.17f, s * 0.45f, s * 0.32f, s * 0.50f, s * 0.49f, s * 0.46f)
                    close()
                }
                c.drawPath(leftWing, brightWing)

                // Малое правое крыло (капля вверх)
                val rightWing = Path().apply {
                    moveTo(s * 0.51f, s * 0.44f)
                    cubicTo(s * 0.49f, s * 0.32f, s * 0.55f, s * 0.23f, s * 0.62f, s * 0.26f)
                    cubicTo(s * 0.69f, s * 0.30f, s * 0.64f, s * 0.41f, s * 0.51f, s * 0.44f)
                    close()
                }
                c.drawPath(rightWing, brightWing)

                // Хвостик (жало слева-снизу)
                val tail = Path().apply {
                    moveTo(s * 0.31f, s * 0.69f)
                    quadTo(s * 0.36f, s * 0.59f, s * 0.44f, s * 0.58f)
                    quadTo(s * 0.44f, s * 0.65f, s * 0.47f, s * 0.72f)
                    close()
                }
                c.drawPath(tail, midSegment)

                // Средний полосатый сегмент (полумесяц)
                val body = Path().apply {
                    moveTo(s * 0.55f, s * 0.44f)
                    cubicTo(s * 0.45f, s * 0.50f, s * 0.45f, s * 0.67f, s * 0.56f, s * 0.75f)
                    cubicTo(s * 0.62f, s * 0.78f, s * 0.69f, s * 0.75f, s * 0.69f, s * 0.71f)
                    cubicTo(s * 0.57f, s * 0.65f, s * 0.54f, s * 0.53f, s * 0.58f, s * 0.44f)
                    close()
                }
                c.drawPath(body, midSegment)

                // Голова (наклонённый овал справа)
                c.save()
                c.rotate(-22f, s * 0.70f, s * 0.56f)
                c.drawOval(RectF(s * 0.61f, s * 0.44f, s * 0.79f, s * 0.68f), fill)
                c.restore()
            }
            "brawlstars" -> {
                c.drawCircle(cx, s * 0.46f, s * 0.24f, fill)
                c.drawRoundRect(RectF(s * 0.36f, s * 0.62f, s * 0.64f, s * 0.76f), s * 0.05f, s * 0.05f, fill)
                val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#181A20") }
                c.drawCircle(s * 0.41f, s * 0.46f, s * 0.055f, dark)
                c.drawCircle(s * 0.59f, s * 0.46f, s * 0.055f, dark)
                c.drawCircle(cx, s * 0.56f, s * 0.025f, dark)
            }
            "blockblast" -> {
                val u = s * 0.16f
                val gap = s * 0.03f
                val rSq = s * 0.04f
                c.drawRoundRect(RectF(cx - u - gap, cy - u - gap, cx - gap, cy - gap), rSq, rSq, fill)
                c.drawRoundRect(RectF(cx + gap, cy - u - gap, cx + u + gap, cy - gap), rSq, rSq, fill)
                c.drawRoundRect(RectF(cx - u - gap, cy + gap, cx - gap, cy + u + gap), rSq, rSq, fill)
                val dim = Paint(fill).apply { alpha = 185 }
                c.drawRoundRect(RectF(cx + gap, cy + gap, cx + u + gap, cy + u + gap), rSq, rSq, dim)
            }
            "subwaysurf" -> {
                val bolt = Path().apply {
                    moveTo(s * 0.57f, s * 0.20f)
                    lineTo(s * 0.30f, s * 0.54f)
                    lineTo(s * 0.48f, s * 0.54f)
                    lineTo(s * 0.42f, s * 0.80f)
                    lineTo(s * 0.70f, s * 0.46f)
                    lineTo(s * 0.52f, s * 0.46f)
                    close()
                }
                c.drawPath(bolt, fill)
            }
            "chess" -> {
                c.drawCircle(cx, s * 0.31f, s * 0.095f, fill)
                val body = Path().apply {
                    moveTo(cx, s * 0.38f)
                    lineTo(s * 0.63f, s * 0.68f)
                    lineTo(s * 0.37f, s * 0.68f)
                    close()
                }
                c.drawPath(body, fill)
                c.drawRoundRect(RectF(s * 0.30f, s * 0.70f, s * 0.70f, s * 0.78f), s * 0.04f, s * 0.04f, fill)
            }
            "suno" -> {
                c.drawCircle(cx, cy, s * 0.24f, glassStrokePaint(s, 0.075f))
                c.drawCircle(cx, cy, s * 0.10f, fill)
            }
            "pinterest" -> {
                c.drawCircle(cx, cy, s * 0.30f, glassStrokePaint(s, 0.055f))
                val tp = glassFillPaint(s).apply {
                    textSize = s * 0.40f
                    typeface = Typeface.create("serif", Typeface.BOLD_ITALIC)
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("P", cx, s * 0.65f, tp)
            }
            "gamespace" -> {
                val st = glassStrokePaint(s, 0.058f)
                c.drawRoundRect(RectF(s * 0.20f, s * 0.34f, s * 0.80f, s * 0.66f), s * 0.16f, s * 0.16f, st)
                c.drawLine(s * 0.31f, cy, s * 0.43f, cy, st)
                c.drawLine(s * 0.37f, s * 0.44f, s * 0.37f, s * 0.56f, st)
                c.drawCircle(s * 0.64f, s * 0.46f, s * 0.035f, fill)
                c.drawCircle(s * 0.58f, s * 0.54f, s * 0.035f, fill)
            }
            "audio" -> {
                val st = glassStrokePaint(s, 0.058f)
                c.drawCircle(cx, cy, s * 0.28f, st)
                c.drawCircle(cx, cy, s * 0.14f, fill)
            }
            "lamp" -> {
                val st = glassStrokePaint(s, 0.056f)
                c.drawCircle(cx, s * 0.42f, s * 0.18f, st)
                c.drawLine(s * 0.42f, s * 0.66f, s * 0.58f, s * 0.66f, st)
                c.drawLine(s * 0.44f, s * 0.74f, s * 0.56f, s * 0.74f, st)
            }
            "ble" -> {
                val st = glassStrokePaint(s, 0.055f)
                val p = Path().apply {
                    moveTo(s * 0.36f, s * 0.36f)
                    lineTo(s * 0.64f, s * 0.62f)
                    lineTo(cx, s * 0.78f)
                    lineTo(cx, s * 0.22f)
                    lineTo(s * 0.64f, s * 0.38f)
                    lineTo(s * 0.36f, s * 0.64f)
                }
                c.drawPath(p, st)
            }
            "sandbox", "auraos" -> {
                val st = glassStrokePaint(s, 0.058f)
                val hex = Path().apply {
                    moveTo(cx, s * 0.22f)
                    lineTo(s * 0.74f, s * 0.36f)
                    lineTo(s * 0.74f, s * 0.64f)
                    lineTo(cx, s * 0.78f)
                    lineTo(s * 0.26f, s * 0.64f)
                    lineTo(s * 0.26f, s * 0.36f)
                    close()
                }
                c.drawPath(hex, st)
                c.drawLine(cx, cy, cx, s * 0.78f, st)
                c.drawLine(cx, cy, s * 0.74f, s * 0.36f, st)
                c.drawLine(cx, cy, s * 0.26f, s * 0.36f, st)
            }
            "rustrush" -> {
                c.drawCircle(cx, cy, s * 0.27f, glassStrokePaint(s, 0.08f))
                val tp = glassFillPaint(s).apply {
                    textSize = s * 0.34f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("R", cx, cy + s * 0.12f, tp)
            }
            "github" -> {
                c.drawOval(RectF(s * 0.25f, s * 0.30f, s * 0.75f, s * 0.69f), fill)
                c.drawRoundRect(RectF(s * 0.37f, s * 0.63f, s * 0.63f, s * 0.84f), s * 0.08f, s * 0.08f, fill)
            }
            "recorder" -> {
                val wave = glassStrokePaint(s, 0.056f)
                val heights = floatArrayOf(0.10f, 0.22f, 0.34f, 0.18f, 0.28f, 0.12f)
                heights.forEachIndexed { idx, h ->
                    val x = s * (0.24f + idx * 0.104f)
                    c.drawLine(x, s * (0.5f - h), x, s * (0.5f + h), wave)
                }
            }
            "translate" -> {
                val tp = glassFillPaint(s).apply {
                    textSize = s * 0.36f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("Aあ", cx, s * 0.62f, tp)
            }
            "discord" -> {
                c.drawRoundRect(RectF(s * 0.22f, s * 0.30f, s * 0.78f, s * 0.70f), s * 0.18f, s * 0.18f, fill)
                val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D1F25") }
                c.drawCircle(s * 0.40f, cy, s * 0.065f, eye)
                c.drawCircle(s * 0.60f, cy, s * 0.065f, eye)
            }
            "vk" -> {
                val tp = glassFillPaint(s).apply {
                    textSize = s * 0.40f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("VK", cx, s * 0.64f, tp)
            }
            else -> return false
        }
        return true
    }

    private fun drawNothingClockIcon(c: Canvas, s: Float) {
        drawNothingCircleBg(c, s)
        val cx = s / 2f
        val cy = s / 2f
        val dialR = s * 0.36f
        val cal = Calendar.getInstance()
        val sec = cal.get(Calendar.SECOND)
        val min = cal.get(Calendar.MINUTE) + sec / 60.0
        val hr = (cal.get(Calendar.HOUR) % 12) + min / 60.0

        val hrAngle = Math.toRadians(hr * 30.0 - 90.0)
        val minAngle = Math.toRadians(min * 6.0 - 90.0)
        val secAngle = Math.toRadians(sec * 6.0 - 90.0)

        c.drawLine(cx, cy, cx + (cos(hrAngle) * dialR * 0.52f).toFloat(), cy + (sin(hrAngle) * dialR * 0.52f).toFloat(), glassStrokePaint(s, 0.052f))
        c.drawLine(cx, cy, cx + (cos(minAngle) * dialR * 0.78f).toFloat(), cy + (sin(minAngle) * dialR * 0.78f).toFloat(), glassStrokePaint(s, 0.036f))
        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF2A36")
            strokeWidth = s * 0.022f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(cx - (cos(secAngle) * dialR * 0.16f).toFloat(), cy - (sin(secAngle) * dialR * 0.16f).toFloat(), cx + (cos(secAngle) * dialR * 0.86f).toFloat(), cy + (sin(secAngle) * dialR * 0.86f).toFloat(), secPaint)
        c.drawCircle(cx, cy, s * 0.038f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF2A36") })
    }

    private fun drawPixelClockIcon(c: Canvas, s: Float, accentHex: String) {
        drawPixelCircleBg(c, s, accentHex)
        val cx = s / 2f
        val cy = s / 2f
        val dialR = s * 0.36f
        val cal = Calendar.getInstance()
        val sec = cal.get(Calendar.SECOND)
        val min = cal.get(Calendar.MINUTE) + sec / 60.0
        val hr = (cal.get(Calendar.HOUR) % 12) + min / 60.0

        val hrAngle = Math.toRadians(hr * 30.0 - 90.0)
        val minAngle = Math.toRadians(min * 6.0 - 90.0)
        val secAngle = Math.toRadians(sec * 6.0 - 90.0)

        val accent = try { Color.parseColor(accentHex) } catch (_: Exception) { Color.parseColor("#0A84FF") }
        c.drawLine(cx, cy, cx + (cos(hrAngle) * dialR * 0.50f).toFloat(), cy + (sin(hrAngle) * dialR * 0.50f).toFloat(), glassStrokePaint(s, 0.060f))
        c.drawLine(cx, cy, cx + (cos(minAngle) * dialR * 0.76f).toFloat(), cy + (sin(minAngle) * dialR * 0.76f).toFloat(), glassStrokePaint(s, 0.040f))
        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            strokeWidth = s * 0.020f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(cx, cy, cx + (cos(secAngle) * dialR * 0.82f).toFloat(), cy + (sin(secAngle) * dialR * 0.82f).toFloat(), secPaint)
        c.drawCircle(cx, cy, s * 0.040f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    }

    private fun drawIos26ClockIcon(c: Canvas, rect: RectF, r: Float, s: Float) {
        drawLiquidGlassSquircle(c, rect, r, s)
        val cx = s / 2f
        val cy = s / 2f
        val dialR = s * 0.38f

        c.drawCircle(cx, cy, dialR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#24FFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = s * 0.02f
        })

        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#88FFFFFF")
            strokeWidth = s * 0.015f
            strokeCap = Paint.Cap.ROUND
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EAEFF7")
            textSize = s * 0.12f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        for (h in 1..12) {
            val angle = Math.toRadians((h * 30 - 90).toDouble())
            if (h == 12 || h == 3 || h == 6 || h == 9) {
                val tx = cx + (cos(angle) * dialR * 0.72f).toFloat()
                val ty = cy + (sin(angle) * dialR * 0.72f).toFloat() + numPaint.textSize * 0.35f
                c.drawText(h.toString(), tx, ty, numPaint)
            } else {
                c.drawLine(
                    cx + (cos(angle) * dialR * 0.75f).toFloat(),
                    cy + (sin(angle) * dialR * 0.75f).toFloat(),
                    cx + (cos(angle) * dialR * 0.87f).toFloat(),
                    cy + (sin(angle) * dialR * 0.87f).toFloat(),
                    tickPaint
                )
            }
        }

        val cal = Calendar.getInstance()
        val sec = cal.get(Calendar.SECOND)
        val min = cal.get(Calendar.MINUTE) + sec / 60.0
        val hr = (cal.get(Calendar.HOUR) % 12) + min / 60.0

        val hrAngle = Math.toRadians(hr * 30.0 - 90.0)
        val minAngle = Math.toRadians(min * 6.0 - 90.0)
        val secAngle = Math.toRadians(sec * 6.0 - 90.0)

        c.drawLine(
            cx, cy,
            cx + (cos(hrAngle) * dialR * 0.50f).toFloat(),
            cy + (sin(hrAngle) * dialR * 0.50f).toFloat(),
            glassStrokePaint(s, 0.044f)
        )
        c.drawLine(
            cx, cy,
            cx + (cos(minAngle) * dialR * 0.76f).toFloat(),
            cy + (sin(minAngle) * dialR * 0.76f).toFloat(),
            glassStrokePaint(s, 0.032f)
        )
        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B8C4D4")
            strokeWidth = s * 0.017f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(
            cx - (cos(secAngle) * dialR * 0.16f).toFloat(),
            cy - (sin(secAngle) * dialR * 0.16f).toFloat(),
            cx + (cos(secAngle) * dialR * 0.84f).toFloat(),
            cy + (sin(secAngle) * dialR * 0.84f).toFloat(),
            secPaint
        )
        c.drawCircle(cx, cy, s * 0.034f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EAEFF7") })
        drawLiquidGlassRim(c, rect, r, s)
    }

    fun renderIfMatched(pkg: String, label: String, sizePx: Int): Bitmap? {
        val type = resolveType(pkg, label) ?: return null

        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = sizePx.toFloat()
        val rect = RectF(0f, 0f, s, s)
        val r = s * 0.225f

        when (type) {
            "phone" -> {
                drawGradBg(c, rect, r, "#6DF17E", "#20C038")
                drawPhoneGlyph(c, s, Color.WHITE)
            }
            "whatsapp" -> {
                drawGradBg(c, rect, r, "#66EB7A", "#1FB93A")
                val bubble = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.068f
                }
                c.drawCircle(s * 0.50f, s * 0.49f, s * 0.26f, bubble)
                val tail = Path().apply {
                    moveTo(s * 0.30f, s * 0.67f)
                    lineTo(s * 0.23f, s * 0.78f)
                    lineTo(s * 0.38f, s * 0.72f)
                    close()
                }
                c.drawPath(tail, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                drawSmallPhoneGlyph(c, s)
            }
            "messages" -> {
                drawGradBg(c, rect, r, "#72F585", "#22C53B")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                c.drawOval(RectF(s * 0.19f, s * 0.23f, s * 0.81f, s * 0.71f), p)
                val tail = Path().apply {
                    moveTo(s * 0.35f, s * 0.65f)
                    quadTo(s * 0.29f, s * 0.77f, s * 0.21f, s * 0.80f)
                    quadTo(s * 0.36f, s * 0.77f, s * 0.46f, s * 0.69f)
                    close()
                }
                c.drawPath(tail, p)
            }
            "telegram" -> {
                drawGradBg(c, rect, r, "#3DBAF7", "#1B8FC7")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                val plane = Path().apply {
                    moveTo(s * 0.78f, s * 0.24f)
                    lineTo(s * 0.19f, s * 0.49f)
                    lineTo(s * 0.41f, s * 0.56f)
                    lineTo(s * 0.69f, s * 0.33f)
                    lineTo(s * 0.47f, s * 0.60f)
                    lineTo(s * 0.65f, s * 0.75f)
                    close()
                }
                c.drawPath(plane, p)
            }
            "safari", "chrome", "firefox" -> {
                drawSolidBg(c, rect, r, "#FBFBFD")
                val cx = s / 2f
                val cy = s / 2f
                val dialR = s * 0.39f
                val dial = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, cy - dialR, 0f, cy + dialR, Color.parseColor("#47C2FF"), Color.parseColor("#0B5FE0"), Shader.TileMode.CLAMP)
                }
                c.drawCircle(cx, cy, dialR, dial)

                val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#BFFFFFFF")
                    strokeCap = Paint.Cap.ROUND
                }
                for (i in 0 until 24) {
                    val a = Math.toRadians(i * 15.0)
                    val major = i % 6 == 0
                    val inner = if (major) dialR * 0.74f else dialR * 0.83f
                    tickPaint.strokeWidth = if (major) s * 0.020f else s * 0.012f
                    c.drawLine(
                        cx + (cos(a) * inner).toFloat(),
                        cy + (sin(a) * inner).toFloat(),
                        cx + (cos(a) * (dialR * 0.93f)).toFloat(),
                        cy + (sin(a) * (dialR * 0.93f)).toFloat(),
                        tickPaint
                    )
                }

                val redNeedle = Path().apply {
                    moveTo(s * 0.70f, s * 0.30f)
                    lineTo(s * 0.55f, s * 0.55f)
                    lineTo(s * 0.45f, s * 0.45f)
                    close()
                }
                val whiteNeedle = Path().apply {
                    moveTo(s * 0.30f, s * 0.70f)
                    lineTo(s * 0.55f, s * 0.55f)
                    lineTo(s * 0.45f, s * 0.45f)
                    close()
                }
                c.drawPath(redNeedle, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF453A") })
                c.drawPath(whiteNeedle, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5F5F7") })
                c.drawCircle(cx, cy, s * 0.032f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#D1D1D6") })
            }
            "camera" -> {
                drawGradBg(c, rect, r, "#ECEEF2", "#A9ACB6")
                val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, s * 0.24f, 0f, s * 0.78f, Color.parseColor("#343438"), Color.parseColor("#18181B"), Shader.TileMode.CLAMP)
                }
                c.drawRoundRect(RectF(s * 0.15f, s * 0.30f, s * 0.85f, s * 0.77f), s * 0.09f, s * 0.09f, body)
                val bump = Path().apply {
                    moveTo(s * 0.33f, s * 0.30f)
                    lineTo(s * 0.39f, s * 0.22f)
                    lineTo(s * 0.61f, s * 0.22f)
                    lineTo(s * 0.67f, s * 0.30f)
                    close()
                }
                c.drawPath(bump, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2B2B30") })

                val cx = s * 0.50f
                val cy = s * 0.535f
                c.drawCircle(cx, cy, s * 0.185f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(cx - s * 0.18f, cy - s * 0.18f, cx + s * 0.18f, cy + s * 0.18f, Color.parseColor("#7D7E87"), Color.parseColor("#2A2A2F"), Shader.TileMode.CLAMP)
                })
                c.drawCircle(cx, cy, s * 0.145f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0D0D10") })
                c.drawCircle(cx, cy, s * 0.112f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(cx - s * 0.03f, cy - s * 0.03f, s * 0.13f, Color.parseColor("#2C95FF"), Color.parseColor("#0A1D42"), Shader.TileMode.CLAMP)
                })
                c.drawCircle(cx, cy, s * 0.048f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#050914") })
                c.drawCircle(cx - s * 0.046f, cy - s * 0.046f, s * 0.028f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CCF2F8FF") })
                c.drawCircle(cx + s * 0.036f, cy + s * 0.036f, s * 0.015f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#775EE6FF") })
                c.drawCircle(s * 0.74f, s * 0.38f, s * 0.028f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFD166") })
                c.drawCircle(s * 0.25f, s * 0.38f, s * 0.018f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF453A") })
            }
            "photos" -> {
                drawSolidBg(c, rect, r, "#FFFFFF")
                val colors = arrayOf("#FF3B30", "#FF9500", "#FFCC00", "#34C759", "#32ADE6", "#007AFF", "#5856D6", "#AF52DE")
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                val cx = s / 2f
                val cy = s / 2f
                val petalW = s * 0.145f
                val petalH = s * 0.25f
                for (i in 0 until 8) {
                    c.save()
                    c.rotate(i * 45f, cx, cy)
                    p.color = Color.parseColor(colors[i])
                    p.alpha = 205
                    val petalRect = RectF(cx - petalW / 2f, cy - s * 0.35f, cx + petalW / 2f, cy - s * 0.35f + petalH)
                    c.drawRoundRect(petalRect, petalW / 2f, petalW / 2f, p)
                    c.restore()
                }
            }
            "settings" -> {
                drawGradBg(c, rect, r, "#D9DBE2", "#7C7F88")
                val cx = s / 2f
                val cy = s / 2f
                c.drawCircle(cx, cy, s * 0.39f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, s * 0.1f, 0f, s * 0.9f, Color.parseColor("#2A2A2E"), Color.parseColor("#4E4E55"), Shader.TileMode.CLAMP)
                })
                val toothPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#E5E5EA")
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.042f
                    strokeCap = Paint.Cap.ROUND
                }
                for (i in 0 until 16) {
                    val a = Math.toRadians(i * 22.5)
                    c.drawLine(
                        cx + (cos(a) * s * 0.28f).toFloat(),
                        cy + (sin(a) * s * 0.28f).toFloat(),
                        cx + (cos(a) * s * 0.37f).toFloat(),
                        cy + (sin(a) * s * 0.37f).toFloat(),
                        toothPaint
                    )
                }
                c.drawCircle(cx, cy, s * 0.27f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, cy - s * 0.27f, 0f, cy + s * 0.27f, Color.parseColor("#F2F2F7"), Color.parseColor("#9A9CA6"), Shader.TileMode.CLAMP)
                })
                c.drawCircle(cx, cy, s * 0.19f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#242428") })
                val spokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#B6B8C2")
                    strokeWidth = s * 0.048f
                    strokeCap = Paint.Cap.ROUND
                }
                for (i in 0 until 3) {
                    val a = Math.toRadians(-90.0 + i * 120.0)
                    c.drawLine(cx, cy, cx + (cos(a) * s * 0.19f).toFloat(), cy + (sin(a) * s * 0.19f).toFloat(), spokePaint)
                }
                c.drawCircle(cx, cy, s * 0.085f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, cy - s * 0.08f, 0f, cy + s * 0.08f, Color.parseColor("#E5E5EA"), Color.parseColor("#7D7F88"), Shader.TileMode.CLAMP)
                })
                c.drawCircle(cx, cy, s * 0.042f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2A2A2E") })
            }
            "music", "ytmusic" -> {
                drawGradBg(c, rect, r, "#FF5E7E", "#FA233B")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                c.drawOval(RectF(s * 0.26f, s * 0.59f, s * 0.44f, s * 0.74f), p)
                c.drawOval(RectF(s * 0.54f, s * 0.54f, s * 0.72f, s * 0.69f), p)
                val stem = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = s * 0.058f
                    strokeCap = Paint.Cap.ROUND
                }
                c.drawLine(s * 0.41f, s * 0.65f, s * 0.41f, s * 0.30f, stem)
                c.drawLine(s * 0.69f, s * 0.60f, s * 0.69f, s * 0.25f, stem)
                val beam = Path().apply {
                    moveTo(s * 0.385f, s * 0.27f)
                    lineTo(s * 0.715f, s * 0.21f)
                    lineTo(s * 0.715f, s * 0.31f)
                    lineTo(s * 0.385f, s * 0.37f)
                    close()
                }
                c.drawPath(beam, p)
            }
            "notes" -> {
                drawSolidBg(c, rect, r, "#FCFBF8")
                val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
                c.save()
                c.clipPath(clip)
                val topGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, 0f, 0f, s * 0.29f, Color.parseColor("#FFE042"), Color.parseColor("#F5B800"), Shader.TileMode.CLAMP)
                }
                c.drawRect(0f, 0f, s, s * 0.28f, topGrad)
                val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#C7C7CC"); strokeWidth = s * 0.015f }
                var x = s * 0.08f
                while (x < s * 0.92f) {
                    c.drawLine(x, s * 0.33f, x + s * 0.03f, s * 0.33f, dash)
                    x += s * 0.06f
                }
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DCDCE0"); strokeWidth = s * 0.018f }
                c.drawLine(s * 0.12f, s * 0.49f, s * 0.88f, s * 0.49f, line)
                c.drawLine(s * 0.12f, s * 0.65f, s * 0.88f, s * 0.65f, line)
                c.drawLine(s * 0.12f, s * 0.81f, s * 0.88f, s * 0.81f, line)
                c.restore()
            }
            "clock" -> drawClockIcon(c, rect, r, s)
            "calendar" -> {
                drawSolidBg(c, rect, r, "#FFFFFF")
                val cal = Calendar.getInstance()
                val day = cal.get(Calendar.DAY_OF_MONTH).toString()
                val wd = arrayOf("ВС", "ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ")[cal.get(Calendar.DAY_OF_WEEK) - 1]
                val wdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FF3B30")
                    textSize = s * 0.185f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#111113")
                    textSize = s * 0.49f
                    typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                c.drawText(wd, s / 2f, s * 0.30f, wdPaint)
                c.drawText(day, s / 2f, s * 0.79f, numPaint)
            }
            "calc" -> {
                drawGradBg(c, rect, r, "#222226", "#121214")
                val disp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2F2F34") }
                c.drawRoundRect(RectF(s * 0.17f, s * 0.16f, s * 0.83f, s * 0.32f), s * 0.04f, s * 0.04f, disp)
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                val xs = floatArrayOf(0.27f, 0.50f, 0.73f)
                val ys = floatArrayOf(0.45f, 0.62f, 0.79f)
                for (row in 0 until 3) {
                    for (colIdx in 0 until 3) {
                        p.color = when {
                            colIdx == 2 -> Color.parseColor("#FF9F0A")
                            row == 0 -> Color.parseColor("#9A9AA0")
                            else -> Color.parseColor("#3E3E44")
                        }
                        c.drawCircle(s * xs[colIdx], s * ys[row], s * 0.072f, p)
                    }
                }
            }
            "files" -> {
                drawSolidBg(c, rect, r, "#FBFBFD")
                val tabPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#47AEFA") }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, s * 0.34f, 0f, s * 0.76f, Color.parseColor("#5CC2FF"), Color.parseColor("#1278F2"), Shader.TileMode.CLAMP)
                }
                c.drawRoundRect(RectF(s * 0.17f, s * 0.28f, s * 0.49f, s * 0.45f), s * 0.06f, s * 0.06f, tabPaint)
                c.drawRoundRect(RectF(s * 0.17f, s * 0.35f, s * 0.83f, s * 0.75f), s * 0.085f, s * 0.085f, bodyPaint)
                c.drawLine(s * 0.21f, s * 0.41f, s * 0.79f, s * 0.41f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#55FFFFFF")
                    strokeWidth = s * 0.018f
                    strokeCap = Paint.Cap.ROUND
                })
            }
            "youtube" -> {
                drawGradBg(c, rect, r, "#FF3B30", "#D70015")
                val play = Path().apply {
                    moveTo(s * 0.39f, s * 0.32f)
                    lineTo(s * 0.71f, s * 0.50f)
                    lineTo(s * 0.39f, s * 0.68f)
                    close()
                }
                c.drawPath(play, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            }
            "gemini" -> {
                drawGradBg(c, rect, r, "#2C1D64", "#0E152E")
                val star = Path().apply {
                    moveTo(s * 0.5f, s * 0.17f)
                    quadTo(s * 0.54f, s * 0.46f, s * 0.83f, s * 0.5f)
                    quadTo(s * 0.54f, s * 0.54f, s * 0.5f, s * 0.83f)
                    quadTo(s * 0.46f, s * 0.54f, s * 0.17f, s * 0.5f)
                    quadTo(s * 0.46f, s * 0.46f, s * 0.5f, s * 0.17f)
                    close()
                }
                val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(s * 0.2f, s * 0.2f, s * 0.8f, s * 0.8f, Color.parseColor("#8AB4F8"), Color.parseColor("#F28B82"), Shader.TileMode.CLAMP)
                }
                c.drawPath(star, sp)
            }
            "rustrush" -> {
                drawGradBg(c, rect, r, "#2E1910", "#110B09")
                val cx = s / 2f
                val cy = s / 2f
                val gearStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, s * 0.2f, 0f, s * 0.8f, Color.parseColor("#FF8C3B"), Color.parseColor("#F74C00"), Shader.TileMode.CLAMP)
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.085f
                }
                c.drawCircle(cx, cy, s * 0.27f, gearStroke)
                val tooth = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FF7724")
                    strokeWidth = s * 0.06f
                    strokeCap = Paint.Cap.ROUND
                }
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    c.drawLine(
                        cx + (cos(a) * s * 0.28f).toFloat(),
                        cy + (sin(a) * s * 0.28f).toFloat(),
                        cx + (cos(a) * s * 0.38f).toFloat(),
                        cy + (sin(a) * s * 0.38f).toFloat(),
                        tooth
                    )
                }
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = s * 0.34f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("R", cx, cy + s * 0.12f, tp)
            }
            "weather" -> {
                drawGradBg(c, rect, r, "#4CA8FF", "#1A5ED4")
                c.drawCircle(s * 0.36f, s * 0.37f, s * 0.155f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(s * 0.34f, s * 0.35f, s * 0.18f, Color.parseColor("#FFF078"), Color.parseColor("#FFAE00"), Shader.TileMode.CLAMP)
                })
                val cloud = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, s * 0.40f, 0f, s * 0.74f, Color.WHITE, Color.parseColor("#DCEBFF"), Shader.TileMode.CLAMP)
                }
                c.drawCircle(s * 0.48f, s * 0.55f, s * 0.16f, cloud)
                c.drawCircle(s * 0.64f, s * 0.58f, s * 0.13f, cloud)
                c.drawCircle(s * 0.34f, s * 0.61f, s * 0.11f, cloud)
                c.drawRoundRect(RectF(s * 0.26f, s * 0.54f, s * 0.76f, s * 0.72f), s * 0.09f, s * 0.09f, cloud)
            }
            "appstore" -> {
                drawGradBg(c, rect, r, "#26AEFF", "#0066F5")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.068f
                    strokeCap = Paint.Cap.ROUND
                }
                c.drawLine(s * 0.50f, s * 0.25f, s * 0.29f, s * 0.72f, p)
                c.drawLine(s * 0.50f, s * 0.25f, s * 0.71f, s * 0.72f, p)
                c.drawLine(s * 0.23f, s * 0.58f, s * 0.77f, s * 0.58f, p)
            }
            "mail" -> {
                drawGradBg(c, rect, r, "#23A2FF", "#125BE0")
                val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                c.drawRoundRect(RectF(s * 0.18f, s * 0.30f, s * 0.82f, s * 0.70f), s * 0.065f, s * 0.065f, box)
                val flap = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1D79F2")
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.042f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val p = Path().apply {
                    moveTo(s * 0.20f, s * 0.33f)
                    lineTo(s * 0.50f, s * 0.54f)
                    lineTo(s * 0.80f, s * 0.33f)
                }
                c.drawPath(p, flap)
            }
            "maps" -> {
                drawGradBg(c, rect, r, "#5CE075", "#29B456")
                val road = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#0A84FF")
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.12f
                    strokeCap = Paint.Cap.ROUND
                }
                c.drawLine(s * 0.25f, s * 0.78f, s * 0.65f, s * 0.25f, road)
                c.drawCircle(s * 0.65f, s * 0.30f, s * 0.11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                c.drawCircle(s * 0.65f, s * 0.30f, s * 0.06f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF3B30") })
            }
            "root" -> {
                drawGradBg(c, rect, r, "#1F3B34", "#0C1816")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#30D158")
                    textSize = s * 0.44f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("#", s * 0.5f, s * 0.66f, p)
            }
            "github" -> {
                drawGradBg(c, rect, r, "#2C2C32", "#111116")
                val wp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                val ears = Path().apply {
                    moveTo(s * 0.29f, s * 0.44f)
                    lineTo(s * 0.27f, s * 0.25f)
                    lineTo(s * 0.42f, s * 0.33f)
                    moveTo(s * 0.71f, s * 0.44f)
                    lineTo(s * 0.73f, s * 0.25f)
                    lineTo(s * 0.58f, s * 0.33f)
                }
                c.drawPath(ears, wp)
                c.drawOval(RectF(s * 0.25f, s * 0.30f, s * 0.75f, s * 0.69f), wp)
                c.drawRoundRect(RectF(s * 0.37f, s * 0.63f, s * 0.63f, s * 0.84f), s * 0.08f, s * 0.08f, wp)
            }
            "recorder" -> {
                drawSolidBg(c, rect, r, "#FFFFFF")
                val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FF3B30")
                    strokeWidth = s * 0.055f
                    strokeCap = Paint.Cap.ROUND
                }
                val heights = floatArrayOf(0.10f, 0.22f, 0.34f, 0.18f, 0.28f, 0.12f)
                heights.forEachIndexed { idx, h ->
                    val x = s * (0.24f + idx * 0.104f)
                    c.drawLine(x, s * (0.5f - h), x, s * (0.5f + h), wave)
                }
            }
            "translate" -> {
                drawGradBg(c, rect, r, "#333338", "#1C1C20")
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = s * 0.36f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("Aあ", s * 0.5f, s * 0.62f, tp)
            }
            "discord" -> {
                drawGradBg(c, rect, r, "#6B78FF", "#4E5AE6")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                c.drawRoundRect(RectF(s * 0.22f, s * 0.30f, s * 0.78f, s * 0.70f), s * 0.18f, s * 0.18f, p)
                val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5865F2") }
                c.drawCircle(s * 0.40f, s * 0.50f, s * 0.065f, eye)
                c.drawCircle(s * 0.60f, s * 0.50f, s * 0.065f, eye)
            }
            "vk" -> {
                drawGradBg(c, rect, r, "#2787F5", "#0066CC")
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = s * 0.42f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("VK", s * 0.5f, s * 0.65f, tp)
            }
            else -> return null
        }
        return bmp
    }

    private fun drawClockIcon(c: Canvas, rect: RectF, r: Float, s: Float) {
        drawGradBg(c, rect, r, "#242428", "#0E0E11")
        val cx = s / 2f
        val cy = s / 2f
        val dialR = s * 0.405f

        c.drawCircle(cx, cy, dialR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FAFAFC") })

        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B0B0B8")
            strokeWidth = s * 0.015f
            strokeCap = Paint.Cap.ROUND
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1C1C1E")
            textSize = s * 0.125f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        for (h in 1..12) {
            val angle = Math.toRadians((h * 30 - 90).toDouble())
            if (h == 12 || h == 3 || h == 6 || h == 9) {
                val tx = cx + (cos(angle) * dialR * 0.72f).toFloat()
                val ty = cy + (sin(angle) * dialR * 0.72f).toFloat() + numPaint.textSize * 0.35f
                c.drawText(h.toString(), tx, ty, numPaint)
            } else {
                c.drawLine(
                    cx + (cos(angle) * dialR * 0.75f).toFloat(),
                    cy + (sin(angle) * dialR * 0.75f).toFloat(),
                    cx + (cos(angle) * dialR * 0.87f).toFloat(),
                    cy + (sin(angle) * dialR * 0.87f).toFloat(),
                    tickPaint
                )
            }
        }

        val cal = Calendar.getInstance()
        val sec = cal.get(Calendar.SECOND)
        val min = cal.get(Calendar.MINUTE) + sec / 60.0
        val hr = (cal.get(Calendar.HOUR) % 12) + min / 60.0

        val hrAngle = Math.toRadians(hr * 30.0 - 90.0)
        val minAngle = Math.toRadians(min * 6.0 - 90.0)
        val secAngle = Math.toRadians(sec * 6.0 - 90.0)

        val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111113")
            strokeWidth = s * 0.044f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(
            cx, cy,
            cx + (cos(hrAngle) * dialR * 0.52f).toFloat(),
            cy + (sin(hrAngle) * dialR * 0.52f).toFloat(),
            hourPaint
        )

        val minPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111113")
            strokeWidth = s * 0.032f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(
            cx, cy,
            cx + (cos(minAngle) * dialR * 0.78f).toFloat(),
            cy + (sin(minAngle) * dialR * 0.78f).toFloat(),
            minPaint
        )

        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF9500")
            strokeWidth = s * 0.017f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(
            cx - (cos(secAngle) * dialR * 0.16f).toFloat(),
            cy - (sin(secAngle) * dialR * 0.16f).toFloat(),
            cx + (cos(secAngle) * dialR * 0.85f).toFloat(),
            cy + (sin(secAngle) * dialR * 0.85f).toFloat(),
            secPaint
        )

        c.drawCircle(cx, cy, s * 0.036f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF9500") })
        c.drawCircle(cx, cy, s * 0.016f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#111113") })
    }

    private fun drawGradBg(c: Canvas, rect: RectF, r: Float, topHex: String, botHex: String) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, rect.bottom, Color.parseColor(topHex), Color.parseColor(botHex), Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(rect, r, r, p)
    }

    private fun drawSolidBg(c: Canvas, rect: RectF, r: Float, hex: String) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }
        c.drawRoundRect(rect, r, r, p)
    }

    private fun drawPhoneGlyph(c: Canvas, s: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = s * 0.105f
            strokeCap = Paint.Cap.ROUND
        }
        val path = Path().apply {
            moveTo(s * 0.30f, s * 0.27f)
            cubicTo(s * 0.21f, s * 0.45f, s * 0.55f, s * 0.79f, s * 0.73f, s * 0.70f)
        }
        c.drawPath(path, p)
        val cap = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawCircle(s * 0.32f, s * 0.29f, s * 0.068f, cap)
        c.drawCircle(s * 0.71f, s * 0.68f, s * 0.068f, cap)
    }

    private fun drawSmallPhoneGlyph(c: Canvas, s: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = s * 0.062f
            strokeCap = Paint.Cap.ROUND
        }
        val path = Path().apply {
            moveTo(s * 0.40f, s * 0.37f)
            cubicTo(s * 0.35f, s * 0.47f, s * 0.53f, s * 0.65f, s * 0.63f, s * 0.60f)
        }
        c.drawPath(path, p)
    }
}
