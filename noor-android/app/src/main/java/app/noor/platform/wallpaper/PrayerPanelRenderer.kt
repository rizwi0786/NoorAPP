package app.noor.platform.wallpaper

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class SkyIcon { DAWN, SUNRISE, SUN, AFTERNOON, SUNSET, MOON }

/**
 * Lock-screen prayer panel: the ONGOING prayer (e.g. between Dhuhr and Asr → Dhuhr) with its
 * time window, a live countdown to its end and a progress bar, then a sunrise/sunset strip.
 *
 *   [☀]  NOW                         2h 15m
 *        Dhuhr                          left
 *        12:30 PM – 3:45 PM
 *   ━━━━━━━━━━━━━━━━━━━━━━━━━━░░░░░░░░░░░░░░
 *   ─────────────────────────────────────────
 *   ↑ Sunrise 6:10 AM        ↓ Sunset 5:40 PM
 */
data class PrayerPanel(
    val label: String,
    val name: String,
    val icon: SkyIcon,
    /** "start – end" of the ongoing period. */
    val range: String,
    /** 0..1 elapsed fraction; null in static mode (it would go stale). */
    val progress: Float?,
    /** e.g. "2h 15m" — live mode only. */
    val countdown: String?,
    /** e.g. "left". */
    val countdownCaption: String?,
    val sunrise: String?,
    val sunset: String?,
    val rtl: Boolean,
)

object PrayerPanelRenderer {
    private const val GOLD = 0xFFE3C27A.toInt()
    private const val WHITE = 0xFFF5F5F5.toInt()
    private const val GREY = 0xB3FFFFFF.toInt()

    private const val BODY = 140f

    fun height(p: PrayerPanel, u: Float): Float {
        var h = 26 * u + BODY * u
        if (p.progress != null) h += 30 * u
        if (p.sunrise != null || p.sunset != null) h += 18 * u + 1 * u + 16 * u + 34 * u
        return h + 24 * u
    }

    fun draw(c: Canvas, left: Float, top: Float, width: Float, u: Float, p: PrayerPanel, face: Typeface?, background: android.graphics.Bitmap? = null, glass: Boolean = true) {
        val h = height(p, u)
        val right = left + width
        val rect = RectF(left, top, right, top + h)
        Glass.card(c, background, rect, 36 * u, u, glass)

        val pad = 30 * u
        val y0 = top + 26 * u
        val iconR = 34 * u
        // Start edge follows the reading direction.
        val iconCx = if (p.rtl) right - pad - iconR else left + pad + iconR
        val iconCy = y0 + 62 * u
        c.drawCircle(iconCx, iconCy, iconR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EE3C27A })
        c.drawCircle(iconCx, iconCy, iconR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66E3C27A; style = Paint.Style.STROKE; strokeWidth = 1.5f * u })
        drawIcon(c, p.icon, iconCx, iconCy, 40 * u)

        val textX = if (p.rtl) iconCx - iconR - 22 * u else iconCx + iconR + 22 * u
        val startAlign = if (p.rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        val endAlign = if (p.rtl) Paint.Align.LEFT else Paint.Align.RIGHT
        val labelText = if (p.rtl) p.label else p.label.uppercase()
        text(c, labelText, textX, y0 + 22 * u, 21 * u, GOLD, face, bold = true, spacing = if (p.rtl) 0f else 0.1f, align = startAlign)
        text(c, p.name, textX, y0 + 76 * u, 46 * u, WHITE, face, bold = true, align = startAlign)
        text(c, p.range, textX, y0 + 114 * u, 26 * u, GREY, face, align = startAlign)

        if (p.countdown != null) {
            val endX = if (p.rtl) left + pad else right - pad
            text(c, p.countdown, endX, y0 + 72 * u, 42 * u, GOLD, face, bold = true, align = endAlign)
            p.countdownCaption?.let { text(c, it, endX, y0 + 108 * u, 22 * u, GREY, face, align = endAlign) }
        }

        var y = y0 + BODY * u
        if (p.progress != null) {
            val track = RectF(left + pad, y + 8 * u, right - pad, y + 16 * u)
            c.drawRoundRect(track, 4 * u, 4 * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF })
            val fw = track.width() * p.progress.coerceIn(0.02f, 1f)
            val fill = if (p.rtl) RectF(track.right - fw, track.top, track.right, track.bottom) else RectF(track.left, track.top, track.left + fw, track.bottom)
            c.drawRoundRect(fill, 4 * u, 4 * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD })
            y += 30 * u
        }

        if (p.sunrise != null || p.sunset != null) {
            val sy = y + 18 * u
            c.drawLine(left + pad, sy, right - pad, sy, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF; strokeWidth = 1f * u })
            val rowY = sy + 16 * u + 17 * u
            val half = (width - pad * 2) / 2
            val items = listOfNotNull(p.sunrise?.let { SkyIcon.SUNRISE to it }, p.sunset?.let { SkyIcon.SUNSET to it })
            items.forEachIndexed { i, (icon, label) ->
                if (p.rtl) {
                    val x = right - pad - i * half
                    drawIcon(c, icon, x - 15 * u, rowY, 30 * u)
                    text(c, label, x - 38 * u, rowY + 9 * u, 25 * u, GREY, face, align = Paint.Align.RIGHT)
                } else {
                    val x = left + pad + i * half
                    drawIcon(c, icon, x + 15 * u, rowY, 30 * u)
                    text(c, label, x + 38 * u, rowY + 9 * u, 25 * u, GREY, face)
                }
            }
        }
    }

    private fun text(c: Canvas, s: String, x: Float, baseline: Float, size: Float, color: Int, face: Typeface?, bold: Boolean = false, spacing: Float = 0f, align: Paint.Align = Paint.Align.LEFT) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size; letterSpacing = spacing; textAlign = align
            typeface = if (bold && face != null) Typeface.create(face, Typeface.BOLD) else face
            setShadowLayer(size * 0.18f, 0f, size * 0.05f, 0xB3000000.toInt())
        }
        c.drawText(s, x, baseline, paint)
    }

    /** Small line icons drawn in gold: dawn, sunrise, sun, afternoon sun, sunset, crescent. */
    fun drawIcon(c: Canvas, icon: SkyIcon, cx: Float, cy: Float, s: Float) {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD; style = Paint.Style.STROKE; strokeWidth = s * 0.07f; strokeCap = Paint.Cap.ROUND }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD; style = Paint.Style.FILL }
        fun rays(r0: Float, r1: Float, ox: Float, oy: Float, from: Double, to: Double, n: Int) {
            for (i in 0 until n) {
                val a = from + (to - from) * i / (n - 1).coerceAtLeast(1)
                c.drawLine(ox + (r0 * cos(a)).toFloat(), oy + (r0 * sin(a)).toFloat(), ox + (r1 * cos(a)).toFloat(), oy + (r1 * sin(a)).toFloat(), stroke)
            }
        }
        when (icon) {
            SkyIcon.SUN -> {
                c.drawCircle(cx, cy, s * 0.2f, fill)
                rays(s * 0.3f, s * 0.44f, cx, cy, 0.0, 2 * PI * 7 / 8, 8)
            }
            SkyIcon.AFTERNOON -> {
                val hy = cy + s * 0.32f
                c.drawLine(cx - s * 0.45f, hy, cx + s * 0.45f, hy, stroke)
                c.drawCircle(cx + s * 0.08f, cy - s * 0.04f, s * 0.17f, fill)
                rays(s * 0.25f, s * 0.36f, cx + s * 0.08f, cy - s * 0.04f, -PI, 0.0, 5)
            }
            SkyIcon.SUNRISE, SkyIcon.SUNSET, SkyIcon.DAWN -> {
                val hy = cy + s * 0.18f
                c.drawLine(cx - s * 0.46f, hy, cx + s * 0.46f, hy, stroke)
                val arc = RectF(cx - s * 0.22f, hy - s * 0.22f, cx + s * 0.22f, hy + s * 0.22f)
                if (icon == SkyIcon.DAWN) c.drawArc(arc, 180f, 180f, false, stroke) else c.drawArc(arc, 180f, 180f, true, fill)
                rays(s * 0.3f, s * 0.42f, cx, hy, -PI * 0.85, -PI * 0.15, 3)
                if (icon != SkyIcon.DAWN) {
                    val ay = cy - s * 0.42f
                    val up = icon == SkyIcon.SUNRISE
                    val tip = if (up) ay - s * 0.06f else ay + s * 0.06f
                    val back = if (up) ay + s * 0.06f else ay - s * 0.06f
                    val arrow = Path().apply { moveTo(cx - s * 0.08f, back); lineTo(cx, tip); lineTo(cx + s * 0.08f, back) }
                    c.drawPath(arrow, stroke)
                }
            }
            SkyIcon.MOON -> {
                val outer = Path().apply { addCircle(cx, cy, s * 0.3f, Path.Direction.CW) }
                val inner = Path().apply { addCircle(cx + s * 0.14f, cy - s * 0.08f, s * 0.26f, Path.Direction.CW) }
                outer.op(inner, Path.Op.DIFFERENCE)
                c.drawPath(outer, fill)
                c.drawCircle(cx + s * 0.3f, cy - s * 0.26f, s * 0.04f, fill)
            }
        }
    }
}
