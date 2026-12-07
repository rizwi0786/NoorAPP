package app.noor.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import app.noor.R
import app.noor.platform.wallpaper.PrayerPanelRenderer
import app.noor.platform.wallpaper.SkyIcon
import app.noor.ui.theme.QuoteFont
import app.noor.ui.theme.QuoteTypefaces
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ---- What each widget shows (plain values: the drawing code knows nothing about repositories) ----

/**
 * Text direction of the widget's language, whether the home screen itself is right-to-left, and the
 * card's corner radius in dp (the phone's own widget radius on Android 12+).
 */
internal data class WidgetStyle(val rtlText: Boolean = false, val mirror: Boolean = false, val radius: Float = 24f)

internal data class ReminderModel(
    /** The reminder's topic, e.g. "Trust in Allah". */
    val topic: String?,
    val arabic: String?,
    val arabicFont: QuoteFont,
    val translation: String?,
    val translationFont: QuoteFont,
    val translationRtl: Boolean,
    val reference: String,
    val favourite: Boolean,
    /** Shown instead when the text is too long to show whole at this size (never cut, 07 §2). */
    val tapToRead: String,
    /** No reminder yet. */
    val empty: String? = null,
)

internal data class PrayerModel(
    /** "NOW" or "NEXT". */
    val label: String,
    val name: String,
    val icon: SkyIcon,
    /** "6:58 PM – 5:21 AM", or "Starts 12:05 PM". */
    val range: String,
    val progress: Float,
    /** "Then Fajr · 5:21 AM". */
    val then: String?,
    /** No location yet: this message replaces everything. */
    val setup: String? = null,
    /**
     * "1:12:30 left", drawn into the picture. Only for previews: on the home screen a live
     * Chronometer is placed at the same spot instead.
     */
    val countdown: String? = null,
    /** When this prayer's time ends: "Until 5:21 AM" (or "Starts 12:05 PM" while waiting for the next). */
    val until: String? = null,
)

internal enum class CellState { PRAYED, OPEN, LATER }

internal data class PrayerCell(val name: String, val time: String, val state: CellState, val current: Boolean)

internal data class TrackerModel(
    /** "3 of 5 prayed". */
    val title: String,
    /** "12-day streak", or an invitation to start one. */
    val streak: String,
    val streakActive: Boolean,
    val cells: List<PrayerCell>,
    val setup: String? = null,
    /** The prayer of the moment, "Asr", and when its time ends, "Until 5:21 PM". */
    val now: String? = null,
    val until: String? = null,
)

internal data class HijriModel(
    /** "Sat, 5 Dec". */
    val gregorian: String,
    val day: String,
    val month: String,
    val year: String,
    /** Day of the lunar month, 1–30: the moon is drawn at this phase. */
    val moonDay: Int,
    /** "Ramadan in 84 days". */
    val occasion: String?,
)

internal data class NameModel(val arabic: String, val meaning: String?, val counter: String)

internal data class QiblaModel(
    /** Degrees clockwise from true north. */
    val bearing: Float,
    val title: String,
    /** "267°". */
    val angle: String,
    /** "West": the nearest of the eight directions. */
    val direction: String,
    /** "3,812 km". */
    val distance: String,
    val place: String?,
    /** The dial's mark for north: "N". */
    val north: String,
    /** Shown in place of everything else until a location is set. */
    val setup: String? = null,
)

internal data class TasbihModel(
    val arabic: String,
    val transliteration: String,
    val count: Int,
    val target: Int,
    /** "Today 264". */
    val today: String,
    /** The two numbers in the user's numerals. */
    val countText: String = count.toString(),
    val targetText: String = target.toString(),
)

internal data class OverviewModel(
    val prayer: PrayerModel,
    val text: String?,
    val textFont: QuoteFont,
    val textRtl: Boolean,
    val reference: String?,
    val tapToRead: String,
    val cells: List<PrayerCell>,
    /** "3/5". */
    val tally: String,
    val hijri: String,
    /** The run of complete days as a number, "12"; null when there is none yet. */
    val streak: String? = null,
)

/**
 * Draws NOOR's home-screen widgets as images. Drawing them (rather than laying out launcher
 * text views) gives every phone the same result, the app's own Arabic and Urdu fonts, and progress
 * rings, and lets the designs be rendered and reviewed off-device.
 *
 * All measurements are in dp: the canvas is scaled by the screen density.
 */
internal object WidgetArt {
    const val INK = 0xFFF4F1E8.toInt()
    const val MUTED = 0xFF9DAAA4.toInt()
    const val GOLD = 0xFFE3C27A.toInt()
    private const val TRACK = 0x26FFFFFF
    private const val PAD = 14f

    enum class Side { START, CENTER, END }

    /**
     * Where the live countdown goes, in dp from the picture's real left, right and top edges, with
     * the text's [gravity] (android.view.Gravity) inside that band.
     */
    data class Chrono(val gravity: Int, val left: Float, val right: Float, val y: Float, val size: Float, val color: Int)

    /** A part of the picture that does something of its own when tapped (dp, real left and top). */
    class Zone(val id: String, val left: Float, val top: Float, val right: Float, val bottom: Float)

    const val ZONE_FAVOURITE = "favourite"
    const val ZONE_NEXT = "next"
    const val ZONE_RESET = "reset"
    const val ZONE_PRAYER = "prayer"
    /** Followed by the cell's index: "cell:0" … "cell:4". */
    const val ZONE_CELL = "cell:"

    class Result(val bitmap: Bitmap, val chrono: Chrono? = null, val zones: List<Zone> = emptyList())

    class Fonts(private val context: Context) {
        private fun res(id: Int): Typeface? = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull()
        val latin: Typeface? by lazy { res(R.font.manrope) }
        val naskh: Typeface? by lazy { res(R.font.noto_naskh_arabic) }
        val quran: Typeface? by lazy { res(R.font.amiri_quran) }
        val amiri: Typeface? by lazy { res(R.font.amiri_regular) }
        fun quote(f: QuoteFont): Typeface? = QuoteTypefaces.typeface(context, f)

        /** Manrope for Latin letters and digits, falling back to Naskh for Arabic script (Android 10+). */
        private val mixed: Typeface? by lazy {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@lazy null
            runCatching {
                fun family(id: Int) = android.graphics.fonts.FontFamily.Builder(android.graphics.fonts.Font.Builder(context.resources, id).build()).build()
                Typeface.CustomFallbackBuilder(family(R.font.manrope)).addCustomFallback(family(R.font.noto_naskh_arabic)).build()
            }.getOrNull()
        }

        /** Labels in the widget's language; mixed text ("5:21 · فجر") keeps one look. */
        fun label(st: WidgetStyle): Typeface? = if (st.rtlText) mixed ?: naskh else latin
    }

    private class Sheet(val w: Float, val h: Float, scale: Float, st: WidgetStyle) {
        val mirror = st.mirror
        val radius = min(st.radius, min(w, h) / 2f)
        val bitmap: Bitmap = Bitmap.createBitmap(max(1, (w * scale).roundToInt()), max(1, (h * scale).roundToInt()), Bitmap.Config.ARGB_8888)
        val c: Canvas = Canvas(bitmap).apply { scale(scale, scale) }
        /** Physical x of a point [x] dp from the start edge. */
        fun sx(x: Float) = if (mirror) w - x else x
        val startAlign get() = if (mirror) Paint.Align.RIGHT else Paint.Align.LEFT
        val endAlign get() = if (mirror) Paint.Align.LEFT else Paint.Align.RIGHT

        /** A tap zone from [x0] to [x1] dp from the start edge. */
        fun zone(id: String, x0: Float, y0: Float, x1: Float, y1: Float) = Zone(id, min(sx(x0), sx(x1)), y0, max(sx(x0), sx(x1)), y1)

        /** The countdown [x] dp from the [side] edge, at most [width] dp wide. Real left and right: the picture is already mirrored. */
        @android.annotation.SuppressLint("RtlHardcoded")
        fun chrono(side: Side, x: Float, y: Float, size: Float, width: Float = w - x - PAD): Chrono {
            val far = (w - x - width).coerceAtLeast(0f)
            return when {
                side == Side.CENTER -> Chrono(android.view.Gravity.CENTER_HORIZONTAL, PAD, PAD, y, size, GOLD)
                (side == Side.START) != mirror -> Chrono(android.view.Gravity.LEFT, x, far, y, size, GOLD)
                else -> Chrono(android.view.Gravity.RIGHT, far, x, y, size, GOLD)
            }
        }
    }

    /** Draws [text] where the Chronometer would show it (a text view without font padding). */
    @android.annotation.SuppressLint("RtlHardcoded")
    private fun countdown(sh: Sheet, ch: Chrono, text: String?, face: Typeface?): Chrono {
        if (text == null) return ch
        val p = tp(ch.size, ch.color, face, 600)
        val baseline = ch.y - p.fontMetrics.ascent
        when (ch.gravity) {
            android.view.Gravity.LEFT -> sh.c.line(text, ch.left, baseline, p, Paint.Align.LEFT)
            android.view.Gravity.RIGHT -> sh.c.line(text, sh.w - ch.right, baseline, p, Paint.Align.RIGHT)
            else -> sh.c.line(text, (ch.left + sh.w - ch.right) / 2f, baseline, p)
        }
        return ch
    }

    // ---- 1. Reminder (card, or text straight on the wallpaper) ------------------------------------

    fun reminder(m: ReminderModel, w: Float, h: Float, scale: Float, f: Fonts, st: WidgetStyle, transparent: Boolean): Result {
        val sh = Sheet(w, h, scale, st)
        if (!transparent) card(sh)
        val c = sh.c
        val pad = if (transparent) 8f else 16f
        val ink = if (transparent) 0xFFFFFFFF.toInt() else INK

        // Header: the topic at the start; save and "another one" at the end.
        m.topic?.takeIf { m.empty == null }?.let {
            val p = tp(10.5f, GOLD, f.label(st), 700, tracking = if (st.rtlText) 0f else 0.12f, shadow = transparent)
            c.line(if (st.rtlText) it else it.uppercase(), sh.sx(pad), pad + 12f, p, sh.startAlign, w - pad - 84f)
        }
        if (m.empty == null) {
            heart(c, sh.sx(w - 58f), pad + 8f, 15f, if (m.favourite) GOLD else MUTED, filled = m.favourite, shadow = transparent)
            refresh(c, sh.sx(w - 22f), pad + 8f, 15f, if (transparent) ink else MUTED, shadow = transparent)
        }

        val tw = w - pad * 2
        if (m.empty != null) {
            val l = note(m.empty, f.label(st), st, tw, h - pad * 2, transparent)
            c.block(l, pad, (h - l.height) / 2f)
            return Result(sh.bitmap)
        }
        val ref = block(m.reference, tp(10.5f, GOLD, f.label(st), 600, shadow = transparent), tw, st.rtlText, 1f)
        val top = pad + 21f
        val bottom = h - pad - ref.height - 4f
        val avail = bottom - top
        val gap = 7f

        fun build(k: Float, ar: Boolean, tr: Boolean): List<StaticLayout> = buildList {
            if (ar && m.arabic != null) add(block(m.arabic, tp(21f * k * m.arabicFont.sizeAdj, ink, f.quote(m.arabicFont) ?: f.quran, shadow = transparent), tw, true, 1.12f))
            if (tr && m.translation != null) {
                add(
                    block(
                        m.translation,
                        tp((if (m.translationRtl) 14f else 14.5f) * k * m.translationFont.sizeAdj, if (transparent) ink else 0xF0F4F1E8.toInt(), f.quote(m.translationFont) ?: f.latin, 480, shadow = transparent),
                        tw, m.translationRtl, spacing(m.translationFont, m.translationRtl),
                    ),
                )
            }
        }
        fun height(p: List<StaticLayout>) = p.sumOf { it.height } + gap * (p.size - 1).coerceAtLeast(0)
        // The largest setting that shows the text whole: both, then the translation, then the Arabic.
        val scales = floatArrayOf(1.3f, 1.15f, 1f, 0.92f, 0.85f, 0.78f)
        val options = listOf(true to true, false to true, true to false).filter { (ar, tr) -> (!ar || m.arabic != null) && (!tr || m.translation != null) }.distinct()
        var parts: List<StaticLayout>? = null
        search@ for ((ar, tr) in options) for (k in scales) {
            val p = build(k, ar, tr)
            if (p.isNotEmpty() && height(p) <= avail) { parts = p; break@search }
        }
        val shown = parts ?: listOf(block(m.tapToRead, tp(12.5f, MUTED, f.label(st), 500, shadow = transparent), tw, st.rtlText))
        var y = top + max(0f, (avail - height(shown)) / 2f)
        for (l in shown) { c.block(l, pad, y); y += l.height + gap }
        c.block(ref, pad, h - pad - ref.height)
        return Result(sh.bitmap, zones = listOf(sh.zone(ZONE_FAVOURITE, w - 78f, 0f, w - 40f, pad + 30f), sh.zone(ZONE_NEXT, w - 40f, 0f, w, pad + 30f)))
    }

    /** Line spacing on top of each font's own line height (Nastaliq is already tall). */
    private fun spacing(font: QuoteFont, rtl: Boolean) = when {
        font == QuoteFont.NASTALIQ || font == QuoteFont.GULZAR -> 1.12f
        rtl -> 1.15f
        else -> 1.02f
    }

    // ---- 2. Now and next prayer ---------------------------------------------------------------

    fun prayer(m: PrayerModel, w: Float, h: Float, scale: Float, f: Fonts, st: WidgetStyle): Result {
        val sh = Sheet(w, h, scale, st)
        card(sh)
        val c = sh.c
        val face = f.label(st)
        if (m.setup != null) { message(sh, m.setup, face, st); return Result(sh.bitmap) }

        if (w >= h * 1.9f) {
            // Wide and short: ring at the start, name beside it, countdown at the end.
            val d = (h - PAD * 2).coerceIn(30f, 54f)
            val cx = PAD + d / 2
            ring(c, sh.sx(cx), h / 2, d, m.progress, m.icon)
            val tx = PAD + d + 12f
            c.line(m.label, sh.sx(tx), h / 2 - 9f, tp(10f, GOLD, face, 700, if (st.rtlText) 0f else 0.16f), sh.startAlign)
            // The countdown needs about 100 dp beside the name; a narrower widget shows the name alone.
            val room = w >= 260f
            c.line(m.name, sh.sx(tx), h / 2 + 13f, tp(19f, INK, face, 700), sh.startAlign, w - tx - PAD - (if (room) 108f else 0f))
            if (!room) return Result(sh.bitmap)
            // Under the countdown, when its time ends, if the widget is tall enough for two lines.
            val until = m.until?.takeIf { h >= 62f }
            if (until != null) c.line(until, sh.sx(w - PAD), h / 2 + 16f, tp(10.5f, MUTED, face, 500), sh.endAlign, 100f)
            return Result(sh.bitmap, countdown(sh, sh.chrono(Side.END, PAD, if (until != null) h / 2 - 18f else h / 2 - 10f, 15f, 100f), m.countdown, face))
        }

        val showLabel = h >= 128f
        // First when this one ends; what comes after it only on a taller widget.
        val showUntil = h >= 146f && m.until != null
        val showThen = h >= 174f && m.then != null
        val d = (h * 0.3f).coerceIn(34f, 54f)
        val total = (if (showLabel) 18f else 0f) + d + 30f + 20f + (if (showUntil) 16f else 0f) + (if (showThen) 16f else 0f)
        var y = (h - total) / 2f
        if (showLabel) {
            c.line(m.label, w / 2, y + 10f, tp(10f, GOLD, face, 700, if (st.rtlText) 0f else 0.18f), maxWidth = w - PAD * 2)
            y += 18f
        }
        ring(c, w / 2, y + d / 2, d, m.progress, m.icon)
        y += d
        c.line(m.name, w / 2, y + 25f, tp(21f, INK, face, 700), maxWidth = w - PAD * 2)
        y += 30f
        val chrono = countdown(sh, sh.chrono(Side.CENTER, 0f, y - 1f, 14f), m.countdown, face)
        y += 20f
        if (showUntil) {
            c.line(m.until.orEmpty(), w / 2, y + 11f, tp(11f, 0xD9F4F1E8.toInt(), face, 600), maxWidth = w - PAD * 2)
            y += 16f
        }
        if (showThen) c.line(m.then.orEmpty(), w / 2, y + 11f, tp(10.5f, MUTED, face, 500), maxWidth = w - PAD * 2)
        return Result(sh.bitmap, chrono)
    }

    // ---- 3. Today's prayers, ticked off --------------------------------------------------------

    fun tracker(m: TrackerModel, w: Float, h: Float, scale: Float, f: Fonts, st: WidgetStyle): Result {
        val sh = Sheet(w, h, scale, st)
        card(sh)
        val c = sh.c
        val face = f.label(st)
        if (m.setup != null) { message(sh, m.setup, face, st); return Result(sh.bitmap) }

        val narrow = w < 230f
        val inner = w - PAD * 2
        // A header of two lines when the widget is tall enough, else of one.
        val two = !narrow && h >= 132f
        var bottom = h - PAD + 2f
        val top: Float
        if (narrow) {
            // The streak alone (or how many are done, before there is one); the end time under the ticks.
            val lead = 14f
            if (m.streakActive) {
                flame(c, sh.sx(PAD + 5f), PAD + 6.5f, 12.5f, GOLD)
                c.line(m.streak, sh.sx(PAD + lead), PAD + 11f, tp(12.5f, GOLD, face, 700), sh.startAlign, inner - lead)
            } else {
                c.line(m.title, sh.sx(PAD), PAD + 11f, tp(12.5f, INK, face, 700), sh.startAlign, inner)
            }
            top = 34f
            if (m.until != null && h >= 140f) {
                c.line(m.until, w / 2, h - PAD, tp(10.5f, MUTED, face, 500), maxWidth = inner)
                bottom -= 18f
            }
        } else {
            // Start side: the run of complete days, the thing to keep. End side: the prayer of the
            // moment and when its time ends.
            val endW = if (m.until != null) min(inner * 0.4f, 128f) else 0f
            val startW = inner - endW - (if (endW > 0f) 12f else 0f)
            val y1 = if (two) PAD + 14f else PAD + 12f
            if (m.streakActive) {
                val size = if (two) 16f else 14f
                val lead = size + 3f
                flame(c, sh.sx(PAD + size * 0.42f), y1 - size * 0.36f, size * 0.95f, GOLD)
                c.line(m.streak, sh.sx(PAD + lead), y1, tp(size, GOLD, face, 800), sh.startAlign, startW - lead)
            } else {
                // No run yet: the invitation, or on one line simply how many are done.
                c.line(if (two) m.streak else m.title, sh.sx(PAD), y1, tp(if (two) 14f else 13f, INK, face, 700), sh.startAlign, startW)
            }
            if (two) c.line(m.title, sh.sx(PAD), PAD + 31f, tp(11f, MUTED, face, 500), sh.startAlign, startW)
            if (m.until != null) {
                if (two && m.now != null) {
                    c.line(m.now, sh.sx(w - PAD), y1, tp(13.5f, INK, face, 700), sh.endAlign, endW)
                    c.line(m.until, sh.sx(w - PAD), PAD + 31f, tp(11f, MUTED, face, 500), sh.endAlign, endW)
                } else {
                    c.line(m.until, sh.sx(w - PAD), y1, tp(11.5f, 0xD9F4F1E8.toInt(), face, 600), sh.endAlign, endW)
                }
            }
            top = if (two) 58f else 38f
        }

        val colW = inner / m.cells.size.coerceAtLeast(1)
        val room = bottom - top
        val showTime = colW >= 40f && room >= 66f
        // One group per prayer, centred: name, a small circle, time. The whole column is the button.
        val d = min(colW - (if (colW < 46f) 8f else 16f), room - 12f - 17f - (if (showTime) 16f else 0f)).coerceIn(14f, 26f)
        val groupH = 17f + d + (if (showTime) 16f else 0f)
        val gy = top + max(6f, (room - groupH) / 2f)
        m.cells.forEachIndexed { i, cell ->
            val cx = sh.sx(PAD + colW * (i + 0.5f))
            if (cell.current) {
                val r = RectF(cx - colW / 2 + 2f, gy - 6f, cx + colW / 2 - 2f, gy + groupH + 6f)
                c.drawRoundRect(r, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x12FFFFFF })
                c.drawRoundRect(r, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = 0x66E3C27A })
            }
            // Whole names while they fit (a little smaller if need be); initials only in a narrow widget.
            val name = if (colW < 36f && !st.rtlText) cell.name.take(1) else cell.name
            c.line(name, cx, gy + 10.5f, tp(10.5f, if (cell.current) GOLD else if (cell.state == CellState.LATER) MUTED else INK, face, if (cell.current) 700 else 500), maxWidth = colW - 6f)
            tick(c, cx, gy + 17f + d / 2f, d, cell.state)
            if (showTime) c.line(cell.time, cx, gy + groupH - 1f, tp(10f, if (cell.state == CellState.LATER) MUTED else 0xD9F4F1E8.toInt(), face, 500), maxWidth = colW - 5f)
        }
        return Result(sh.bitmap, zones = m.cells.indices.map { i -> sh.zone(ZONE_CELL + i, PAD + colW * i, top - 4f, PAD + colW * (i + 1), bottom) })
    }

    // ---- 4. Hijri date -------------------------------------------------------------------------

    fun hijri(m: HijriModel, w: Float, h: Float, scale: Float, f: Fonts, st: WidgetStyle): Result {
        val sh = Sheet(w, h, scale, st)
        card(sh)
        val c = sh.c
        val face = f.label(st)
        val tw = w - PAD * 2

        if (h < 110f) {
            // Short: the day number at the start, month and year beside it.
            val day = (h - PAD * 2 - 4f).coerceIn(24f, 46f)
            val dp = tp(day, GOLD, face, 700)
            val mp = tp(14.5f, INK, face, 700)
            val yp = tp(10.5f, MUTED, face, 500)
            val second = m.year + "  ·  " + m.gregorian
            val textW = min(max(mp.measureText(m.month), yp.measureText(second)), tw - dp.measureText(m.day) - 12f)
            val x0 = (w - dp.measureText(m.day) - 12f - textW) / 2f
            c.line(m.day, sh.sx(x0), h / 2 + day * 0.36f, dp, sh.startAlign)
            val tx = x0 + dp.measureText(m.day) + 12f
            c.line(m.month, sh.sx(tx), h / 2 - 1f, mp, sh.startAlign, textW)
            c.line(second, sh.sx(tx), h / 2 + 15f, yp, sh.startAlign, textW)
            return Result(sh.bitmap)
        }

        // Top: the moon at today's phase beside the everyday date.
        val gp = tp(11f, MUTED, face, 500)
        val gw = min(gp.measureText(m.gregorian), tw - 22f)
        val gx = (w - gw - 22f) / 2f
        moon(c, sh.sx(gx + 8f), PAD + 8f, 15f, m.moonDay, st.mirror)
        c.line(m.gregorian, sh.sx(gx + 22f), PAD + 12f, gp, sh.startAlign, tw - 22f)

        val showOccasion = m.occasion != null && h >= 120f
        val top = PAD + 22f
        val bottom = h - PAD - (if (showOccasion) 18f else 0f)
        val day = ((bottom - top) * 0.56f).coerceIn(26f, 62f)
        val total = day * 0.86f + 22f + 16f
        var y = top + max(0f, (bottom - top - total) / 2f)
        c.line(m.day, w / 2, y + day * 0.8f, tp(day, GOLD, face, 700), maxWidth = tw)
        y += day * 0.86f
        c.line(m.month, w / 2, y + 17f, tp(15f, INK, face, 700), maxWidth = tw)
        y += 22f
        c.line(m.year, w / 2, y + 12f, tp(11f, MUTED, face, 500), maxWidth = tw)
        if (showOccasion) c.line(m.occasion!!, w / 2, h - PAD - 2f, tp(10.5f, GOLD, face, 600), maxWidth = tw)
        return Result(sh.bitmap)
    }

    // ---- 5. A Name of Allah --------------------------------------------------------------------

    fun name(m: NameModel, w: Float, h: Float, scale: Float, f: Fonts, st: WidgetStyle): Result {
        val sh = Sheet(w, h, scale, st)
        card(sh)
        val c = sh.c
        val face = f.label(st)
        val tw = w - PAD * 2

        // A faint eight-point star behind the Name.
        c.drawPath(star8(w / 2, h * 0.45f, min(w, h) * 0.4f), Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = 0x24E3C27A })
        c.line(m.counter, w / 2, PAD + 9f, tp(10f, MUTED, face, 600, 0.1f), maxWidth = tw)

        val meaning = m.meaning?.let { text ->
            var l = block(text, tp(12.5f, 0xE6F4F1E8.toInt(), face, 600), tw, st.rtlText, 1.2f)
            if (l.lineCount > 2) l = block(text, tp(10.5f, 0xE6F4F1E8.toInt(), face, 600), tw, st.rtlText, 1.15f)
            l
        }
        // The meaning sits at the bottom; the Name fills what is left, centred on its ink.
        val meaningTop = h - PAD - (meaning?.height?.toFloat() ?: 0f) + 2f
        val top = PAD + 16f
        val bottom = meaningTop - (if (meaning != null) 8f else 2f)
        val arabic = tp(((bottom - top) * 0.62f).coerceIn(18f, 46f), GOLD, f.quran)
        val ink = android.graphics.Rect()
        fun measure() = arabic.getTextBounds(m.arabic, 0, m.arabic.length, ink)
        measure()
        val fit = min((tw - 8f) / ink.width().coerceAtLeast(1), (bottom - top) / ink.height().coerceAtLeast(1))
        if (fit < 1f) { arabic.textSize *= fit; measure() }
        c.line(m.arabic, w / 2, (top + bottom) / 2f - ink.exactCenterY(), arabic)
        meaning?.let { c.block(it, PAD, meaningTop) }
        return Result(sh.bitmap)
    }

    // ---- 6. Tasbih counter ---------------------------------------------------------------------

    fun tasbih(m: TasbihModel, w: Float, h: Float, scale: Float, f: Fonts, st: WidgetStyle): Result {
        val sh = Sheet(w, h, scale, st)
        card(sh)
        val c = sh.c
        val face = f.label(st)
        reset(c, sh.sx(w - PAD - 6f), PAD + 6f, 12f, MUTED)
        val resetZone = sh.zone(ZONE_RESET, w - 44f, 0f, w, min(44f, h * 0.5f))
        val progress = m.count.toFloat() / m.target.coerceAtLeast(1)

        fun dial(cx: Float, cy: Float, d: Float) {
            val stroke = (d * 0.07f).coerceIn(3.5f, 7f)
            val r = RectF(cx - d / 2 + stroke / 2, cy - d / 2 + stroke / 2, cx + d / 2 - stroke / 2, cy + d / 2 - stroke / 2)
            c.drawOval(r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; color = TRACK })
            if (progress > 0f) c.drawArc(r, -90f, 360f * progress.coerceAtMost(1f), false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; color = GOLD; strokeCap = Paint.Cap.ROUND })
            c.line(m.countText, cx, cy + d * 0.1f, tp(d * 0.36f, INK, face, 700), maxWidth = d * 0.72f)
            c.line("/ ${m.targetText}", cx, cy + d * 0.29f, tp((d * 0.12f).coerceAtLeast(8f), MUTED, face, 600))
        }

        if (w >= h * 1.7f) {
            // Wide: the dial at the start, the phrase beside it.
            val d = (h - (if (h < 80f) 16f else PAD * 2)).coerceAtMost(120f)
            dial(sh.sx(PAD + d / 2), h / 2, d)
            val x0 = PAD + d + 14f
            val tw = w - x0 - PAD - 16f
            val cx = sh.sx(x0 + tw / 2)
            if (tw < 110f) {
                c.line(m.arabic, cx, h / 2 + 7f, tp(19f, GOLD, f.amiri), maxWidth = tw - 4f)
            } else if (h >= 110f) {
                c.line(m.arabic, cx, h / 2 - 8f, tp(24f, GOLD, f.amiri), maxWidth = tw)
                c.line(m.transliteration, cx, h / 2 + 14f, tp(12f, INK, f.latin, 600), maxWidth = tw)
                c.line(m.today, cx, h / 2 + 31f, tp(10.5f, MUTED, face, 500), maxWidth = tw)
            } else {
                c.line(m.arabic, cx, h / 2 + 1f, tp(20f, GOLD, f.amiri), maxWidth = tw)
                c.line(m.transliteration + "  ·  " + m.today, cx, h / 2 + 18f, tp(10.5f, MUTED, face, 500), maxWidth = tw)
            }
            return Result(sh.bitmap, zones = listOf(resetZone))
        }
        val showToday = h >= 130f
        c.line(m.arabic, w / 2, PAD + 17f, tp(18f, GOLD, f.amiri), maxWidth = w - PAD * 2 - 30f)
        val top = PAD + 26f
        val bottom = h - PAD - (if (showToday) 15f else 0f)
        val d = min(w - PAD * 2, bottom - top).coerceIn(40f, 130f)
        dial(w / 2, (top + bottom) / 2f, d)
        if (showToday) c.line(m.today, w / 2, h - PAD + 1f, tp(10.5f, MUTED, face, 500), maxWidth = w - PAD * 2)
        return Result(sh.bitmap, zones = listOf(resetZone))
    }

    // ---- 9. Qibla ------------------------------------------------------------------------------

    /**
     * A dial with north at the top and the Kaaba where the Qibla lies. A widget cannot follow the
     * phone as it turns, so this one is a map of the direction; the live compass is a tap away.
     */
    fun qibla(m: QiblaModel, w: Float, h: Float, scale: Float, f: Fonts, st: WidgetStyle): Result {
        val sh = Sheet(w, h, scale, st)
        card(sh)
        val c = sh.c
        val face = f.label(st)
        m.setup?.let { message(sh, it, face, st); return Result(sh.bitmap) }
        val headline = m.angle + "  " + m.direction
        val tracking = if (st.rtlText) 0f else 0.1f

        if (w >= h * 1.7f) {
            // Wide: the dial at the start, the figures beside it.
            val d = (h - (if (h < 80f) 16f else PAD * 2)).coerceAtMost(124f)
            qiblaDial(c, sh.sx(PAD + d / 2), h / 2, d, m, face)
            val x0 = PAD + d + 14f
            val tw = w - x0 - PAD
            val x = sh.sx(x0)
            if (h >= 110f) {
                c.line(m.title, x, h / 2 - 25f, tp(10f, MUTED, face, 600, tracking), sh.startAlign, tw)
                c.line(headline, x, h / 2 + 1f, tp(21f, INK, face, 700), sh.startAlign, tw)
                c.line(m.distance, x, h / 2 + 20f, tp(11.5f, GOLD, face, 600), sh.startAlign, tw)
                m.place?.let { c.line(it, x, h / 2 + 36f, tp(10.5f, MUTED, face, 500), sh.startAlign, tw) }
            } else {
                c.line(headline, x, h / 2 + 1f, tp(16f, INK, face, 700), sh.startAlign, tw)
                c.line(m.distance, x, h / 2 + 17f, tp(10.5f, MUTED, face, 500), sh.startAlign, tw)
            }
            return Result(sh.bitmap)
        }
        val roomy = h >= 130f
        c.line(m.title, w / 2, PAD + 9f, tp(10f, MUTED, face, 600, tracking), maxWidth = w - PAD * 2)
        val top = PAD + 15f
        val bottom = h - PAD - (if (roomy) 33f else 17f)
        qiblaDial(c, w / 2, (top + bottom) / 2f, min(w - PAD * 2, bottom - top).coerceIn(36f, 150f), m, face)
        if (roomy) {
            c.line(headline, w / 2, h - PAD - 13f, tp(13.5f, INK, face, 700), maxWidth = w - PAD * 2)
            c.line(m.distance, w / 2, h - PAD + 1f, tp(10.5f, MUTED, face, 500), maxWidth = w - PAD * 2)
        } else {
            c.line(headline, w / 2, h - PAD + 1f, tp(12f, INK, face, 700), maxWidth = w - PAD * 2)
        }
        return Result(sh.bitmap)
    }

    private fun qiblaDial(c: Canvas, cx: Float, cy: Float, d: Float, m: QiblaModel, face: Typeface?) {
        val r = d / 2f
        val red = 0xFFE5625A.toInt()
        fun stroke(width: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = width; this.color = color; strokeCap = Paint.Cap.ROUND }
        fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawCircle(cx, cy, r - 1f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(cx, cy, r, 0x24E3C27A, 0x05E3C27A, Shader.TileMode.CLAMP) })
        c.drawCircle(cx, cy, r - 1f, stroke((d * 0.016f).coerceIn(1.2f, 2f), GOLD))
        for (deg in 0 until 360 step 15) {
            val main = deg % 90 == 0
            c.save()
            c.rotate(deg.toFloat(), cx, cy)
            c.drawLine(cx, cy - r + 4f, cx, cy - r + 4f + r * (if (main) 0.13f else 0.07f), stroke(if (main) 1.5f else 1f, if (deg == 0) red else if (main) INK else 0x66FFFFFF))
            c.restore()
        }
        // North is named, unless the Kaaba itself lies there and would cover the letter.
        val off = ((m.bearing % 360f) + 360f) % 360f
        if (d >= 64f && off in 28f..332f) {
            val p = tp((r * 0.2f).coerceIn(7.5f, 12f), red, face, 700)
            c.line(m.north, cx, cy - r * 0.66f - (p.fontMetrics.ascent + p.fontMetrics.descent) / 2f, p)
        }
        c.save()
        c.rotate(m.bearing, cx, cy)
        c.drawPath(Path().apply { moveTo(cx, cy - r * 0.36f); lineTo(cx - r * 0.055f, cy - r * 0.05f); lineTo(cx + r * 0.055f, cy - r * 0.05f); close() }, fill(GOLD))
        c.drawCircle(cx, cy - r + 1f, (r * 0.05f).coerceAtLeast(2f), fill(GOLD))
        c.restore()
        val a = Math.toRadians(m.bearing.toDouble())
        val kx = cx + r * 0.56f * sin(a).toFloat()
        val ky = cy - r * 0.56f * cos(a).toFloat()
        val br = r * 0.23f
        c.drawCircle(kx, ky, br * 1.7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(kx, ky, br * 1.7f, 0x55E3C27A, 0x00E3C27A, Shader.TileMode.CLAMP) })
        c.drawCircle(kx, ky, br, fill(0xFF11211B.toInt()))
        c.drawCircle(kx, ky, br, fill(0x29E3C27A))
        c.drawCircle(kx, ky, br, stroke((br * 0.09f).coerceAtLeast(1f), GOLD))
        kaaba(c, kx, ky, br * 1.36f)
        c.drawCircle(cx, cy, r * 0.085f, fill(0xFF0A1512.toInt()))
        c.drawCircle(cx, cy, r * 0.055f, fill(GOLD))
    }

    /** The Kaaba as a small cube seen from a corner: the black cloth, its gold band and the door. [s] is its height. */
    private fun kaaba(c: Canvas, ox: Float, oy: Float, s: Float) {
        fun quad(color: Int, vararg p: Float) = c.drawPath(
            Path().apply { moveTo(ox + p[0] * s, oy + p[1] * s); for (i in 2 until p.size step 2) lineTo(ox + p[i] * s, oy + p[i + 1] * s); close() },
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color },
        )
        val h = 0.56f
        quad(0xFF3B352B.toInt(), 0f, -0.50f, 0.44f, -0.28f, 0f, -0.06f, -0.44f, -0.28f)
        quad(0xFF1C1812.toInt(), -0.44f, -0.28f, 0f, -0.06f, 0f, -0.06f + h, -0.44f, -0.28f + h)
        quad(0xFF0B0907.toInt(), 0f, -0.06f, 0.44f, -0.28f, 0.44f, -0.28f + h, 0f, -0.06f + h)
        // The band of the cloth, a little darker on the shaded wall.
        quad(GOLD, -0.44f, -0.28f + h * 0.20f, 0f, -0.06f + h * 0.20f, 0f, -0.06f + h * 0.34f, -0.44f, -0.28f + h * 0.34f)
        quad(0xC7E3C27A.toInt(), 0f, -0.06f + h * 0.20f, 0.44f, -0.28f + h * 0.20f, 0.44f, -0.28f + h * 0.34f, 0f, -0.06f + h * 0.34f)
        // The door.
        val x0 = 0.44f * 0.32f
        val x1 = 0.44f * 0.62f
        val y0 = -0.06f - 0.22f * 0.32f
        val y1 = -0.06f - 0.22f * 0.62f
        quad(0xEBE3C27A.toInt(), x0, y0 + h * 0.52f, x1, y1 + h * 0.52f, x1, y1 + h, x0, y0 + h)
        c.drawPath(
            Path().apply {
                moveTo(ox, oy - 0.50f * s); lineTo(ox + 0.44f * s, oy - 0.28f * s); lineTo(ox + 0.44f * s, oy + (-0.28f + h) * s)
                lineTo(ox, oy + (-0.06f + h) * s); lineTo(ox - 0.44f * s, oy + (-0.28f + h) * s); lineTo(ox - 0.44f * s, oy - 0.28f * s); close()
            },
            Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (s * 0.04f).coerceAtLeast(0.6f); color = 0xBFE3C27A.toInt(); strokeJoin = Paint.Join.ROUND },
        )
    }

    // ---- 7. The day at a glance ----------------------------------------------------------------

    fun overview(m: OverviewModel, w: Float, h: Float, scale: Float, f: Fonts, st: WidgetStyle): Result {
        val sh = Sheet(w, h, scale, st)
        card(sh)
        val c = sh.c
        val face = f.label(st)
        val strip = overviewStrip(h)
        val bodyBottom = if (strip) h - PAD - 26f else h - PAD
        val leftW = overviewSide(w)
        val hair = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1FFFFFFF; strokeWidth = 1f }

        // Start side: the ongoing prayer.
        var chrono: Chrono? = null
        if (m.prayer.setup != null) {
            val l = block(m.prayer.setup, tp(11.5f, MUTED, face, 500), leftW, st.rtlText, align = Layout.Alignment.ALIGN_NORMAL)
            c.block(l, if (st.mirror) w - PAD - leftW else PAD, PAD)
        } else {
            // Label, name, countdown, and the prayer's hours when there is room for a fourth line.
            val hours = bodyBottom - PAD >= 72f
            val bh = if (hours) 72f else 54f
            val y = max(6f, (bodyBottom + PAD - bh) / 2f)
            c.line(m.prayer.label, sh.sx(PAD), y + 10f, tp(10f, GOLD, face, 700, if (st.rtlText) 0f else 0.16f), sh.startAlign, leftW)
            c.line(m.prayer.name, sh.sx(PAD), y + 34f, tp(20f, INK, face, 700), sh.startAlign, leftW)
            chrono = countdown(sh, sh.chrono(Side.START, PAD, y + 38f, 13f, leftW), m.prayer.countdown, face)
            if (hours) c.line(m.prayer.range, sh.sx(PAD), y + 70f, tp(10f, MUTED, face, 500), sh.startAlign, leftW)
        }
        val divX = sh.sx(PAD + leftW + 10f)
        c.drawLine(divX, PAD + 2f, divX, bodyBottom - 2f, hair)

        // End side: today's reminder, whole or not at all.
        val rx = PAD + leftW + 22f
        val rw = w - rx - PAD
        val left = if (st.mirror) PAD else rx
        val ref = m.reference?.let { tp(10f, GOLD, face, 600) }
        val refH = if (ref != null) 16f else 0f
        val avail = bodyBottom - PAD - refH
        var body: StaticLayout? = null
        if (m.text != null) {
            for (k in floatArrayOf(1.15f, 1f, 0.92f, 0.85f)) {
                val l = block(m.text, tp(13f * k * m.textFont.sizeAdj, 0xF0F4F1E8.toInt(), f.quote(m.textFont) ?: f.latin, 480), rw, m.textRtl, spacing(m.textFont, m.textRtl))
                if (l.height <= avail) { body = l; break }
            }
        }
        val shown = body ?: note(m.tapToRead, face, st, rw, avail)
        val y = PAD + max(0f, (avail - shown.height) / 2f)
        c.block(shown, left, y)
        if (ref != null) c.line(m.reference.orEmpty(), left + rw / 2, bodyBottom - 3f, ref, maxWidth = rw)

        if (strip) {
            val cy = h - PAD - 7f
            c.drawLine(PAD, h - PAD - 20f, w - PAD, h - PAD - 20f, hair)
            m.cells.forEachIndexed { i, cell -> tick(c, sh.sx(PAD + 6f + i * 17f), cy, 12f, cell.state, small = true) }
            val tally = tp(10.5f, MUTED, face, 600)
            var used = PAD + m.cells.size * 17f + 4f
            c.line(m.tally, sh.sx(used), cy + 4f, tally, sh.startAlign)
            used += tally.measureText(m.tally)
            if (m.streak != null) {
                // The run of complete days, as a small flame and its number.
                val run = tp(10.5f, GOLD, face, 700)
                flame(c, sh.sx(used + 13f), cy, 10.5f, GOLD)
                c.line(m.streak, sh.sx(used + 20f), cy + 4f, run, sh.startAlign)
                used += 20f + run.measureText(m.streak)
            }
            c.line(m.hijri, sh.sx(w - PAD), cy + 4f, tp(10.5f, MUTED, face, 500), sh.endAlign, w - PAD - used - 12f)
        }
        val zones = buildList {
            add(sh.zone(ZONE_PRAYER, 0f, 0f, PAD + leftW + 10f, bodyBottom))
            if (strip) add(sh.zone(ZONE_PRAYER, 0f, h - PAD - 20f, w, h))
        }
        return Result(sh.bitmap, chrono, zones)
    }

    /** Width of the prayer side of [overview], dp (without the card padding). */
    fun overviewSide(w: Float) = (w * 0.34f).coerceIn(96f, 150f)

    /** Whether [overview] has room for the strip of ticks and the Hijri date along the bottom. */
    fun overviewStrip(h: Float) = h >= 132f

    const val PADDING = PAD

    // ---- Shared pieces -------------------------------------------------------------------------

    /** The widget card: deep green-black glass, a warm glow at the top start, a light rim. */
    private fun card(sh: Sheet) {
        val r = sh.radius
        val rect = RectF(0f, 0f, sh.w, sh.h)
        sh.c.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, sh.h, 0xFF14261F.toInt(), 0xFF0A1512.toInt(), Shader.TileMode.CLAMP) })
        val glow = max(sh.w, sh.h) * 0.85f
        sh.c.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(sh.sx(0f), 0f, glow, 0x26E3C27A, 0x00E3C27A, Shader.TileMode.CLAMP) })
        sh.c.drawRoundRect(RectF(0.5f, 0.5f, sh.w - 0.5f, sh.h - 0.5f), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1f
            shader = LinearGradient(0f, 0f, 0f, sh.h, 0x40FFFFFF, 0x0FFFFFFF, Shader.TileMode.CLAMP)
        })
    }

    private fun message(sh: Sheet, text: String, face: Typeface?, st: WidgetStyle) {
        val l = note(text, face, st, sh.w - PAD * 2, sh.h - PAD * 2)
        sh.c.block(l, PAD, (sh.h - l.height) / 2f)
    }

    /** A short notice (never scripture): the largest size that fits, cut with an ellipsis only if none does. */
    private fun note(text: String, face: Typeface?, st: WidgetStyle, width: Float, height: Float, shadow: Boolean = false): StaticLayout {
        var last: StaticLayout? = null
        for (size in floatArrayOf(12.5f, 11.5f, 10.5f, 9.5f)) {
            val l = block(text, tp(size, MUTED, face, 500, shadow = shadow), width, st.rtlText)
            if (l.height <= height) return l
            last = l
        }
        val lines = last?.let { (height / (it.height.toFloat() / it.lineCount.coerceAtLeast(1))).toInt() }?.coerceAtLeast(1) ?: 1
        return StaticLayout.Builder.obtain(text, 0, text.length, tp(9.5f, MUTED, face, 500, shadow = shadow), width.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(if (st.rtlText) TextDirectionHeuristics.ANYRTL_LTR else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, 1.2f)
            .setIncludePad(false)
            .setMaxLines(lines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
    }

    private fun tp(size: Float, color: Int, face: Typeface?, weight: Int? = null, tracking: Float = 0f, shadow: Boolean = false) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            this.color = color; textSize = size; typeface = face
            // Manrope is a variable font whose default is very light; static fonts ignore this.
            if (weight != null) { fontVariationSettings = "'wght' $weight"; fontFeatureSettings = "tnum" }
            letterSpacing = tracking
            if (shadow) setShadowLayer(size * 0.24f, 0f, size * 0.07f, 0xD9000000.toInt())
        }

    /** One line, shrunk to [maxWidth] if needed (labels and names only: never scripture). */
    private fun Canvas.line(text: String, x: Float, baseline: Float, p: TextPaint, align: Paint.Align = Paint.Align.CENTER, maxWidth: Float = Float.MAX_VALUE) {
        val width = p.measureText(text)
        if (width > maxWidth && maxWidth > 0f) p.textSize *= maxWidth / width
        p.textAlign = align
        drawText(text, x, baseline, p)
    }

    private fun block(text: String, p: TextPaint, width: Float, rtl: Boolean, spacing: Float = 1.2f, align: Layout.Alignment = Layout.Alignment.ALIGN_CENTER): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, width.toInt().coerceAtLeast(1))
            .setAlignment(align)
            .setTextDirection(if (rtl) TextDirectionHeuristics.ANYRTL_LTR else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, spacing)
            .setIncludePad(false)
            .build()

    private fun Canvas.block(l: StaticLayout, left: Float, top: Float) { save(); translate(left, top); l.draw(this); restore() }

    /** Progress ring with the prayer's sky icon inside. */
    private fun ring(c: Canvas, cx: Float, cy: Float, d: Float, progress: Float, icon: SkyIcon) {
        val stroke = (d * 0.075f).coerceIn(2.5f, 4f)
        val r = RectF(cx - d / 2 + stroke / 2, cy - d / 2 + stroke / 2, cx + d / 2 - stroke / 2, cy + d / 2 - stroke / 2)
        c.drawOval(r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; color = TRACK })
        val p = progress.coerceIn(0f, 1f)
        if (p > 0f) c.drawArc(r, -90f, 360f * p, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; color = GOLD; strokeCap = Paint.Cap.ROUND })
        PrayerPanelRenderer.drawIcon(c, icon, cx, cy, d * 0.6f)
    }

    /** A prayer's circle: gold with a tick when prayed, an open ring when its time has come, faint when later. */
    private fun tick(c: Canvas, cx: Float, cy: Float, d: Float, state: CellState, small: Boolean = false) {
        when (state) {
            CellState.PRAYED -> {
                c.drawCircle(cx, cy, d / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD })
                val k = d
                val path = Path().apply { moveTo(cx - 0.24f * k, cy + 0.02f * k); lineTo(cx - 0.06f * k, cy + 0.19f * k); lineTo(cx + 0.25f * k, cy - 0.17f * k) }
                c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (d * 0.1f).coerceIn(1.3f, 3f); color = 0xFF14261F.toInt(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND })
            }
            CellState.OPEN -> c.drawCircle(cx, cy, d / 2 - 1f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = if (small) 1.4f else 2f; color = 0xB3F4F1E8.toInt() })
            CellState.LATER -> c.drawCircle(cx, cy, d / 2 - 1f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = if (small) 1.2f else 1.5f; color = 0x40FFFFFF })
        }
    }

    /** The moon on day [day] of the lunar month (1 new … 15 full … 29 thin again). */
    private fun moon(c: Canvas, cx: Float, cy: Float, d: Float, day: Int, mirror: Boolean) {
        val r = d / 2
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF })
        val p = ((day - 1).coerceIn(0, 29) / 29.53f)
        val k = cos(2 * PI * p).toFloat() // 1 at new moon, −1 at full
        val waxing = p < 0.5f
        val litRight = waxing != mirror
        val half = Path().apply { addArc(RectF(cx - r, cy - r, cx + r, cy + r), if (litRight) -90f else 90f, 180f); close() }
        val ellipse = Path().apply { addOval(RectF(cx - r * kotlin.math.abs(k), cy - r, cx + r * kotlin.math.abs(k), cy + r), Path.Direction.CW) }
        val lit = Path().apply { op(half, ellipse, if (k > 0) Path.Op.DIFFERENCE else Path.Op.UNION) }
        c.drawPath(lit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK })
    }

    private fun heart(c: Canvas, cx: Float, cy: Float, size: Float, color: Int, filled: Boolean, shadow: Boolean) {
        val s = size / 2
        val path = Path().apply {
            moveTo(cx, cy + s * 0.85f)
            cubicTo(cx - s * 1.55f, cy - s * 0.1f, cx - s * 0.7f, cy - s * 1.3f, cx, cy - s * 0.45f)
            cubicTo(cx + s * 0.7f, cy - s * 1.3f, cx + s * 1.55f, cy - s * 0.1f, cx, cy + s * 0.85f)
            close()
        }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; strokeJoin = Paint.Join.ROUND
            if (filled) style = Paint.Style.FILL_AND_STROKE else { style = Paint.Style.STROKE }
            strokeWidth = 1.5f
            if (shadow) setShadowLayer(3f, 0f, 1f, 0xD9000000.toInt())
        })
    }

    /** Two-thirds of a circle with an arrowhead: "another one". */
    private fun refresh(c: Canvas, cx: Float, cy: Float, size: Float, color: Int, shadow: Boolean) {
        val r = size * 0.42f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; style = Paint.Style.STROKE; strokeWidth = 1.6f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            if (shadow) setShadowLayer(3f, 0f, 1f, 0xD9000000.toInt())
        }
        c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 20f, 285f, false, p)
        val a = Math.toRadians(305.0)
        val ex = cx + r * cos(a).toFloat(); val ey = cy + r * sin(a).toFloat()
        val head = Path().apply { moveTo(ex - r * 0.5f, ey - r * 0.42f); lineTo(ex + r * 0.12f, ey + r * 0.1f); lineTo(ex + r * 0.5f, ey - r * 0.62f) }
        c.drawPath(head, p)
    }

    /** Circular arrow pointing back: start the count again. */
    private fun reset(c: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val r = size * 0.42f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 1.5f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -130f, 290f, false, p)
        val a = Math.toRadians(-130.0)
        val ex = cx + r * cos(a).toFloat(); val ey = cy + r * sin(a).toFloat()
        val head = Path().apply { moveTo(ex - r * 0.1f, ey - r * 0.75f); lineTo(ex - r * 0.05f, ey + r * 0.05f); lineTo(ex + r * 0.75f, ey - r * 0.05f) }
        c.drawPath(head, p)
    }

    private fun flame(c: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val s = size / 2
        val path = Path().apply {
            moveTo(cx + s * 0.1f, cy - s)
            cubicTo(cx + s * 0.2f, cy - s * 0.3f, cx + s * 0.9f, cy - s * 0.1f, cx + s * 0.75f, cy + s * 0.45f)
            cubicTo(cx + s * 0.6f, cy + s * 1.05f, cx - s * 0.6f, cy + s * 1.05f, cx - s * 0.75f, cy + s * 0.45f)
            cubicTo(cx - s * 0.9f, cy - s * 0.05f, cx - s * 0.35f, cy - s * 0.2f, cx - s * 0.3f, cy - s * 0.55f)
            cubicTo(cx - s * 0.1f, cy - s * 0.3f, cx + s * 0.05f, cy - s * 0.5f, cx + s * 0.1f, cy - s)
            close()
        }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun star8(cx: Float, cy: Float, r: Float): Path = Path().apply {
        for (k in 0 until 16) {
            val rr = if (k % 2 == 0) r else r * 0.765f
            val a = -PI / 2 + k * PI / 8
            val x = cx + (rr * cos(a)).toFloat(); val y = cy + (rr * sin(a)).toFloat()
            if (k == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}
