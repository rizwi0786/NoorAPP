package app.noor.platform.nightclock

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import app.noor.R
import app.noor.domain.model.NightDialStyle
import app.noor.platform.wallpaper.NightClock
import app.noor.ui.util.rememberSweepClock
import app.noor.ui.util.secondsOfMinute
import kotlin.math.cos
import kotlin.math.sin

/*
 * The Night Clock's analog dials. All four share the hands' timing, the gold arc of the current
 * prayer period on a 12-hour ring, and the text in the middle (the Name of Allah for this hour, or
 * the current prayer when the Names are switched off). They differ in the art around it:
 *
 *  ISLAMIC   "الله" in Ruqʿah calligraphy, a twelve-fold rosette, eight-pointed-star hour marks
 *  KHATAM    the eight points of a star (two squares) showing from behind the dial, diamond hour marks
 *  NUMERALS  a classic dial: all twelve numbers in the user's digits and a minute track
 *  MINIMAL   twelve slim batons and nothing else: the fewest lit pixels
 *
 * Every shape here is original geometry drawn from first principles (circles, {n/k} stars).
 */

private class DialFonts(val ruqaa: Typeface?, val latin: Typeface?, val amiri: Typeface?, val urdu: Typeface?)

/** Geometry and colours of one dial: [outer] is the art's radius, [r] the radius the hands and marks use. */
private class Dial(val c: Offset, val outer: Float, val r: Float, val palette: NightPalette, val a: Float) {
    /** Stroke unit: 1/160 of the art's radius. */
    val s = outer / 160f
    fun accent(alpha: Float) = palette.accent.copy(alpha = alpha * a)
    fun ink(alpha: Float) = palette.ink.copy(alpha = alpha * a)
}

private fun DrawScope.dial(style: NightDialStyle, palette: NightPalette, a: Float): Dial {
    val outer = size.minDimension / 2f * 0.97f
    // KHATAM keeps the outer fifth for the points of its star, which show from behind the dial.
    return Dial(center, outer, if (style == NightDialStyle.KHATAM) outer * 0.8f else outer, palette, a)
}

/** @param live false for a still preview: hands stand at the model's minute and there is no seconds hand. */
@Composable
internal fun NightDial(m: NightClock, modifier: Modifier, a: Float, style: NightDialStyle = m.dialStyle, live: Boolean = true) {
    val context = LocalContext.current
    val palette = LocalNight.current
    val fonts = remember {
        fun font(id: Int) = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull()
        DialFonts(font(R.font.aref_ruqaa), font(R.font.manrope), font(R.font.amiri_quran), font(R.font.noto_nastaliq_urdu))
    }
    Box(modifier) {
        // The dial art is drawn into its own cached layer; only the hands Canvas below redraws per frame.
        Canvas(Modifier.fillMaxSize().graphicsLayer { }) {
            val d = dial(style, palette, a)
            when (style) {
                NightDialStyle.ISLAMIC -> islamicArt(d, m, fonts)
                NightDialStyle.KHATAM -> khatamArt(d, m, fonts)
                NightDialStyle.NUMERALS -> numeralsArt(d, m, fonts)
                NightDialStyle.MINIMAL -> minimalArt(d, m)
            }
            centreText(d, m, fonts, calligraphy = style == NightDialStyle.ISLAMIC)
        }
        val sweeping = live && m.secondsHand
        val sweep = rememberSweepClock(sweeping, maxFps = 30)
        Canvas(Modifier.fillMaxSize()) {
            val d = dial(style, palette, a)
            val c = d.c
            val r = d.r
            // With the seconds hand, hour and minute hands also glide (time read on every frame).
            val t = if (sweeping) java.time.LocalTime.now() else null
            val hour = t?.hour ?: m.hour
            val minute = (t?.minute ?: m.minute) + (t?.let { (it.second + it.nano / 1e9f) / 60f } ?: 0f)
            val hourAngle = ((hour % 12) + minute / 60f) * 30f
            val ornate = style == NightDialStyle.ISLAMIC || style == NightDialStyle.KHATAM
            if (ornate) {
                rotate(hourAngle, c) { hand(c, r, length = 0.5f, width = 0.05f, diamond = true, color = d.ink(0.92f), s = d.s) }
                rotate(minute * 6f, c) { hand(c, r, length = 0.83f, width = 0.032f, diamond = false, color = d.accent(0.95f), s = d.s) }
            } else {
                val slim = style == NightDialStyle.MINIMAL
                rotate(hourAngle, c) { baton(c, r, length = 0.5f, width = (if (slim) 3.8f else 5.2f) * d.s, color = d.ink(0.92f)) }
                rotate(minute * 6f, c) { baton(c, r, length = if (slim) 0.86f else 0.8f, width = (if (slim) 2.4f else 3.2f) * d.s, color = d.accent(0.95f)) }
            }
            if (sweeping) {
                val sec = secondsOfMinute(sweep.value)
                rotate(sec * 6f, c) {
                    val colour = palette.seconds.copy(alpha = 0.9f * a)
                    drawLine(Color.Black, Offset(c.x, c.y + r * 0.2f), Offset(c.x, c.y - r * 0.88f), 4f * d.s, StrokeCap.Round)
                    drawLine(colour, Offset(c.x, c.y + r * 0.2f), Offset(c.x, c.y - r * 0.88f), 1.6f * d.s, StrokeCap.Round)
                    drawCircle(colour, r * 0.03f, Offset(c.x, c.y + r * 0.17f))
                }
            }
            if (ornate) drawPath(star8(c.x, c.y, r * 0.05f), d.accent(1f)) else drawCircle(d.accent(1f), r * 0.036f, c)
            drawCircle(Color.Black, r * 0.017f, c)
        }
    }
}

// ───────────────────────── dial art ─────────────────────────

private fun DrawScope.islamicArt(d: Dial, m: NightClock, f: DialFonts) {
    val c = d.c
    val r = d.r
    val s = d.s
    // Faint halo and the two bezel rings.
    drawCircle(Brush.radialGradient(listOf(d.accent(0.07f), Color.Transparent), c, r), r, c)
    drawCircle(d.accent(0.6f), r, c, style = Stroke(1.4f * s))
    drawCircle(d.accent(0.22f), r * 0.895f, c, style = Stroke(0.8f * s))
    prayerArc(d, m, radius = r * 0.947f, width = r * 0.06f, alpha = 0.3f)
    // Minute dots.
    for (i in 0 until 60) if (i % 5 != 0) drawCircle(d.ink(0.3f), 0.9f * s, polar(c, r * 0.947f, i * 6f))
    // Hour marks: numerals at the quarters, eight-pointed stars between.
    val numerals = paint(d.accent(0.9f), r * 0.13f, f.latin)
    for (h in 0 until 12) {
        val pos = polar(c, r * 0.79f, h * 30f)
        if (h % 3 == 0) text(m.dialNumerals.getOrNull(h).orEmpty(), pos, numerals)
        else drawPath(star8(pos.x, pos.y, r * 0.034f), d.accent(0.7f), style = Stroke(1.1f * s))
    }
    // Girih-style rosette: a {12/5} star inside a circle, very faint.
    val rr = r * 0.6f
    drawCircle(d.accent(0.09f), rr, c, style = Stroke(0.7f * s))
    for (i in 0 until 12) drawLine(d.accent(0.12f), polar(c, rr, i * 30f), polar(c, rr, (i + 5) * 30f), strokeWidth = 0.7f * s)
}

private fun DrawScope.khatamArt(d: Dial, m: NightClock, f: DialFonts) {
    val c = d.c
    val r = d.r
    val s = d.s
    // An eight-pointed star (khatam, two overlapping squares) behind the dial: only its eight points
    // show, each with a dot.
    clipPath(Path().apply { addOval(Rect(c, r)) }, ClipOp.Difference) {
        drawPath(star8(c.x, c.y, d.outer), d.accent(0.62f), style = Stroke(1.4f * s))
    }
    for (k in 0 until 8) drawCircle(d.accent(0.6f), 1.8f * s, polar(c, d.outer * 0.9f, k * 45f))
    drawCircle(Brush.radialGradient(listOf(d.accent(0.07f), Color.Transparent), c, r), r, c)
    // The dial ring, with a second faint ring inside it.
    drawCircle(d.accent(0.6f), r, c, style = Stroke(1.4f * s))
    drawCircle(d.accent(0.18f), r * 0.88f, c, style = Stroke(0.8f * s))
    prayerArc(d, m, radius = r * 0.94f, width = r * 0.07f, alpha = 0.3f)
    // Hour marks: numerals at the quarters, diamonds between.
    val numerals = paint(d.accent(0.9f), r * 0.15f, f.latin)
    for (h in 0 until 12) {
        if (h % 3 == 0) {
            text(m.dialNumerals.getOrNull(h).orEmpty(), polar(c, r * 0.74f, h * 30f), numerals)
        } else rotate(h * 30f, c) {
            val y = c.y - r * 0.76f
            val half = r * 0.024f
            val lozenge = Path().apply { moveTo(c.x, y - half * 2.1f); lineTo(c.x + half, y); lineTo(c.x, y + half * 2.1f); lineTo(c.x - half, y); close() }
            drawPath(lozenge, d.accent(0.7f))
        }
    }
    // An {8/3} star, very faint, echoing the frame.
    val rr = r * 0.6f
    for (i in 0 until 8) drawLine(d.accent(0.13f), polar(c, rr, i * 45f), polar(c, rr, (i + 3) * 45f), strokeWidth = 0.7f * s)
}

private fun DrawScope.numeralsArt(d: Dial, m: NightClock, f: DialFonts) {
    val c = d.c
    val r = d.r
    val s = d.s
    drawCircle(d.accent(0.55f), r, c, style = Stroke(1.2f * s))
    prayerArc(d, m, radius = r * 0.945f, width = r * 0.06f, alpha = 0.28f)
    // Minute track: a tick a minute, longer and brighter every five.
    for (i in 0 until 60) {
        val five = i % 5 == 0
        drawLine(
            d.ink(if (five) 0.7f else 0.3f), polar(c, r * (if (five) 0.895f else 0.925f), i * 6f), polar(c, r * 0.968f, i * 6f),
            strokeWidth = (if (five) 1.5f else 0.8f) * s,
        )
    }
    val numerals = paint(d.accent(0.92f), r * 0.135f, f.latin)
    for (h in 0 until 12) text(m.dialNumerals.getOrNull(h).orEmpty(), polar(c, r * 0.765f, h * 30f), numerals)
}

private fun DrawScope.minimalArt(d: Dial, m: NightClock) {
    val c = d.c
    val r = d.r
    prayerArc(d, m, radius = r * 0.985f, width = r * 0.022f, alpha = 0.5f)
    for (h in 0 until 12) {
        val quarter = h % 3 == 0
        drawLine(
            d.ink(if (quarter) 0.85f else 0.42f), polar(c, r * (if (quarter) 0.76f else 0.84f), h * 30f), polar(c, r * 0.93f, h * 30f),
            strokeWidth = (if (quarter) 2.6f else 1.5f) * d.s, cap = StrokeCap.Round,
        )
    }
}

/** The ongoing prayer period as an arc on the 12-hour ring. */
private fun DrawScope.prayerArc(d: Dial, m: NightClock, radius: Float, width: Float, alpha: Float) {
    val startMinute = m.windowStartMinute ?: return
    val minutes = m.windowMinutes ?: return
    if (minutes <= 0) return
    val start = (startMinute % 720) / 720f * 360f - 90f
    val sweep = minutes / 720f * 360f
    drawArc(d.accent(alpha), start, sweep, false, Offset(d.c.x - radius, d.c.y - radius), Size(radius * 2, radius * 2), style = Stroke(width, cap = StrokeCap.Butt))
}

/**
 * The words in the middle. With [calligraphy] (the Islamic dial) "الله" stands above the centre and
 * the Name of Allah for this hour below it; on the other dials the Name is above the centre and its
 * transliteration below, each time with its meaning last. With the Names switched off, the current prayer and its countdown instead.
 */
private fun DrawScope.centreText(d: Dial, m: NightClock, f: DialFonts, calligraphy: Boolean) = drawIntoCanvas { cv ->
    val canvas = cv.nativeCanvas
    val c = d.c
    val r = d.r
    if (calligraphy) canvas.drawText("الله", c.x, c.y - r * 0.27f, paint(d.accent(0.92f), r * 0.27f, f.ruqaa ?: Typeface.SERIF))
    val n = m.name
    if (n != null) {
        // Long names (e.g. Dhul-Jalali wal-Ikram) shrink to fit inside the dial.
        val arabic = paint(d.accent(0.95f), r * (if (calligraphy) 0.17f else 0.2f), f.amiri ?: Typeface.SERIF).fit(n.arabic, r * 0.95f)
        val latinName = n.transliteration.uppercase()
        val latin = paint(d.ink(0.62f), r * 0.056f, f.latin, bold = true, spacing = 0.14f).fit(latinName, r * 0.9f)
        canvas.drawText(n.arabic, c.x, c.y + r * (if (calligraphy) 0.4f else -0.2f), arabic)
        canvas.drawText(latinName, c.x, c.y + r * (if (calligraphy) 0.53f else 0.36f), latin)
        // What the Name means, in the language chosen for the lock screen (Arabic needs none).
        m.nameMeaning?.let { meaning ->
            val words = if (m.rtl) paint(d.ink(0.74f), r * 0.07f, f.urdu ?: f.latin) else paint(d.ink(0.7f), r * 0.062f, f.latin)
            canvas.drawText(meaning, c.x, c.y + r * (if (calligraphy) 0.635f else 0.475f) + (if (m.rtl) r * 0.02f else 0f), words.fit(meaning, r * (if (calligraphy) 0.82f else 1.0f)))
        }
    } else m.prayer?.let { p ->
        val name = paint(d.accent(0.75f), r * 0.085f, f.latin, bold = true, spacing = if (p.rtl) 0f else 0.12f)
        canvas.drawText(if (p.rtl) p.name else p.name.uppercase(), c.x, c.y + r * (if (calligraphy) 0.33f else -0.24f), name)
        p.countdown?.let { cd ->
            canvas.drawText("$cd ${p.countdownCaption.orEmpty()}".trim(), c.x, c.y + r * (if (calligraphy) 0.45f else 0.36f), paint(d.ink(0.6f), r * 0.068f, f.latin))
        }
    }
}

private fun paint(color: Color, size: Float, face: Typeface?, bold: Boolean = false, spacing: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color.toArgb(); textSize = size; textAlign = Paint.Align.CENTER; typeface = face; isFakeBoldText = bold; letterSpacing = spacing
}

private fun Paint.fit(text: String, maxWidth: Float): Paint = apply {
    val w = measureText(text)
    if (w > maxWidth) textSize *= maxWidth / w
}

/** Draws [value] centred on [at] (vertically by eye: digits have no descenders). */
private fun DrawScope.text(value: String, at: Offset, paint: Paint) = drawIntoCanvas {
    it.nativeCanvas.drawText(value, at.x, at.y + paint.textSize * 0.36f, paint)
}

// ───────────────────────── hands ─────────────────────────

/** A tapered hand pointing up from the centre; optional diamond (lozenge) head. */
private fun DrawScope.hand(c: Offset, r: Float, length: Float, width: Float, diamond: Boolean, color: Color, s: Float) {
    val w = r * width
    val tip = c.y - r * length
    val p = Path().apply {
        moveTo(c.x, c.y + r * 0.1f)
        lineTo(c.x - w * 0.55f, c.y - r * 0.04f)
        if (diamond) {
            lineTo(c.x - w * 0.25f, tip + r * 0.14f)
            lineTo(c.x - w * 0.95f, tip + r * 0.075f)
            lineTo(c.x, tip)
            lineTo(c.x + w * 0.95f, tip + r * 0.075f)
            lineTo(c.x + w * 0.25f, tip + r * 0.14f)
        } else {
            lineTo(c.x - w * 0.2f, tip + r * 0.04f)
            lineTo(c.x, tip)
            lineTo(c.x + w * 0.2f, tip + r * 0.04f)
        }
        lineTo(c.x + w * 0.55f, c.y - r * 0.04f)
        close()
    }
    drawPath(p, Color.Black, style = Stroke(3f * s)) // keeps hands readable over the dial art
    drawPath(p, color)
}

/** A plain round-ended hand for the classic and minimal dials. */
private fun DrawScope.baton(c: Offset, r: Float, length: Float, width: Float, color: Color) {
    val from = Offset(c.x, c.y + r * 0.1f)
    val to = Offset(c.x, c.y - r * length)
    drawLine(Color.Black, from, to, width * 1.8f, StrokeCap.Round)
    drawLine(color, from, to, width, StrokeCap.Round)
}

internal fun polar(c: Offset, radius: Float, degreesFromTop: Float): Offset {
    val rad = Math.toRadians((degreesFromTop - 90f).toDouble())
    return Offset(c.x + radius * cos(rad).toFloat(), c.y + radius * sin(rad).toFloat())
}

/** Eight-pointed star (khatam): the outline of two overlapping squares. */
internal fun star8(cx: Float, cy: Float, r: Float): Path = Path().apply {
    val inner = r * 0.7654f
    for (i in 0 until 16) {
        val rr = if (i % 2 == 0) r else inner
        val ang = Math.toRadians(i * 22.5 - 90.0)
        val x = cx + (rr * cos(ang)).toFloat()
        val y = cy + (rr * sin(ang)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
