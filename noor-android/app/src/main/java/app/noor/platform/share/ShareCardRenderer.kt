package app.noor.platform.share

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
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import app.noor.domain.model.Wallpaper
import app.noor.platform.wallpaper.Glass
import app.noor.platform.wallpaper.PatternRenderer
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Looks for a shared verse or hadith image. Stored by name: never rename, only add. */
enum class ShareStyle { EMERALD, MIDNIGHT, PARCHMENT, BLACK, WALLPAPER }

/** Image shapes, at full size (1080 px wide). Stored by name: never rename, only add. */
enum class ShareFormat(val width: Int, val height: Int) { POST(1080, 1350), SQUARE(1080, 1080), STORY(1080, 1920) }

/** Everything drawn on a share image. Arabic and translation are the stored text, verbatim. */
data class ShareCard(
    /** Small spaced heading: "THE NOBLE QUR'AN" / "HADITH". */
    val kicker: String,
    /** Qur'an: the surah's Arabic name. Hadith: null. */
    val heading: String?,
    /** The Basmala, when the source edition prepends it to ayah 1. */
    val basmala: String?,
    val arabic: String?,
    val arabicFace: Typeface?,
    val translation: String?,
    val translationFace: Typeface?,
    val translationRtl: Boolean,
    val translationLineSpacing: Float = 1.25f,
    /** Qur'an: "Al-Baqarah 2:42". Hadith: the narrator line as published. */
    val reference: String,
    /** Hadith: "Grade (as published): Sahih". */
    val grade: String? = null,
    /** Sources of the text, e.g. "Tanzil · Saheeh International". */
    val credit: String,
    val brand: String = "NOOR",
    /** The app is in Arabic or Urdu: labels are not letter-spaced (that would break joined letters). */
    val rtlLabels: Boolean = false,
    val labelFace: Typeface? = null,
    val headingFace: Typeface? = null,
)

/**
 * Draws a share image for a verse or hadith on a plain [Canvas] (works off the main thread).
 *
 * Integrity (07 §2): the text is never cut or shortened. It is set smaller to fit the chosen shape,
 * and when it still does not fit, the image is made taller instead.
 */
object ShareCardRenderer {

    private data class Look(
        val top: Int, val bottom: Int, val glow: Int, val pattern: Int,
        val accent: Int, val ink: Int, val body: Int, val muted: Int, val light: Boolean = false,
    )

    private fun look(style: ShareStyle) = when (style) {
        ShareStyle.EMERALD -> Look(0xFF03201A.toInt(), 0xFF0B4234.toInt(), 0x4040C79A, 0x2ED9B65C, 0xFFE3C27A.toInt(), 0xFFFBF7EC.toInt(), 0xEBF3EEDF.toInt(), 0xB3E3C27A.toInt())
        ShareStyle.MIDNIGHT -> Look(0xFF060A18.toInt(), 0xFF17204A.toInt(), 0x404F6BD8, 0x2EE3C27A, 0xFFE8C77E.toInt(), 0xFFF8F5EC.toInt(), 0xEBEDEAE0.toInt(), 0xB3E8C77E.toInt())
        ShareStyle.PARCHMENT -> Look(0xFFFBF5E8.toInt(), 0xFFEBDCBF.toInt(), 0x33FFFFFF, 0x2E8A6A2E, 0xFF94701F.toInt(), 0xFF14261F.toInt(), 0xFF2B3A33.toInt(), 0xFF7D6A45.toInt(), light = true)
        ShareStyle.BLACK -> Look(0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000, 0x1FC9A24E, 0xFFD8B25E.toInt(), 0xFFF5F2EA.toInt(), 0xE6EDEAE2.toInt(), 0xA6D8B25E.toInt())
        ShareStyle.WALLPAPER -> Look(0xFF0E1B18.toInt(), 0xFF0E1B18.toInt(), 0, 0, 0xFFE3C27A.toInt(), 0xFFFFFFFF.toInt(), 0xF2FFFFFF.toInt(), 0xCCE3C27A.toInt())
    }

    /**
     * @param width output width in px (1080 for the shared file, less for an on-screen preview).
     * @param wallpaper drawn behind the text for [ShareStyle.WALLPAPER].
     */
    fun render(card: ShareCard, style: ShareStyle, format: ShareFormat, width: Int, wallpaper: Wallpaper?): Bitmap {
        val u = width / 1080f
        val l = look(style)
        val onWallpaper = style == ShareStyle.WALLPAPER && wallpaper != null
        val baseHeight = format.height * u

        // Text column. On a wallpaper the text sits in a glass card; otherwise inside a drawn frame.
        val side = if (onWallpaper) 124 * u else 118 * u
        val textWidth = (width - side * 2).toInt()
        val header = headerHeight(card, u)
        val footer = 132 * u
        val outer = if (onWallpaper) 84 * u else 74 * u
        val chrome = outer * 2 + header + footer + 40 * u

        // Set the text as large as the shape allows (down to 60%); past that, grow the image.
        var scale = 1f
        var blocks: List<Block>
        while (true) {
            blocks = buildBlocks(card, l, textWidth, u, scale, shadow = !l.light)
            if (blocksHeight(blocks, u) + chrome <= baseHeight || scale <= 0.6f) break
            scale -= 0.05f
        }
        val height = max(baseHeight, ceil(blocksHeight(blocks, u) + chrome + 24 * u)).toInt()
        val w = width.toFloat(); val h = height.toFloat()

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        if (onWallpaper) {
            PatternRenderer.draw(c, w, h, wallpaper!!)
            val behind = bmp.copy(Bitmap.Config.ARGB_8888, false)
            Glass.card(c, behind, RectF(outer - 20 * u, outer, w - outer + 20 * u, h - outer), 48 * u, u, glass = true)
            behind.recycle()
        } else {
            background(c, w, h, u, l)
            frame(c, w, h, u, l)
        }

        // Header (kicker + surah name + ornament), footer (brand + credit), text centred between.
        var y = outer + 34 * u
        y = drawHeader(c, card, l, w, y, u)
        val footerTop = h - outer - footer
        val body = blocksHeight(blocks, u)
        var by = y + max(0f, (footerTop - y - body) / 2f)
        val left = (w - textWidth) / 2f
        for (b in blocks) {
            by += b.gapBefore * u
            if (b.layout != null) {
                c.save(); c.translate(left, by); b.layout.draw(c); c.restore()
                by += b.layout.height
            } else {
                ornament(c, w / 2, by + 14 * u, 150 * u, u, l.accent, 0x66)
                by += 28 * u
            }
        }
        drawFooter(c, card, l, w, footerTop, u)
        return bmp
    }

    // --- text ------------------------------------------------------------------------------

    /** A text layout, or a small ornament when [layout] is null; [gapBefore] in design units. */
    private class Block(val layout: StaticLayout?, val gapBefore: Float)

    private fun blocksHeight(blocks: List<Block>, u: Float) = blocks.sumOf { ((it.layout?.height?.toFloat() ?: (28 * u)) + it.gapBefore * u).toDouble() }.toFloat()

    private fun buildBlocks(card: ShareCard, l: Look, width: Int, u: Float, scale: Float, shadow: Boolean): List<Block> {
        val k = u * scale
        val out = mutableListOf<Block>()
        // [k] is in design units times the fit scale. Long text shrinks the large Arabic first; the
        // translation and labels keep a readable size (the image grows instead).
        val tk = max(k, u * 0.78f)
        val lk = max(k, u * 0.8f)
        card.basmala?.let { out += Block(text(it, width, 40f * k, l.accent, card.arabicFace, rtl = true, spacing = 1.5f, shadow = shadow), 0f) }
        card.arabic?.let { out += Block(text(it, width, 62f * k, l.ink, card.arabicFace, rtl = true, spacing = 1.5f, shadow = shadow), if (out.isEmpty()) 0f else 14f) }
        if (card.translation != null) {
            if (out.isNotEmpty()) out += Block(null, 26f)
            out += Block(
                text(card.translation, width, (if (card.translationRtl) 37f else 38f) * tk, l.body, card.translationFace, rtl = card.translationRtl, spacing = card.translationLineSpacing, shadow = shadow, weight = !card.translationRtl),
                if (out.isEmpty()) 0f else 26f,
            )
        }
        // A long narrator line is set smaller so it does not outweigh the hadith itself.
        val refSize = if (card.reference.length > 48) 28f else 34f
        out += Block(text("— " + card.reference, width, refSize * lk, l.accent, card.labelFace, rtl = card.rtlLabels, spacing = 1.2f, shadow = shadow, bold = true), 30f)
        card.grade?.let { out += Block(text(it, width, 25f * lk, l.muted, card.labelFace, rtl = card.rtlLabels, spacing = 1.15f, shadow = shadow), 8f) }
        return out
    }

    private fun text(
        s: String, width: Int, size: Float, color: Int, face: Typeface?, rtl: Boolean, spacing: Float,
        shadow: Boolean, bold: Boolean = false, tracking: Float = 0f, weight: Boolean = false,
    ): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size
            typeface = if (bold && face != null) Typeface.create(face, Typeface.BOLD) else face
            letterSpacing = tracking
            // Variable fonts (Manrope) default to a very light weight; a regular weight reads better
            // on an image. Static fonts ignore this.
            if (weight) fontVariationSettings = "'wght' 480"
            if (shadow) setShadowLayer(size * 0.16f, 0f, size * 0.04f, 0x80000000.toInt())
        }
        return StaticLayout.Builder.obtain(s, 0, s.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(if (rtl) TextDirectionHeuristics.ANYRTL_LTR else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, spacing)
            .setIncludePad(true)
            .build()
    }

    // --- header and footer -----------------------------------------------------------------

    private fun headerHeight(card: ShareCard, u: Float) = (if (card.heading != null) 190f else 104f) * u

    private fun drawHeader(c: Canvas, card: ShareCard, l: Look, w: Float, top: Float, u: Float): Float {
        val shadow = !l.light
        val kicker = label(card.kicker, (if (card.rtlLabels) 30f else 24f) * u, l.accent, card.labelFace, card.rtlLabels, shadow, bold = true)
        val kw = kicker.measureText(card.kicker)
        val star = 13f * u
        val gap = 18f * u
        var y = top + 26f * u
        star8(c, w / 2 - kw / 2 - gap - star, y - 8f * u, star, l.accent)
        star8(c, w / 2 + kw / 2 + gap + star, y - 8f * u, star, l.accent)
        c.drawText(card.kicker, w / 2 - kw / 2, y, kicker)
        if (card.heading != null) {
            val hp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = l.ink; textSize = 58f * u; typeface = card.headingFace
                if (shadow) setShadowLayer(9f * u, 0f, 2f * u, 0x80000000.toInt())
            }
            val hw = hp.measureText(card.heading)
            y += 92f * u
            c.drawText(card.heading, w / 2 - hw / 2, y, hp)
        }
        y += 44f * u
        ornament(c, w / 2, y, 210 * u, u, l.accent, 0x8C)
        return y + 34f * u
    }

    private fun drawFooter(c: Canvas, card: ShareCard, l: Look, w: Float, top: Float, u: Float) {
        val shadow = !l.light
        val brand = label(card.brand, 26f * u, l.accent, card.labelFace, rtl = false, shadow = shadow, bold = true, tracking = 0.42f)
        val bw = brand.measureText(card.brand)
        val y = top + 70f * u
        val s = 11f * u
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (l.accent and 0x00FFFFFF) or (0x55 shl 24); strokeWidth = 1.4f * u }
        c.drawLine(w / 2 - bw / 2 - 90 * u, y - 9 * u, w / 2 - bw / 2 - 30 * u, y - 9 * u, line)
        c.drawLine(w / 2 + bw / 2 + 30 * u, y - 9 * u, w / 2 + bw / 2 + 90 * u, y - 9 * u, line)
        star8(c, w / 2 - bw / 2 - 18 * u, y - 9 * u, s, l.accent)
        // Letter-spacing adds space after the last letter too; centre on the visible letters.
        c.drawText(card.brand, w / 2 - bw / 2 + brand.letterSpacing * brand.textSize / 2, y, brand)
        val cp = label(card.credit, 20f * u, l.muted, card.labelFace, card.rtlLabels, shadow, tracking = 0.04f)
        val max = w - 240 * u
        if (cp.measureText(card.credit) > max) cp.textSize *= max / cp.measureText(card.credit)
        c.drawText(card.credit, w / 2 - cp.measureText(card.credit) / 2, y + 40f * u, cp)
    }

    private fun label(s: String, size: Float, color: Int, face: Typeface?, rtl: Boolean, shadow: Boolean, bold: Boolean = false, tracking: Float = 0.24f) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size
            typeface = if (bold && face != null) Typeface.create(face, Typeface.BOLD) else face ?: if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            if (!rtl) letterSpacing = tracking
            if (shadow) setShadowLayer(size * 0.3f, 0f, size * 0.06f, 0x80000000.toInt())
        }

    // --- art -------------------------------------------------------------------------------

    private fun background(c: Canvas, w: Float, h: Float, u: Float, l: Look) {
        c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, 0f, h, l.top, l.bottom, Shader.TileMode.CLAMP) })
        if (Color.alpha(l.glow) > 0) {
            c.drawRect(0f, 0f, w, h, Paint().apply {
                shader = RadialGradient(w / 2, h * 0.42f, max(w, h) * 0.62f, l.glow, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            })
        }
        // An eight-point star lattice, faded out behind the text so it never crosses the letters.
        val layer = c.saveLayer(0f, 0f, w, h, null)
        lattice(c, w, h, u, l.pattern)
        c.drawRect(0f, 0f, w, h, Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = RadialGradient(
                w / 2, h / 2, max(w, h) * 0.72f,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.BLACK), floatArrayOf(0f, 0.5f, 0.95f), Shader.TileMode.CLAMP,
            )
        })
        c.restoreToCount(layer)
        if (!l.light) {
            c.drawRect(0f, 0f, w, h, Paint().apply {
                shader = RadialGradient(w / 2, h / 2, max(w, h) * 0.78f, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, 0x73000000), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            })
        }
    }

    /** Eight-point stars (two crossed squares) on a square grid, joined point to point. */
    private fun lattice(c: Canvas, w: Float, h: Float, u: Float, color: Int) {
        val s = 135f * u
        val r = s * 0.42f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f * u; this.color = color; strokeJoin = Paint.Join.ROUND }
        val cols = (w / s).toInt() + 2
        val rows = (h / s).toInt() + 2
        val ox = (w - (cols - 1) * s) / 2
        val oy = (h - (rows - 1) * s) / 2
        for (i in 0 until cols) for (j in 0 until rows) {
            val cx = ox + i * s; val cy = oy + j * s
            c.drawPath(starOutline(cx, cy, r, r * 0.76f), p)
            c.drawCircle(cx, cy, r * 0.3f, p)
            // Links to the neighbour on the right and below, from star point to star point.
            c.drawLine(cx + r, cy, cx + s - r, cy, p)
            c.drawLine(cx, cy + r, cx, cy + s - r, p)
        }
    }

    /** A double frame with a small star at each corner. */
    private fun frame(c: Canvas, w: Float, h: Float, u: Float, l: Look) {
        val a = 42f * u; val b = 56f * u
        val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f * u; color = (l.accent and 0x00FFFFFF) or (0x8C shl 24) }
        val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f * u; color = (l.accent and 0x00FFFFFF) or (0x4D shl 24) }
        c.drawRect(a, a, w - a, h - a, outer)
        c.drawRect(b, b, w - b, h - b, inner)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = l.top }
        for ((x, y) in listOf(a to a, w - a to a, a to h - a, w - a to h - a)) {
            c.drawCircle(x, y, 19f * u, Paint(bg).apply { color = if (y < h / 2) l.top else l.bottom })
            star8(c, x, y, 16f * u, l.accent)
        }
    }

    /** line — star — line */
    private fun ornament(c: Canvas, cx: Float, cy: Float, half: Float, u: Float, color: Int, alpha: Int) {
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = (color and 0x00FFFFFF) or (alpha shl 24); strokeWidth = 1.5f * u }
        c.drawLine(cx - half, cy, cx - 22 * u, cy, line)
        c.drawLine(cx + 22 * u, cy, cx + half, cy, line)
        c.drawCircle(cx - half, cy, 2.4f * u, Paint(line).apply { style = Paint.Style.FILL })
        c.drawCircle(cx + half, cy, 2.4f * u, Paint(line).apply { style = Paint.Style.FILL })
        star8(c, cx, cy, 11f * u, color)
    }

    private fun star8(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        c.drawPath(starOutline(cx, cy, r, r * 0.45f), Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun starOutline(cx: Float, cy: Float, outer: Float, inner: Float): Path {
        val path = Path()
        for (k in 0 until 16) {
            val r = if (k % 2 == 0) outer else inner
            val a = -PI / 2 + k * PI / 8
            val x = cx + (r * cos(a)).toFloat(); val y = cy + (r * sin(a)).toFloat()
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}
