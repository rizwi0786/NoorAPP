package app.noor.platform.nightclock

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import app.noor.R
import app.noor.platform.wallpaper.LockOverlayBuilder
import app.noor.platform.wallpaper.NightClock
import app.noor.platform.wallpaper.PrayerPanelRenderer
import app.noor.ui.theme.QuoteFont
import app.noor.ui.theme.QuoteTypefaces
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.sin

/*
 * NOOR Night Clock: shared by the screensaver (NoorDreamService) and Ambient mode (AmbientActivity).
 *
 * Designed for OLED at night: pure black, few lit pixels, dim gold and soft white. Upright it is a
 * digital clock; lying sideways (e.g. on a charging stand) it becomes an Islamic analog dial with
 * "الله" in Ruqʿah calligraphy, eight-pointed-star hour marks and the current prayer window as a gold
 * arc. The only motion is a slow drift once a minute so no pixel stays lit in place (burn-in).
 */

private val Gold = Color(0xFFE3C27A)
private val Soft = Color(0xFFEDE6D6)
private val Latin = FontFamily(Font(R.font.manrope))

/** Rebuilds the Night Clock content at every minute boundary (and whenever [key] changes). */
@Composable
fun rememberNightClock(builder: LockOverlayBuilder, key: Any? = Unit): State<NightClock?> {
    val state = remember { mutableStateOf<NightClock?>(null) }
    LaunchedEffect(key) {
        while (true) {
            state.value = runCatching { builder.nightClock(ZonedDateTime.now()) }.getOrNull() ?: state.value
            delay((60_000 - System.currentTimeMillis() % 60_000).coerceAtLeast(250))
        }
    }
    return state
}

@Composable
private fun rememberMinute(): Int {
    val minute = remember { mutableIntStateOf((System.currentTimeMillis() / 60_000).toInt()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay((60_000 - System.currentTimeMillis() % 60_000).coerceAtLeast(250))
            minute.intValue = (System.currentTimeMillis() / 60_000).toInt()
        }
    }
    return minute.intValue
}

/**
 * @param drift move the content slightly every minute (off for the small in-app preview).
 * @param dim 0..1 multiplier applied to all lit pixels (Ambient mode brightness levels).
 */
@Composable
fun NightClockFace(model: NightClock?, modifier: Modifier = Modifier, drift: Boolean = true, dim: Float = 1f) {
    val bg = if (model?.amoled != false) Modifier.background(Color.Black)
    else Modifier.background(Brush.verticalGradient(listOf(Color(0xFF0B1222), Color(0xFF03050A))))
    BoxWithConstraints(modifier.then(bg), contentAlignment = Alignment.Center) {
        if (model == null) return@BoxWithConstraints
        val landscape = maxWidth > maxHeight * 1.15f
        val minute = rememberMinute()
        val a = dim.coerceIn(0.15f, 1f)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (landscape) {
                val u = minOf(maxWidth * 0.5f, maxHeight * 0.8f) / 360f
                val dx by animateDpAsState(if (drift) u * driftX(minute) * 0.6f else 0.dp, tween(2500), label = "dx")
                val dy by animateDpAsState(if (drift) u * driftY(minute) * 0.4f else 0.dp, tween(2500), label = "dy")
                val dial = minOf(maxHeight * 0.84f, maxWidth * 0.44f)
                Row(
                    Modifier.fillMaxSize().offset(dx, dy).padding(horizontal = u * 20),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(u * 26, Alignment.CenterHorizontally),
                ) {
                    if (model.analogLandscape) {
                        IslamicDial(model, Modifier.size(dial), a)
                    } else {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { DigitalClock(model, u, a, big = true) }
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (model.analogLandscape) {
                            DigitalClock(model, u, a, big = false)
                            Ornament(u, a)
                        }
                        if (model.prayers.isNotEmpty() || model.prayer != null) { PrayerStrip(model, u, a); Ornament(u, a) }
                        // Not enough height for both: the Name and the reminder take turns every 3 minutes.
                        val showName = model.name != null && (model.reference == null || (model.epochMinute / 3) % 2 == 0L)
                        AnimatedContent(showName, transitionSpec = { fadeIn(tween(1500)) togetherWith fadeOut(tween(1500)) }, label = "slot") { nameNow ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (nameNow) NameBlock(model, u, a) else if (model.reference != null) ReminderBlock(model, u, a)
                            }
                        }
                    }
                }
            } else {
                val u = minOf(maxWidth, maxHeight * 0.5f) / 360f
                val dx by animateDpAsState(if (drift) u * driftX(minute) else 0.dp, tween(2500), label = "dx")
                val dy by animateDpAsState(if (drift) u * driftY(minute) else 0.dp, tween(2500), label = "dy")
                Column(
                    Modifier.fillMaxWidth().offset(dx, dy).padding(horizontal = u * 26),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DigitalClock(model, u, a, big = true)
                    if (model.prayers.isNotEmpty() || model.prayer != null) { Ornament(u, a); PrayerStrip(model, u, a) }
                    if (model.name != null) { Ornament(u, a); NameBlock(model, u, a) }
                    if (model.reference != null) { Ornament(u, a); ReminderBlock(model, u, a) }
                }
            }
        }
    }
}

// Small, slow, deterministic wander inside a ±14×±22 unit box.
private fun driftX(m: Int): Float = (((m * 37) % 29) - 14).toFloat()
private fun driftY(m: Int): Float = (((m * 53) % 45) - 22).toFloat()

@Composable
private fun sp(v: Dp): TextUnit = with(LocalDensity.current) { v.toSp() }

private fun dirStyle(rtl: Boolean) = TextStyle(textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr)

// ───────────────────────── blocks ─────────────────────────

@Composable
private fun DigitalClock(m: NightClock, u: Dp, a: Float, big: Boolean) {
    m.hijri?.let {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StarIcon(u * 7, Gold.copy(alpha = 0.7f * a))
            Spacer(Modifier.width(u * 7))
            Text(it, color = Gold.copy(alpha = 0.82f * a), fontSize = sp(u * 14), fontFamily = Latin, letterSpacing = 0.6.sp, style = dirStyle(m.rtl))
            Spacer(Modifier.width(u * 7))
            StarIcon(u * 7, Gold.copy(alpha = 0.7f * a))
        }
        Spacer(Modifier.height(u * if (big) 2 else 4))
    }
    if (big) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(m.time, color = Soft.copy(alpha = 0.94f * a), fontSize = sp(u * 92), fontFamily = Latin, fontWeight = FontWeight.ExtraLight, maxLines = 1, letterSpacing = (-1).sp)
            m.amPm?.let { Text(it, color = Gold.copy(alpha = 0.7f * a), fontSize = sp(u * 17), fontFamily = Latin, modifier = Modifier.padding(start = u * 6, bottom = u * 20)) }
        }
    } else {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(m.time, color = Soft.copy(alpha = 0.9f * a), fontSize = sp(u * 34), fontFamily = Latin, fontWeight = FontWeight.Light, maxLines = 1)
            m.amPm?.let { Text(it, color = Gold.copy(alpha = 0.7f * a), fontSize = sp(u * 12), fontFamily = Latin, modifier = Modifier.padding(start = u * 4, bottom = u * 8)) }
        }
    }
    Text(m.date, color = Soft.copy(alpha = 0.55f * a), fontSize = sp(u * 14), fontFamily = Latin, letterSpacing = 0.4.sp, textAlign = TextAlign.Center, style = dirStyle(m.rtl))
}

/** ───── ✦ ───── */
@Composable
private fun Ornament(u: Dp, a: Float) {
    Row(Modifier.padding(vertical = u * 13), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(u * 54).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Gold.copy(alpha = 0.4f * a)))))
        Spacer(Modifier.width(u * 8))
        StarIcon(u * 9, Gold.copy(alpha = 0.65f * a), filled = false)
        Spacer(Modifier.width(u * 8))
        Box(Modifier.width(u * 54).height(1.dp).background(Brush.horizontalGradient(listOf(Gold.copy(alpha = 0.4f * a), Color.Transparent))))
    }
}

@Composable
private fun StarIcon(size: Dp, color: Color, filled: Boolean = true) {
    Canvas(Modifier.size(size)) {
        val p = star8(center.x, center.y, this.size.minDimension / 2)
        drawPath(p, color, style = if (filled) Fill else Stroke(width = this.size.minDimension * 0.1f))
    }
}

@Composable
private fun PrayerStrip(m: NightClock, u: Dp, a: Float) {
    val rtl = m.prayer?.rtl ?: m.rtl
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(Modifier.width(u * 300), horizontalAlignment = Alignment.CenterHorizontally) {
            m.prayer?.let { p ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(u * 20)) {
                        drawIntoCanvas { c ->
                            c.nativeCanvas.saveLayerAlpha(0f, 0f, size.width, size.height, (255 * 0.9f * a).toInt())
                            PrayerPanelRenderer.drawIcon(c.nativeCanvas, p.icon, size.width / 2, size.height / 2, size.width * 0.95f)
                            c.nativeCanvas.restore()
                        }
                    }
                    Spacer(Modifier.width(u * 8))
                    Text(if (p.rtl) p.label else p.label.uppercase(), color = Gold.copy(alpha = 0.6f * a), fontSize = sp(u * 11), fontFamily = Latin, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    Spacer(Modifier.width(u * 6))
                    Text(p.name, color = Gold.copy(alpha = 0.95f * a), fontSize = sp(u * 19), fontFamily = Latin, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    if (p.countdown != null) Text("${p.countdown} ${p.countdownCaption.orEmpty()}", color = Soft.copy(alpha = 0.78f * a), fontSize = sp(u * 13), fontFamily = Latin, fontWeight = FontWeight.Medium)
                }
                p.progress?.let { pr ->
                    Spacer(Modifier.height(u * 8))
                    Box(Modifier.fillMaxWidth().height(u * 2.5f).clip(RoundedCornerShape(50)).background(Soft.copy(alpha = 0.1f * a))) {
                        Box(
                            Modifier.fillMaxWidth(pr.coerceIn(0.02f, 1f)).height(u * 2.5f).clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(listOf(Gold.copy(alpha = 0.25f * a), Gold.copy(alpha = 0.85f * a)))),
                        )
                    }
                }
                Spacer(Modifier.height(u * 12))
            }
            if (m.prayers.isNotEmpty()) {
                Row(Modifier.fillMaxWidth()) {
                    m.prayers.forEach { t ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(u * 4).clip(RoundedCornerShape(50)).background(if (t.current) Gold.copy(alpha = 0.9f * a) else Color.Transparent))
                            Spacer(Modifier.height(u * 4))
                            Text(t.name, color = if (t.current) Gold.copy(alpha = 0.95f * a) else Soft.copy(alpha = 0.5f * a), fontSize = sp(u * 11), fontFamily = Latin,
                                fontWeight = if (t.current) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                            Text(t.time, color = if (t.current) Soft.copy(alpha = 0.9f * a) else Soft.copy(alpha = 0.42f * a), fontSize = sp(u * 12), fontFamily = Latin, maxLines = 1)
                        }
                    }
                }
            }
            if (m.prayer?.sunrise != null || m.prayer?.sunset != null) {
                Spacer(Modifier.height(u * 8))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("↑ " + m.prayer?.sunrise.orEmpty(), color = Soft.copy(alpha = 0.35f * a), fontSize = sp(u * 10.5f), fontFamily = Latin)
                    Text("↓ " + m.prayer?.sunset.orEmpty(), color = Soft.copy(alpha = 0.35f * a), fontSize = sp(u * 10.5f), fontFamily = Latin)
                }
            }
        }
    }
}

/** One of the 99 Names, cross-fading when it changes. */
@Composable
private fun NameBlock(m: NightClock, u: Dp, a: Float) {
    val name = m.name ?: return
    AnimatedContent(name, transitionSpec = { fadeIn(tween(1800)) togetherWith fadeOut(tween(1800)) }, label = "name") { n ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                n.arabic, color = Gold.copy(alpha = 0.95f * a), fontSize = sp(u * if (n.arabic.length > 14) 26 else 36),
                fontFamily = QuoteTypefaces.family(QuoteFont.AMIRI_QURAN), textAlign = TextAlign.Center,
                lineHeight = sp(u * 58), style = TextStyle(textDirection = TextDirection.Rtl),
            )
            Text(n.transliteration.uppercase(), color = Soft.copy(alpha = 0.72f * a), fontSize = sp(u * 11.5f), fontFamily = Latin, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp, textAlign = TextAlign.Center)
            if (m.nameMeaning != null && m.name == n) {
                Spacer(Modifier.height(u * 3))
                val urdu = !m.nameMeaning.all { it.code < 0x0600 }
                Text(
                    m.nameMeaning, color = Soft.copy(alpha = 0.6f * a), fontSize = sp(u * if (urdu) 15 else 13),
                    fontFamily = if (urdu) QuoteTypefaces.family(QuoteFont.NASTALIQ) else Latin, textAlign = TextAlign.Center,
                    lineHeight = sp(u * if (urdu) 30 else 18), style = dirStyle(urdu),
                )
            }
            m.nameNumber?.let { Text(it, color = Gold.copy(alpha = 0.4f * a), fontSize = sp(u * 10), fontFamily = Latin, letterSpacing = 1.sp, modifier = Modifier.padding(top = u * 4)) }
        }
    }
}

@Composable
private fun ReminderBlock(m: NightClock, u: Dp, a: Float) {
    fun fam(f: QuoteFont) = QuoteTypefaces.family(f)
    m.arabic?.let {
        Text(it, color = Soft.copy(alpha = 0.82f * a), fontSize = sp(u * 19 * m.arabicFont.sizeAdj), fontFamily = fam(m.arabicFont),
            textAlign = TextAlign.Center, lineHeight = sp(u * 34 * m.arabicFont.sizeAdj), style = TextStyle(textDirection = TextDirection.Rtl))
        Spacer(Modifier.height(u * 8))
    }
    m.translation?.let {
        val nastaliq = m.translationFont == QuoteFont.NASTALIQ || m.translationFont == QuoteFont.GULZAR
        Text(it, color = Soft.copy(alpha = 0.66f * a), fontSize = sp(u * 14 * m.translationFont.sizeAdj), fontFamily = fam(m.translationFont),
            textAlign = TextAlign.Center, lineHeight = sp(u * (if (nastaliq) 30 else if (m.translationRtl) 25 else 21) * m.translationFont.sizeAdj),
            style = dirStyle(m.translationRtl))
        Spacer(Modifier.height(u * 7))
    }
    m.reference?.let { Text(it, color = Gold.copy(alpha = 0.68f * a), fontSize = sp(u * 11.5f), fontFamily = Latin, letterSpacing = 0.5.sp, textAlign = TextAlign.Center) }
}

// ───────────────────────── Islamic analog dial ─────────────────────────

@Composable
private fun IslamicDial(m: NightClock, modifier: Modifier, a: Float) {
    val context = LocalContext.current
    val ruqaa = remember { runCatching { ResourcesCompat.getFont(context, R.font.aref_ruqaa) }.getOrNull() }
    val latin = remember { runCatching { ResourcesCompat.getFont(context, R.font.manrope) }.getOrNull() }
    Canvas(modifier) {
        val r = size.minDimension / 2f * 0.97f
        val c = center
        val s = r / 160f // stroke unit

        // Faint halo and the two bezel rings.
        drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.07f * a), Color.Transparent), c, r), r, c)
        drawCircle(Gold.copy(alpha = 0.6f * a), r, c, style = Stroke(1.4f * s))
        drawCircle(Gold.copy(alpha = 0.22f * a), r * 0.895f, c, style = Stroke(0.8f * s))

        // The ongoing prayer period as a gold arc in the bezel (12-hour dial).
        if (m.windowStartMinute != null && m.windowMinutes != null && m.windowMinutes > 0) {
            val start = (m.windowStartMinute % 720) / 720f * 360f - 90f
            val sweep = m.windowMinutes / 720f * 360f
            val rr = r * 0.947f
            drawArc(Gold.copy(alpha = 0.3f * a), start, sweep, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = Stroke(r * 0.06f, cap = StrokeCap.Butt))
        }

        // Minute dots.
        for (i in 0 until 60) if (i % 5 != 0) drawCircle(Soft.copy(alpha = 0.3f * a), 0.9f * s, polar(c, r * 0.947f, i * 6f))

        // Prayer times as small stars on the bezel; the current one bright.
        m.prayers.forEach { p ->
            val pos = polar(c, r * 0.947f, (p.minuteOfDay % 720) / 720f * 360f)
            drawPath(star8(pos.x, pos.y, r * if (p.current) 0.04f else 0.028f), Gold.copy(alpha = (if (p.current) 1f else 0.55f) * a))
        }

        // Hour marks: numerals at the quarters, eight-pointed stars between.
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Gold.copy(alpha = 0.9f * a).toArgb(); textSize = r * 0.13f; textAlign = Paint.Align.CENTER; typeface = latin
        }
        for (h in 0 until 12) {
            val pos = polar(c, r * 0.79f, h * 30f)
            if (h % 3 == 0) {
                drawIntoCanvas { it.nativeCanvas.drawText(m.dialNumerals[h / 3], pos.x, pos.y + numPaint.textSize * 0.36f, numPaint) }
            } else {
                drawPath(star8(pos.x, pos.y, r * 0.034f), Gold.copy(alpha = 0.7f * a), style = Stroke(1.1f * s))
            }
        }

        // Girih-style rosette: a {12/5} star inside a circle, very faint.
        val rr = r * 0.6f
        drawCircle(Gold.copy(alpha = 0.09f * a), rr, c, style = Stroke(0.7f * s))
        for (i in 0 until 12) {
            drawLine(Gold.copy(alpha = 0.12f * a), polar(c, rr, i * 30f), polar(c, rr, (i + 5) * 30f), strokeWidth = 0.7f * s)
        }

        // الله in Ruqʿah calligraphy, and the current prayer under the centre.
        drawIntoCanvas { cv ->
            val allah = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Gold.copy(alpha = 0.92f * a).toArgb(); textSize = r * 0.27f; textAlign = Paint.Align.CENTER
                typeface = ruqaa ?: Typeface.SERIF
            }
            cv.nativeCanvas.drawText("الله", c.x, c.y - r * 0.27f, allah)
            m.prayer?.let { p ->
                val name = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Gold.copy(alpha = 0.75f * a).toArgb(); textSize = r * 0.085f; textAlign = Paint.Align.CENTER; typeface = latin; isFakeBoldText = true
                    letterSpacing = if (p.rtl) 0f else 0.12f
                }
                cv.nativeCanvas.drawText(if (p.rtl) p.name else p.name.uppercase(), c.x, c.y + r * 0.33f, name)
                p.countdown?.let { cd ->
                    val small = Paint(name).apply { color = Soft.copy(alpha = 0.6f * a).toArgb(); textSize = r * 0.068f; isFakeBoldText = false; letterSpacing = 0f }
                    cv.nativeCanvas.drawText("$cd ${p.countdownCaption.orEmpty()}".trim(), c.x, c.y + r * 0.45f, small)
                }
            }
        }

        // Hands.
        val hourAngle = ((m.hour % 12) + m.minute / 60f) * 30f
        val minuteAngle = m.minute * 6f
        rotate(hourAngle, c) { hand(c, r, length = 0.5f, width = 0.05f, diamond = true, color = Soft.copy(alpha = 0.92f * a), s = s) }
        rotate(minuteAngle, c) { hand(c, r, length = 0.83f, width = 0.032f, diamond = false, color = Gold.copy(alpha = 0.95f * a), s = s) }
        drawPath(star8(c.x, c.y, r * 0.05f), Gold.copy(alpha = a))
        drawCircle(Color.Black, r * 0.017f, c)
    }
}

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

private fun polar(c: Offset, radius: Float, degreesFromTop: Float): Offset {
    val rad = Math.toRadians((degreesFromTop - 90f).toDouble())
    return Offset(c.x + radius * cos(rad).toFloat(), c.y + radius * sin(rad).toFloat())
}

/** Eight-pointed star (khatam): two overlapping squares, outline only. */
private fun star8(cx: Float, cy: Float, r: Float): Path = Path().apply {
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
