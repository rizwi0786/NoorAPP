package app.noor.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint

/**
 * Renders digits in a 5×7 dot-matrix style (in the spirit of Nothing OS widgets) to a small bitmap.
 * Glance widgets cannot use custom fonts, so the numerals are drawn as images.
 */
object DotMatrix {
    private val glyphs: Map<Char, List<String>> = mapOf(
        '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
        '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to listOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
        '3' to listOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
        '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
        '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        ':' to listOf("0", "0", "1", "0", "1", "0", "0"),
        ' ' to listOf("00", "00", "00", "00", "00", "00", "00"),
    )

    /**
     * @param dotPx distance between dot centres in pixels; dots are drawn at ~80% of that.
     * Unsupported characters are skipped.
     */
    fun render(text: String, color: Int, dotPx: Int = 14): Bitmap {
        val cells = text.mapNotNull { glyphs[it] }
        val cols = cells.sumOf { it[0].length } + (cells.size - 1).coerceAtLeast(0)
        val w = (cols * dotPx).coerceAtLeast(1)
        val h = 7 * dotPx
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val r = dotPx * 0.4f
        var x0 = 0
        for (g in cells) {
            for ((row, line) in g.withIndex()) {
                for ((col, bit) in line.withIndex()) {
                    if (bit == '1') c.drawCircle((x0 + col) * dotPx + dotPx / 2f, row * dotPx + dotPx / 2f, r, paint)
                }
            }
            x0 += g[0].length + 1
        }
        return bmp
    }
}
