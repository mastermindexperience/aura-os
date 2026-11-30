package com.auraos.customizer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

object IosIconPack {

    fun resolveType(pkg: String, label: String): String? {
        val key = "$pkg ${label.lowercase()}".lowercase()
        return when {
            key.contains("rustrush") -> "rustrush"
            key.contains("whatsapp") -> "whatsapp"
            key.contains("dialer") || key.contains("phone") || key.contains("телефон") -> "phone"
            key.contains("telegram") -> "telegram"
            key.contains("messaging") || key.contains("mms") || key.contains("сообщен") -> "messages"
            key.contains("chrome") || key.contains("browser") || key.contains("safari") || key.contains("браузер") -> "safari"
            key.contains("camera") || key.contains("камера") -> "camera"
            key.contains("photos") || key.contains("gallery") || key.contains("галерея") || key.contains("фото") -> "photos"
            key.contains("settings") || key.contains("настройк") -> "settings"
            key.contains("music") || key.contains("spotify") || key.contains("музык") -> "music"
            key.contains("notes") || key.contains("keep") || key.contains("заметк") -> "notes"
            key.contains("deskclock") || key.contains("clock") || key.contains("часы") -> "clock"
            key.contains("calendar") || key.contains("календар") -> "calendar"
            key.contains("calculator") || key.contains("калькулятор") -> "calc"
            key.contains("files") || key.contains("documentsui") || key.contains("файл") -> "files"
            key.contains("youtube") -> "youtube"
            key.contains("bard") || key.contains("gemini") -> "gemini"
            key.contains("weather") || key.contains("погод") -> "weather"
            key.contains("vending") || key.contains("play store") || key.contains("маркет") -> "appstore"
            key.contains("gm") || key.contains("mail") || key.contains("почт") -> "mail"
            key.contains("maps") || key.contains("карт") || key.contains("yandexmaps") || key.contains("2gis") -> "maps"
            key.contains("magisk") || key.contains("kernelsu") || key.contains("apatch") -> "root"
            key.contains("github") -> "github"
            key.contains("recorder") || key.contains("диктофон") -> "recorder"
            key.contains("translate") || key.contains("перевод") -> "translate"
            key.contains("discord") -> "discord"
            key.contains("vkontakte") || key.contains("vk.") -> "vk"
            else -> null
        }
    }

    fun isClockIcon(pkg: String, label: String): Boolean = resolveType(pkg, label) == "clock"

    fun renderLiveClock(sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = sizePx.toFloat()
        val rect = RectF(0f, 0f, s, s)
        val r = s * 0.225f
        drawClockIcon(c, rect, r, s)
        return bmp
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
            "safari" -> {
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
                // Brushed aluminum squircle + dark titanium body + multi-ring sapphire lens
                drawGradBg(c, rect, r, "#ECEEF2", "#A9ACB6")
                val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, s * 0.24f, 0f, s * 0.78f, Color.parseColor("#343438"), Color.parseColor("#18181B"), Shader.TileMode.CLAMP)
                }
                c.drawRoundRect(RectF(s * 0.15f, s * 0.30f, s * 0.85f, s * 0.77f), s * 0.09f, s * 0.09f, body)
                // Viewfinder top bump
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
                // Outer machined bezel
                c.drawCircle(cx, cy, s * 0.185f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(cx - s * 0.18f, cy - s * 0.18f, cx + s * 0.18f, cy + s * 0.18f, Color.parseColor("#7D7E87"), Color.parseColor("#2A2A2F"), Shader.TileMode.CLAMP)
                })
                // Dark lens barrel
                c.drawCircle(cx, cy, s * 0.145f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0D0D10") })
                // Coated sapphire glass radial gradient
                c.drawCircle(cx, cy, s * 0.112f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(cx - s * 0.03f, cy - s * 0.03f, s * 0.13f, Color.parseColor("#2C95FF"), Color.parseColor("#0A1D42"), Shader.TileMode.CLAMP)
                })
                // Inner aperture pupil
                c.drawCircle(cx, cy, s * 0.048f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#050914") })
                // Specular glass reflections
                c.drawCircle(cx - s * 0.046f, cy - s * 0.046f, s * 0.028f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CCF2F8FF") })
                c.drawCircle(cx + s * 0.036f, cy + s * 0.036f, s * 0.015f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#775EE6FF") })
                // Warm amber flash dot + red indicator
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
                // Brushed aluminum iOS Settings gear assembly
                drawGradBg(c, rect, r, "#D9DBE2", "#7C7F88")
                val cx = s / 2f
                val cy = s / 2f
                // Subtle outer housing ring
                c.drawCircle(cx, cy, s * 0.39f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, s * 0.1f, 0f, s * 0.9f, Color.parseColor("#2A2A2E"), Color.parseColor("#4E4E55"), Shader.TileMode.CLAMP)
                })
                // 16 precision gear teeth around dark ring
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
                // Middle machined silver gear ring
                c.drawCircle(cx, cy, s * 0.27f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, cy - s * 0.27f, 0f, cy + s * 0.27f, Color.parseColor("#F2F2F7"), Color.parseColor("#9A9CA6"), Shader.TileMode.CLAMP)
                })
                // Inner dark recessed core
                c.drawCircle(cx, cy, s * 0.19f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#242428") })
                // 3 metallic turbine spokes
                val spokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#B6B8C2")
                    strokeWidth = s * 0.048f
                    strokeCap = Paint.Cap.ROUND
                }
                for (i in 0 until 3) {
                    val a = Math.toRadians(-90.0 + i * 120.0)
                    c.drawLine(cx, cy, cx + (cos(a) * s * 0.19f).toFloat(), cy + (sin(a) * s * 0.19f).toFloat(), spokePaint)
                }
                // Center cap
                c.drawCircle(cx, cy, s * 0.085f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, cy - s * 0.08f, 0f, cy + s * 0.08f, Color.parseColor("#E5E5EA"), Color.parseColor("#7D7F88"), Shader.TileMode.CLAMP)
                })
                c.drawCircle(cx, cy, s * 0.042f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2A2A2E") })
            }
            "music" -> {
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
            "clock" -> {
                drawClockIcon(c, rect, r, s)
            }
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
                // Cat ears
                val ears = Path().apply {
                    moveTo(s * 0.29f, s * 0.44f)
                    lineTo(s * 0.27f, s * 0.25f)
                    lineTo(s * 0.42f, s * 0.33f)
                    moveTo(s * 0.71f, s * 0.44f)
                    lineTo(s * 0.73f, s * 0.25f)
                    lineTo(s * 0.58f, s * 0.33f)
                }
                c.drawPath(ears, wp)
                // Head & shoulders silhouette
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
        }
        return bmp
    }

    private fun drawClockIcon(c: Canvas, rect: RectF, r: Float, s: Float) {
        drawGradBg(c, rect, r, "#242428", "#0E0E11")
        val cx = s / 2f
        val cy = s / 2f
        val dialR = s * 0.405f

        // Crisp off-white iOS Clock dial
        c.drawCircle(cx, cy, dialR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FAFAFC") })

        // Subtle 12 hour markers + clean 12, 3, 6, 9 numerals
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

        // Orange iOS second hand with counter-tail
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
