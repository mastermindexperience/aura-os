package com.auraos.customizer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

object IosIconPack {

    fun renderIfMatched(pkg: String, label: String, sizePx: Int): Bitmap? {
        val key = "$pkg ${label.lowercase()}".lowercase()
        val type = when {
            key.contains("dialer") || key.contains("phone") || key.contains("телефон") -> "phone"
            key.contains("telegram") -> "telegram"
            key.contains("whatsapp") -> "whatsapp"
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
            else -> return null
        }

        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = sizePx.toFloat()
        val rect = RectF(0f, 0f, s, s)
        val r = s * 0.225f

        when (type) {
            "phone", "whatsapp" -> {
                drawGradBg(c, rect, r, "#65E874", "#28CD41")
                drawPhoneGlyph(c, s, Color.WHITE)
            }
            "messages" -> {
                drawGradBg(c, rect, r, "#65E874", "#28CD41")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                c.drawOval(RectF(s * 0.2f, s * 0.24f, s * 0.8f, s * 0.72f), p)
                val tail = Path().apply {
                    moveTo(s * 0.34f, s * 0.68f)
                    lineTo(s * 0.22f, s * 0.80f)
                    lineTo(s * 0.44f, s * 0.71f)
                    close()
                }
                c.drawPath(tail, p)
            }
            "telegram" -> {
                drawGradBg(c, rect, r, "#39B5F5", "#1E96C8")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                val plane = Path().apply {
                    moveTo(s * 0.78f, s * 0.24f)
                    lineTo(s * 0.20f, s * 0.49f)
                    lineTo(s * 0.42f, s * 0.56f)
                    lineTo(s * 0.69f, s * 0.34f)
                    lineTo(s * 0.48f, s * 0.59f)
                    lineTo(s * 0.65f, s * 0.75f)
                    close()
                }
                c.drawPath(plane, p)
            }
            "safari" -> {
                drawSolidBg(c, rect, r, "#F5F5F7")
                val dial = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, s * 0.14f, 0f, s * 0.86f, Color.parseColor("#30A5FF"), Color.parseColor("#1664D8"), Shader.TileMode.CLAMP)
                }
                c.drawCircle(s / 2f, s / 2f, s * 0.37f, dial)
                val redNeedle = Path().apply {
                    moveTo(s * 0.66f, s * 0.34f)
                    lineTo(s * 0.55f, s * 0.55f)
                    lineTo(s * 0.45f, s * 0.45f)
                    close()
                }
                val whiteNeedle = Path().apply {
                    moveTo(s * 0.34f, s * 0.66f)
                    lineTo(s * 0.55f, s * 0.55f)
                    lineTo(s * 0.45f, s * 0.45f)
                    close()
                }
                c.drawPath(redNeedle, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF3B30") })
                c.drawPath(whiteNeedle, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            }
            "camera" -> {
                drawGradBg(c, rect, r, "#E5E5EA", "#AEB0B8")
                val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1C1C1E") }
                c.drawRoundRect(RectF(s * 0.18f, s * 0.30f, s * 0.82f, s * 0.74f), s * 0.08f, s * 0.08f, body)
                c.drawRoundRect(RectF(s * 0.37f, s * 0.23f, s * 0.63f, s * 0.34f), s * 0.04f, s * 0.04f, body)
                c.drawCircle(s * 0.5f, s * 0.52f, s * 0.14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3A3A3C") })
                c.drawCircle(s * 0.5f, s * 0.52f, s * 0.08f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0A84FF") })
            }
            "photos" -> {
                drawSolidBg(c, rect, r, "#FFFFFF")
                val colors = arrayOf("#FF3B30", "#FF9500", "#FFCC00", "#34C759", "#30B0C7", "#007AFF", "#5856D6", "#AF52DE")
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 8) {
                    val angle = Math.toRadians(i * 45.0)
                    val cx = s / 2f + (cos(angle) * s * 0.18f).toFloat()
                    val cy = s / 2f + (sin(angle) * s * 0.18f).toFloat()
                    p.color = Color.parseColor(colors[i])
                    p.alpha = 215
                    c.drawCircle(cx, cy, s * 0.125f, p)
                }
            }
            "settings" -> {
                drawGradBg(c, rect, r, "#A8A8B2", "#636368")
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#2C2C2E")
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.11f
                }
                c.drawCircle(s / 2f, s / 2f, s * 0.25f, ring)
                val tooth = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#E5E5EA")
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.08f
                    strokeCap = Paint.Cap.ROUND
                }
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    c.drawLine(
                        s / 2f + (cos(a) * s * 0.22f).toFloat(),
                        s / 2f + (sin(a) * s * 0.22f).toFloat(),
                        s / 2f + (cos(a) * s * 0.36f).toFloat(),
                        s / 2f + (sin(a) * s * 0.36f).toFloat(),
                        tooth
                    )
                }
            }
            "music" -> {
                drawGradBg(c, rect, r, "#FA586A", "#FA233B")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                c.drawCircle(s * 0.37f, s * 0.66f, s * 0.085f, p)
                c.drawCircle(s * 0.63f, s * 0.61f, s * 0.085f, p)
                val stem = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = s * 0.06f
                }
                c.drawLine(s * 0.43f, s * 0.66f, s * 0.43f, s * 0.32f, stem)
                c.drawLine(s * 0.69f, s * 0.61f, s * 0.69f, s * 0.27f, stem)
                c.drawLine(s * 0.41f, s * 0.32f, s * 0.71f, s * 0.27f, stem)
            }
            "notes" -> {
                drawSolidBg(c, rect, r, "#FFFFFF")
                val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
                c.save()
                c.clipPath(clip)
                c.drawRect(0f, 0f, s, s * 0.30f, Paint().apply { color = Color.parseColor("#FFD60A") })
                val line = Paint().apply { color = Color.parseColor("#D1D1D6"); strokeWidth = s * 0.02f }
                c.drawLine(s * 0.14f, s * 0.48f, s * 0.86f, s * 0.48f, line)
                c.drawLine(s * 0.14f, s * 0.64f, s * 0.86f, s * 0.64f, line)
                c.drawLine(s * 0.14f, s * 0.80f, s * 0.86f, s * 0.80f, line)
                c.restore()
            }
            "clock" -> {
                drawSolidBg(c, rect, r, "#1C1C1E")
                c.drawCircle(s / 2f, s / 2f, s * 0.38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                val hand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#111113")
                    strokeWidth = s * 0.045f
                    strokeCap = Paint.Cap.ROUND
                }
                c.drawLine(s / 2f, s / 2f, s * 0.5f, s * 0.27f, hand)
                c.drawLine(s / 2f, s / 2f, s * 0.68f, s * 0.54f, hand)
                c.drawCircle(s / 2f, s / 2f, s * 0.035f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF9500") })
            }
            "calendar" -> {
                drawSolidBg(c, rect, r, "#FFFFFF")
                val cal = Calendar.getInstance()
                val day = cal.get(Calendar.DAY_OF_MONTH).toString()
                val wd = arrayOf("ВС", "ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ")[cal.get(Calendar.DAY_OF_WEEK) - 1]
                val wdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FF3B30")
                    textSize = s * 0.19f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#111113")
                    textSize = s * 0.48f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText(wd, s / 2f, s * 0.30f, wdPaint)
                c.drawText(day, s / 2f, s * 0.78f, numPaint)
            }
            "calc" -> {
                drawSolidBg(c, rect, r, "#1C1C1E")
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.color = Color.parseColor("#505050")
                c.drawCircle(s * 0.33f, s * 0.35f, s * 0.12f, p)
                c.drawCircle(s * 0.67f, s * 0.35f, s * 0.12f, p)
                c.drawCircle(s * 0.33f, s * 0.67f, s * 0.12f, p)
                p.color = Color.parseColor("#FF9F0A")
                c.drawCircle(s * 0.67f, s * 0.67f, s * 0.12f, p)
            }
            "files" -> {
                drawSolidBg(c, rect, r, "#FFFFFF")
                val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#38A4F8") }
                c.drawRoundRect(RectF(s * 0.18f, s * 0.30f, s * 0.48f, s * 0.45f), s * 0.05f, s * 0.05f, fp)
                c.drawRoundRect(RectF(s * 0.18f, s * 0.36f, s * 0.82f, s * 0.74f), s * 0.08f, s * 0.08f, fp)
            }
            "youtube" -> {
                drawGradBg(c, rect, r, "#FF3B30", "#D70015")
                val play = Path().apply {
                    moveTo(s * 0.39f, s * 0.32f)
                    lineTo(s * 0.70f, s * 0.50f)
                    lineTo(s * 0.39f, s * 0.68f)
                    close()
                }
                c.drawPath(play, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            }
            "gemini" -> {
                drawGradBg(c, rect, r, "#2C1D64", "#0E152E")
                val star = Path().apply {
                    moveTo(s * 0.5f, s * 0.18f)
                    quadTo(s * 0.54f, s * 0.46f, s * 0.82f, s * 0.5f)
                    quadTo(s * 0.54f, s * 0.54f, s * 0.5f, s * 0.82f)
                    quadTo(s * 0.46f, s * 0.54f, s * 0.18f, s * 0.5f)
                    quadTo(s * 0.46f, s * 0.46f, s * 0.5f, s * 0.18f)
                    close()
                }
                val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(s * 0.2f, s * 0.2f, s * 0.8f, s * 0.8f, Color.parseColor("#8AB4F8"), Color.parseColor("#F28B82"), Shader.TileMode.CLAMP)
                }
                c.drawPath(star, sp)
            }
            "weather" -> {
                drawGradBg(c, rect, r, "#4CA1F7", "#1C5DB6")
                c.drawCircle(s * 0.38f, s * 0.38f, s * 0.15f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFD60A") })
                val cloud = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                c.drawCircle(s * 0.48f, s * 0.56f, s * 0.16f, cloud)
                c.drawCircle(s * 0.63f, s * 0.58f, s * 0.13f, cloud)
                c.drawRoundRect(RectF(s * 0.32f, s * 0.55f, s * 0.74f, s * 0.72f), s * 0.09f, s * 0.09f, cloud)
            }
            "appstore" -> {
                drawGradBg(c, rect, r, "#22A7FF", "#0066F5")
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.07f
                    strokeCap = Paint.Cap.ROUND
                }
                c.drawLine(s * 0.50f, s * 0.26f, s * 0.30f, s * 0.72f, p)
                c.drawLine(s * 0.50f, s * 0.26f, s * 0.70f, s * 0.72f, p)
                c.drawLine(s * 0.24f, s * 0.58f, s * 0.76f, s * 0.58f, p)
            }
            "mail" -> {
                drawGradBg(c, rect, r, "#2799FF", "#1662E6")
                val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                c.drawRoundRect(RectF(s * 0.18f, s * 0.30f, s * 0.82f, s * 0.70f), s * 0.06f, s * 0.06f, box)
                val flap = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1D79F2")
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.045f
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
                    textSize = s * 0.42f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("#", s * 0.5f, s * 0.65f, p)
            }
            "github" -> {
                drawGradBg(c, rect, r, "#2C2C32", "#141418")
                c.drawCircle(s * 0.5f, s * 0.54f, s * 0.28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                c.drawCircle(s * 0.42f, s * 0.52f, s * 0.04f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#141418") })
                c.drawCircle(s * 0.58f, s * 0.52f, s * 0.04f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#141418") })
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
            strokeWidth = s * 0.11f
            strokeCap = Paint.Cap.ROUND
        }
        val path = Path().apply {
            moveTo(s * 0.30f, s * 0.28f)
            quadTo(s * 0.24f, s * 0.56f, s * 0.72f, s * 0.70f)
        }
        c.drawPath(path, p)
    }
}
