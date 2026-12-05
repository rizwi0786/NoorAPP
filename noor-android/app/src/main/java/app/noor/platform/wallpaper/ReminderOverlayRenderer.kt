package app.noor.platform.wallpaper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import app.noor.R
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentType
import app.noor.domain.model.ReligiousContent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Renders the active reminder (Arabic + translation + reference) onto a wallpaper bitmap.
 * Since third-party apps cannot draw on the secure lock screen, baking the reminder into the
 * user-chosen lock wallpaper is the honest, supported way to show it there (08 §3).
 *
 * Integrity: text is never truncated or ellipsized (07 §2 "no truncation changes meaning").
 * If it cannot fit at the minimum size, Arabic is omitted before the translation; if the
 * translation still does not fit, only the reference is shown.
 */
@Singleton
class ReminderOverlayRenderer @Inject constructor(@ApplicationContext private val context: Context) {

    private val quranFace: Typeface? by lazy { runCatching { ResourcesCompat.getFont(context, R.font.amiri_quran) }.getOrNull() }
    private val arabicFace: Typeface? by lazy { runCatching { ResourcesCompat.getFont(context, R.font.amiri_regular) }.getOrNull() }
    private val urduFace: Typeface? by lazy { runCatching { ResourcesCompat.getFont(context, R.font.noto_nastaliq_urdu) }.getOrNull() }
    private val latinFace: Typeface? by lazy { runCatching { ResourcesCompat.getFont(context, R.font.manrope) }.getOrNull() }

    /** Hijri date shown as the card header: big gold day, month name, year. */
    data class HijriHeader(val day: String, val month: String, val year: String, val rtl: Boolean)

    data class Overlay(
        val content: ReligiousContent,
        val translationLanguage: ContentLanguage,
        val showArabic: Boolean,
        val referenceLabel: String,
        /** Hijri date line (the system lock-screen clock cannot show it, so it is drawn here). */
        val hijri: HijriHeader? = null,
        /** NOW / NEXT prayer panel with sunrise & sunset, drawn under the reminder card. */
        val prayer: PrayerPanel? = null,
        /** Frosted-glass cards (blur the wallpaper behind them) instead of solid dark cards. */
        val glass: Boolean = true,
        /** User-chosen reminder fonts and text size. */
        val fonts: app.noor.ui.theme.QuoteFontPrefs = app.noor.ui.theme.QuoteFontPrefs(),
        /** A Name of Allah in a medallion above the card, filling the open space under the clock. */
        val crown: Crown? = null,
    )

    /** [meaning] is null in Arabic (the Name itself is the meaning). */
    data class Crown(val arabic: String, val transliteration: String, val meaning: String?, val rtl: Boolean)

    /**
     * @param background the wallpaper exactly as drawn under the overlay (used for the glass blur).
     * @param wallpaper the design underneath; ones that frame the space themselves get no medallion.
     */
    fun draw(canvas: Canvas, width: Float, height: Float, overlay: Overlay, background: android.graphics.Bitmap? = null, wallpaper: app.noor.domain.model.Wallpaper? = null) {
        val u = min(width, height) / 1080f
        val boxWidth = (width * 0.84f).toInt()
        val prayerHeight = overlay.prayer?.let { PrayerPanelRenderer.height(it, u) } ?: 0f
        val maxHeight = height * 0.36f - (if (prayerHeight > 0) prayerHeight + 18 * u else 0f)
        val top = height * 0.44f

        val translation = overlay.content.translation(overlay.translationLanguage)?.text
            ?.takeIf { overlay.translationLanguage != ContentLanguage.ARABIC }
        val isUrdu = overlay.translationLanguage == ContentLanguage.URDU

        var scale = 1f
        var includeArabic = overlay.showArabic
        var includeTranslation = translation != null
        var layouts: List<StaticLayout> = emptyList()
        while (true) {
            layouts = buildLayouts(overlay, translation, includeArabic, includeTranslation, isUrdu, boxWidth - (56 * u).toInt(), u * scale)
            val total = layouts.sumOf { it.height } + (layouts.size - 1) * (22 * u) + (if (overlay.hijri != null) HIJRI_HEADER * u else 0f)
            if (total <= maxHeight) break
            when {
                scale > 0.62f -> scale -= 0.06f
                includeArabic && includeTranslation -> { includeArabic = false; scale = 1f }
                includeTranslation -> { includeTranslation = false; includeArabic = false; scale = 1f }
                else -> break
            }
        }

        val headerHeight = if (overlay.hijri != null) HIJRI_HEADER * u else 0f
        val contentHeight = headerHeight + layouts.sumOf { it.height } + (layouts.size - 1) * (22 * u)
        val pad = 28 * u
        val left = (width - boxWidth) / 2f
        val rect = RectF(left, top, left + boxWidth, top + contentHeight + pad * 2)
        Glass.card(canvas, background, rect, 40 * u, u, overlay.glass)
        if (overlay.crown != null && (wallpaper == null || !hasOwnFrame(wallpaper))) {
            drawCrown(canvas, width, height * 0.15f, top - 26 * u, u, overlay.crown, background, overlay.glass)
        }

        var y = top + pad
        overlay.hijri?.let { h ->
            drawHijriHeader(canvas, left, y, boxWidth.toFloat(), u, h)
            y += headerHeight
        }
        for (layout in layouts) {
            canvas.save()
            canvas.translate(left + pad, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 22 * u
        }

        overlay.prayer?.let { p ->
            val face = if (p.rtl) arabicFace else latinFace
            PrayerPanelRenderer.draw(canvas, left, rect.bottom + 18 * u, boxWidth.toFloat(), u, p, face, background, overlay.glass)
        }
    }

    /**
     * [crescent] 19  Jumada al-Akhirah  1448 AH
     *        ──────── ✦ ────────
     */
    private fun drawHijriHeader(c: Canvas, left: Float, top: Float, width: Float, u: Float, h: HijriHeader) {
        val face = if (h.rtl) arabicFace else latinFace
        val dayPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE3C27A.toInt(); textSize = 46f * u
            typeface = if (face != null) android.graphics.Typeface.create(face, android.graphics.Typeface.BOLD) else android.graphics.Typeface.DEFAULT_BOLD
            setShadowLayer(8f * u, 0f, 2f * u, 0xB3000000.toInt())
        }
        val monthPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5F5F5.toInt(); textSize = 30f * u; typeface = face
            setShadowLayer(8f * u, 0f, 2f * u, 0xB3000000.toInt())
        }
        val yearPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xE6FFFFFF.toInt(); textSize = 24f * u; typeface = face
            setShadowLayer(8f * u, 0f, 2f * u, 0xB3000000.toInt())
        }
        val icon = 34f * u
        val gap = 12f * u
        val parts = if (h.rtl) listOf(h.year to yearPaint, h.month to monthPaint, h.day to dayPaint) else listOf(h.day to dayPaint, h.month to monthPaint, h.year to yearPaint)
        val textW = parts.sumOf { (t, p) -> p.measureText(t).toDouble() }.toFloat() + gap * (parts.size - 1)
        val total = icon + gap + textW
        var x = left + (width - total) / 2
        val baseline = top + 44f * u
        PrayerPanelRenderer.drawIcon(c, SkyIcon.MOON, x + icon / 2, baseline - 14f * u, icon)
        x += icon + gap
        for ((t, p) in parts) {
            c.drawText(t, x, baseline, p)
            x += p.measureText(t) + gap
        }
        // Ornamental divider: line — star — line
        val dy = top + 70f * u
        val cx = left + width / 2
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55E3C27A; strokeWidth = 1.5f * u }
        c.drawLine(cx - width * 0.28f, dy, cx - 16f * u, dy, line)
        c.drawLine(cx + 16f * u, dy, cx + width * 0.28f, dy, line)
        val star = android.graphics.Path()
        for (k in 0 until 8) {
            val r = if (k % 2 == 0) 8f * u else 3f * u
            val a = -Math.PI / 2 + k * Math.PI / 4
            val px = cx + (r * Math.cos(a)).toFloat(); val py = dy + (r * Math.sin(a)).toFloat()
            if (k == 0) star.moveTo(px, py) else star.lineTo(px, py)
        }
        star.close()
        c.drawPath(star, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE3C27A.toInt() })
    }

    /**
     * The Name medallion, centred in the space between the system clock ([from]) and the card ([to]):
     * a soft shade that calms the pattern, an eight-point star whose points frame a glass disc, the
     * Name in Arabic with its transliteration inside, and its meaning underneath.
     */
    private fun drawCrown(c: Canvas, width: Float, from: Float, to: Float, u: Float, crown: Crown, background: android.graphics.Bitmap?, glass: Boolean) {
        val meaningH = if (crown.meaning != null) 52f * u else 0f
        val room = to - from
        val r = minOf(165f * u, (room - meaningH - 24f * u) / 2f / 1.16f)
        if (r < 70f * u) return // not enough space on this screen: leave it open
        val cx = width / 2
        val cy = from + (room - meaningH) / 2f
        val gold = 0xFFE3C27A.toInt()

        // Shade: the busy pattern recedes around the medallion.
        c.drawCircle(cx, cy, r * 2.3f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(cx, cy, r * 2.3f, intArrayOf(0xB3000000.toInt(), 0x73000000, 0x00000000), floatArrayOf(0f, 0.55f, 1f), android.graphics.Shader.TileMode.CLAMP)
        })
        // Eight-point star (two crossed squares); the disc covers its middle so only the points show.
        val star = android.graphics.Path()
        for (k in 0 until 16) {
            val rr = if (k % 2 == 0) r * 1.16f else r * 1.16f * 0.765f
            val a = -Math.PI / 2 + k * Math.PI / 8
            val px = cx + (rr * Math.cos(a)).toFloat(); val py = cy + (rr * Math.sin(a)).toFloat()
            if (k == 0) star.moveTo(px, py) else star.lineTo(px, py)
        }
        star.close()
        c.drawPath(star, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x73000000 })
        c.drawPath(star, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f * u; color = 0xCCE3C27A.toInt(); strokeJoin = Paint.Join.ROUND })
        Glass.card(c, background, RectF(cx - r, cy - r, cx + r, cy + r), r, u, glass)
        c.drawCircle(cx, cy, r - 9f * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f * u; color = 0x66E3C27A })

        // The Name, fitted to the disc.
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold; typeface = quranFace; textSize = r * 0.56f
            setShadowLayer(8f * u, 0f, 2f * u, 0xB3000000.toInt())
        }
        val maxW = r * 1.45f
        if (namePaint.measureText(crown.arabic) > maxW) namePaint.textSize *= maxW / namePaint.measureText(crown.arabic)
        val fm = namePaint.fontMetrics
        val nameBase = cy - (fm.ascent + fm.descent) / 2f - r * 0.06f
        c.drawText(crown.arabic, cx - namePaint.measureText(crown.arabic) / 2f, nameBase, namePaint)
        val tPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xD9FFFFFF.toInt(); typeface = latinFace?.let { android.graphics.Typeface.create(it, android.graphics.Typeface.BOLD) }; textSize = r * 0.12f; letterSpacing = 0.18f
            setShadowLayer(6f * u, 0f, 1.5f * u, 0xB3000000.toInt())
        }
        val tr = crown.transliteration.uppercase()
        c.drawText(tr, cx - tPaint.measureText(tr) / 2f + tPaint.letterSpacing * tPaint.textSize / 2, cy + r * 0.62f, tPaint)

        crown.meaning?.let { m ->
            val mp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xF2FFFFFF.toInt(); typeface = if (crown.rtl) urduFace else latinFace; textSize = (if (crown.rtl) 30f else 28f) * u
                setShadowLayer(10f * u, 0f, 2f * u, 0xE6000000.toInt())
            }
            val mw = width * 0.8f
            if (mp.measureText(m) > mw) mp.textSize *= mw / mp.measureText(m)
            c.drawText(m, cx - mp.measureText(m) / 2f, cy + r * 1.16f + 40f * u, mp)
        }
    }

    companion object {
        private const val HIJRI_HEADER = 96f

        /** Designs that already frame the space above the card (arches, mihrab) or are photos. */
        fun hasOwnFrame(w: app.noor.domain.model.Wallpaper): Boolean = w.pattern in setOf(
            app.noor.domain.model.PatternKind.ARCH_COLONNADE, app.noor.domain.model.PatternKind.MIHRAB, app.noor.domain.model.PatternKind.PHOTO,
        )
    }

    private fun buildLayouts(
        overlay: Overlay,
        translation: String?,
        includeArabic: Boolean,
        includeTranslation: Boolean,
        isUrdu: Boolean,
        width: Int,
        u: Float,
    ): List<StaticLayout> {
        val list = mutableListOf<StaticLayout>()
        val c = overlay.content
        val f = overlay.fonts
        val k = f.size.scale
        fun face(font: app.noor.ui.theme.QuoteFont) = app.noor.ui.theme.QuoteTypefaces.typeface(context, font)
        if (includeArabic) {
            val font = if (c.type == ContentType.QURAN) f.quran else f.hadith
            list += layout(c.arabicForDisplay, width, 46f * u * k * font.sizeAdj, Color.WHITE, face(font) ?: quranFace, rtl = true, lineSpacing = 1.35f)
        }
        if (includeTranslation && translation != null) {
            list += if (isUrdu) {
                val font = f.urdu
                layout(translation, width, 34f * u * k * font.sizeAdj, 0xF2FFFFFF.toInt(), face(font) ?: urduFace, rtl = true, lineSpacing = if (font == app.noor.ui.theme.QuoteFont.NASTALIQ || font == app.noor.ui.theme.QuoteFont.GULZAR) 1.25f else 1.3f)
            } else {
                val font = f.english
                layout(translation, width, 34f * u * k * font.sizeAdj, 0xF2FFFFFF.toInt(), face(font) ?: latinFace, rtl = false, lineSpacing = 1.2f)
            }
        }
        list += layout(overlay.referenceLabel, width, 26f * u, 0xFFE3C27A.toInt(), latinFace, rtl = isUrdu, lineSpacing = 1.1f)
        return list
    }

    private fun layout(text: String, width: Int, size: Float, color: Int, face: Typeface?, rtl: Boolean, lineSpacing: Float): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size; typeface = face
            setShadowLayer(size * 0.18f, 0f, size * 0.05f, 0xB3000000.toInt())
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(if (rtl) TextDirectionHeuristics.ANYRTL_LTR else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, lineSpacing)
            .setIncludePad(true)
            .build()
    }
}
