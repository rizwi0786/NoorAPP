package app.noor.platform.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min

/**
 * Frosted-glass card (iOS-style): blurs the wallpaper behind the card, adds an adaptive tint so
 * white text stays readable on bright photos, and a light top-edge highlight.
 *
 * The blur is a fast down/up-scale (no RenderScript / RenderEffect needed, works on API 26+ and
 * on any Canvas, including the live wallpaper surface).
 */
object Glass {

    fun card(c: Canvas, background: Bitmap?, rect: RectF, radius: Float, u: Float, glass: Boolean) {
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val src = background?.takeIf { !it.isRecycled }?.let {
            Rect(max(0, rect.left.toInt()), max(0, rect.top.toInt()), min(it.width, rect.right.toInt()), min(it.height, rect.bottom.toInt()))
        }?.takeIf { it.width() > 4 && it.height() > 4 }
        if (background == null || src == null) {
            solid(c, rect, radius, SOLID_SHADE)
        } else {
            val region = Bitmap.createBitmap(background, src.left, src.top, src.width(), src.height())
            // Readability is set by the brightest parts behind the text, not the average: a white
            // star on a dark ground averages "medium" but still washes white letters out.
            val probe = Bitmap.createScaledBitmap(region, max(1, src.width() / 6), max(1, src.height() / 6), true)
            val bright = brightLuminance(probe)
            probe.recycle()
            if (glass) {
                // Heavy blur (1/24 scale, smoothly enlarged) so pattern lines never cut through letters.
                val small = Bitmap.createScaledBitmap(region, max(1, src.width() / 24), max(1, src.height() / 24), true)
                c.save()
                c.clipPath(clip)
                c.drawBitmap(small, null, RectF(src), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                c.drawRect(rect, Paint().apply { color = Color.argb((shadeFor(bright, blurred = true) * 255).toInt(), 0, 0, 0) })
                c.drawRect(rect, Paint().apply {
                    shader = LinearGradient(0f, rect.top, 0f, rect.bottom, 0x1AFFFFFF, 0x05FFFFFF, Shader.TileMode.CLAMP)
                })
                c.restore()
                small.recycle()
            } else {
                solid(c, rect, radius, max(SOLID_SHADE, shadeFor(bright, blurred = false)))
            }
            region.recycle()
        }
        // Light edge: brighter at the top, fading down (the "glass rim").
        c.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * u
            shader = LinearGradient(0f, rect.top, 0f, rect.bottom, 0x8CFFFFFF.toInt(), 0x1AFFFFFF, Shader.TileMode.CLAMP)
        })
    }

    private const val SOLID_SHADE = 0.55f

    /**
     * Black-tint opacity that keeps white text at WCAG contrast 4.5:1 or better over a background
     * whose bright parts have relative luminance [bright]: (1.05) / (L·(1−a) + 0.05) ≥ 4.5.
     * A sharp (unblurred) background needs a little more, as its edges still compete with the letters.
     */
    internal fun shadeFor(bright: Float, blurred: Boolean): Float {
        val target = if (blurred) 0.18f else 0.13f
        val needed = if (bright <= target) 0f else 1f - target / bright
        return needed.coerceIn(0.28f, 0.86f)
    }

    private fun solid(c: Canvas, rect: RectF, radius: Float, shade: Float) {
        c.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((shade * 255).toInt(), 0, 0, 0) })
    }

    /** 90th-percentile relative luminance (linear sRGB, as WCAG defines it). */
    internal fun brightLuminance(b: Bitmap): Float {
        val values = ArrayList<Float>(b.width * b.height)
        for (y in 0 until b.height) for (x in 0 until b.width) {
            val p = b.getPixel(x, y)
            values += (0.2126f * lin(Color.red(p)) + 0.7152f * lin(Color.green(p)) + 0.0722f * lin(Color.blue(p)))
        }
        if (values.isEmpty()) return 0.5f
        values.sort()
        return values[((values.size - 1) * 0.9f).toInt()]
    }

    private fun lin(v: Int): Float {
        val s = v / 255f
        return if (s <= 0.04045f) s / 12.92f else Math.pow(((s + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    }
}
