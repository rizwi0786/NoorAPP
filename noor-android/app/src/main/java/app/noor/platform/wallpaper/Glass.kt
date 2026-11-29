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
        if (glass && background != null && !background.isRecycled) {
            val src = Rect(
                max(0, rect.left.toInt()), max(0, rect.top.toInt()),
                min(background.width, rect.right.toInt()), min(background.height, rect.bottom.toInt()),
            )
            if (src.width() > 4 && src.height() > 4) {
                val region = Bitmap.createBitmap(background, src.left, src.top, src.width(), src.height())
                val small = Bitmap.createScaledBitmap(region, max(1, src.width() / 14), max(1, src.height() / 14), true)
                val mid = Bitmap.createScaledBitmap(small, max(1, src.width() / 5), max(1, src.height() / 5), true)
                val lum = averageLuminance(small)
                c.save()
                c.clipPath(clip)
                c.drawBitmap(mid, null, RectF(src), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                // Adaptive tint: brighter backgrounds get more shade for legible white text.
                val shade = (0x33 + (lum * 0x60)).toInt().coerceIn(0x33, 0x99)
                c.drawRect(rect, Paint().apply { color = Color.argb(shade, 0, 0, 0) })
                c.drawRect(rect, Paint().apply {
                    shader = LinearGradient(0f, rect.top, 0f, rect.bottom, 0x1FFFFFFF, 0x05FFFFFF, Shader.TileMode.CLAMP)
                })
                c.restore()
                region.recycle(); small.recycle(); mid.recycle()
            } else {
                solid(c, rect, radius)
            }
        } else {
            solid(c, rect, radius)
        }
        // Light edge: brighter at the top, fading down (the "glass rim").
        c.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * u
            shader = LinearGradient(0f, rect.top, 0f, rect.bottom, 0x8CFFFFFF.toInt(), 0x1AFFFFFF, Shader.TileMode.CLAMP)
        })
    }

    private fun solid(c: Canvas, rect: RectF, radius: Float) {
        c.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8C000000.toInt() })
    }

    private fun averageLuminance(b: Bitmap): Float {
        var sum = 0.0; var n = 0
        val stepX = max(1, b.width / 8); val stepY = max(1, b.height / 8)
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                val p = b.getPixel(x, y)
                sum += (0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)) / 255.0
                n++; x += stepX
            }
            y += stepY
        }
        return if (n == 0) 0.5f else (sum / n).toFloat()
    }
}
