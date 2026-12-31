package app.noor.platform.nightclock

import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.graphics.drawscope.clipPath
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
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
import app.noor.R
import app.noor.domain.model.NightClockMode
import app.noor.domain.model.NightColor
import app.noor.domain.model.NightDigitalStyle
import app.noor.platform.wallpaper.LockOverlayBuilder
import app.noor.platform.wallpaper.NightClock
import app.noor.platform.wallpaper.PrayerPanelRenderer
import app.noor.ui.theme.QuoteFont
import app.noor.ui.theme.QuoteTypefaces
import kotlinx.coroutines.delay
import java.time.ZonedDateTime

/*
 * NOOR Night Clock: shared by the screensaver (NoorDreamService) and Ambient mode (AmbientActivity).
 *
 * Designed for OLED at night: pure black, few lit pixels, one soft colour for text and one accent.
 * The user picks the clock (digital, analog, or digital upright and analog sideways), one of five
 * digital faces and four dials (NightClockDials.kt), the colour and the size. The only motion is a
 * slow drift once a minute so no pixel stays lit in place (burn-in), plus the optional seconds hand.
 */

/** Colours of one Night Clock theme: [accent] for highlights, [ink] for text, [seconds] for the seconds hand, [warn] for a low battery. */
@Immutable
data class NightPalette(val accent: Color, val ink: Color, val seconds: Color, val warn: Color = Color(0xFFFF4B3E))

fun NightColor.palette(): NightPalette = when (this) {
    NightColor.GOLD -> NightPalette(Color(0xFFE3C27A), Color(0xFFEDE6D6), Color(0xFFE2725B))
    NightColor.IVORY -> NightPalette(Color(0xFFEDE6D6), Color(0xFFEDE6D6), Color(0xFFE3C27A))
    NightColor.EMERALD -> NightPalette(Color(0xFF7FD6B0), Color(0xFFE4EEE8), Color(0xFFE3C27A))
    NightColor.SKY -> NightPalette(Color(0xFF8DBBEE), Color(0xFFE6ECF5), Color(0xFFE3C27A))
    NightColor.ROSE -> NightPalette(Color(0xFFEBA3AE), Color(0xFFF1E6E6), Color(0xFFE3C27A))
    // Red only: no blue or green light at all, so eyes stay adapted to the dark.
    NightColor.RED -> NightPalette(Color(0xFFFF4A38), Color(0xFFF06456), Color(0xFFFFA08F), warn = Color(0xFFFFA08F))
}

internal val LocalNight = staticCompositionLocalOf { NightColor.GOLD.palette() }

internal val Latin = FontFamily(Font(R.font.manrope))
private val Serif = FontFamily(Font(R.font.cormorant_garamond))
private val Round = FontFamily(Font(R.font.poppins))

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
 * @param live false for a still preview: no sweeping seconds hand.
 * @param battery the level to show in a corner; the phone's own by default, null for none.
 */
@Composable
fun NightClockFace(model: NightClock?, modifier: Modifier = Modifier, drift: Boolean = true, dim: Float = 1f, live: Boolean = true, battery: Battery? = rememberBattery()) {
    val bg = if (model?.amoled != false) Modifier.background(Color.Black)
    else Modifier.background(Brush.verticalGradient(listOf(Color(0xFF0B1222), Color(0xFF03050A))))
    BoxWithConstraints(modifier.then(bg), contentAlignment = Alignment.Center) {
        if (model == null) return@BoxWithConstraints
        val landscape = maxWidth > maxHeight * 1.15f
        val analog = when (model.mode) {
            NightClockMode.AUTO -> landscape
            NightClockMode.DIGITAL -> false
            NightClockMode.ANALOG -> true
        }
        // Beside a dial only the dates are written: the time in digits as well would be a second clock.
        val dates = model.hijri != null || model.date != null
        val minute = rememberMinute()
        val a = dim.coerceIn(0.15f, 1f)
        val scale = model.size.scale
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, LocalNight provides model.color.palette()) {
            if (landscape) {
                val u = minOf(maxWidth * 0.5f, maxHeight * 0.8f) / 360f
                val dx by animateDpAsState(if (drift) u * driftX(minute) * 0.6f else 0.dp, tween(2500), label = "dx")
                val dy by animateDpAsState(if (drift) u * driftY(minute) * 0.4f else 0.dp, tween(2500), label = "dy")
                val dial = (minOf(maxHeight * 0.84f, maxWidth * 0.44f) * scale).coerceAtMost(minOf(maxHeight * 0.93f, maxWidth * 0.47f))
                Row(
                    Modifier.fillMaxSize().offset(dx, dy).padding(horizontal = u * 20),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(u * 26, Alignment.CenterHorizontally),
                ) {
                    if (analog) {
                        NightDial(model, Modifier.size(dial), a, live = live)
                    } else {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { NameCrown(model, u, a); DigitalClock(model, u, a, big = true) }
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        // An ornament only between two blocks, never dangling after the last one.
                        val above = analog && dates
                        if (above) DigitalClock(model, u, a, big = false, time = false)
                        if (model.prayer != null) { if (above) Ornament(u, a); PrayerStrip(model, u, a) }
                        if (model.reference != null) { if (above || model.prayer != null) Ornament(u, a); ReminderBlock(model, u, a) }
                    }
                }
            } else {
                val u = minOf(maxWidth, maxHeight * 0.5f) / 360f
                val dx by animateDpAsState(if (drift) u * driftX(minute) else 0.dp, tween(2500), label = "dx")
                val dy by animateDpAsState(if (drift) u * driftY(minute) else 0.dp, tween(2500), label = "dy")
                val dial = (minOf(maxWidth * 0.76f, maxHeight * 0.4f) * scale).coerceAtMost(minOf(maxWidth * 0.88f, maxHeight * 0.46f))
                Column(
                    Modifier.fillMaxWidth().offset(dx, dy).padding(horizontal = u * 26),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (analog) {
                        NightDial(model, Modifier.size(dial), a, live = live)
                        if (dates) {
                            Spacer(Modifier.height(u * 16))
                            DigitalClock(model, u, a, big = false, time = false)
                        }
                    } else {
                        NameCrown(model, u, a)
                        DigitalClock(model, u, a, big = true)
                    }
                    if (model.prayer != null) { Ornament(u, a); PrayerStrip(model, u, a) }
                    if (model.reference != null) { Ornament(u, a); ReminderBlock(model, u, a) }
                }
            }
            // The battery is a line of light along the bottom, clear of the dial and the text above it.
            // It wanders with the rest, so its pixels do not stay lit in one place either.
            if (battery != null && model.showBattery) {
                val u = if (landscape) minOf(maxWidth * 0.5f, maxHeight * 0.8f) / 360f else minOf(maxWidth, maxHeight * 0.5f) / 360f
                val bx by animateDpAsState(if (drift) u * driftX(minute) * 0.5f else 0.dp, tween(2500), label = "bx")
                val by by animateDpAsState(if (drift) u * driftY(minute) * 0.25f else 0.dp, tween(2500), label = "by")
                BatteryLine(
                    battery, model, u, a, live,
                    Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = maxHeight * (if (landscape) 0.025f else 0.04f))
                        .width(if (landscape) maxWidth * 0.34f else maxWidth * 0.66f)
                        .offset(bx, by),
                )
            }
        }
    }
}

/** At this level or below the battery line turns to the warning colour. */
const val LOW_BATTERY = 20

/** The phone's charge: [level] in percent, and whether it is taking charge now. */
@Immutable
data class Battery(val level: Int, val charging: Boolean)

/**
 * The phone's battery, kept current by Android's own battery broadcast: it arrives only when the
 * level or the charger changes, so nothing is polled.
 */
@Composable
fun rememberBattery(): Battery? {
    val context = LocalContext.current.applicationContext
    val state = remember { mutableStateOf<Battery?>(null) }
    DisposableEffect(context) {
        fun read(i: Intent?): Battery? {
            val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level < 0 || scale <= 0) return null
            val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            return Battery(level * 100 / scale, status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { read(i)?.let { state.value = it } }
        }
        // The last broadcast is kept by Android and handed back at once: the level shows without waiting.
        val sticky = runCatching { context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        read(sticky)?.let { state.value = it }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return state.value
}

/**
 * The battery as a line of light along the bottom, in the manner of the prayer strip: a faint track,
 * lit as far as the level, with a bright bead where it ends and the number after it. While the phone
 * charges a glint runs up the lit part and the bead breathes; off the charger it stands still.
 * [live] false gives a still frame.
 */
@Composable
private fun BatteryLine(b: Battery, m: NightClock, u: Dp, a: Float, live: Boolean, modifier: Modifier = Modifier) {
    val p = LocalNight.current
    // Low is low on the charger too: the night clock mostly shows while the phone is plugged in.
    val low = b.level <= LOW_BATTERY
    val tone = if (low) p.warn else p.accent
    // The dial's numerals give the user's digits: "10" ends in their nought, and 1 to 9 are written out.
    val zero = m.dialNumerals.getOrNull(10)?.lastOrNull()
    val text = b.level.toString().map { ch ->
        val d = ch - '0'
        if (d == 0) zero ?: ch else m.dialNumerals.getOrNull(d)?.singleOrNull() ?: ch
    }.joinToString("") + "%"
    val level by animateFloatAsState(b.level.coerceIn(0, 100) / 100f, tween(900), label = "level")
    val moving = b.charging && live
    val sweep: Float
    val pulse: Float
    if (moving) {
        val t = rememberInfiniteTransition(label = "charging")
        sweep = t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "sweep").value
        pulse = t.animateFloat(0.4f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "pulse").value
    } else {
        sweep = 0.6f
        pulse = if (b.charging) 0.8f else 0.55f
    }
    Row(modifier.semantics { contentDescription = "${b.level}%" }, verticalAlignment = Alignment.CenterVertically) {
        if (b.charging) {
            Canvas(Modifier.size(width = u * 8, height = u * 14)) {
                val w = size.width
                val h = size.height
                val bolt = Path().apply {
                    moveTo(w * 0.66f, 0f); lineTo(w * 0.04f, h * 0.56f); lineTo(w * 0.46f, h * 0.56f)
                    lineTo(w * 0.30f, h); lineTo(w * 0.96f, h * 0.40f); lineTo(w * 0.54f, h * 0.40f); close()
                }
                drawPath(bolt, tone.copy(alpha = (0.5f + 0.5f * pulse) * a))
            }
            Spacer(Modifier.width(u * 8))
        }
        Canvas(Modifier.weight(1f).height(u * 22)) {
            val y = size.height / 2f
            val r = size.height * 0.5f
            val x0 = r
            val x1 = size.width - r
            val line = size.height * 0.11f
            val tip = x0 + (x1 - x0) * level
            drawLine(p.ink.copy(alpha = 0.16f * a), Offset(x0, y), Offset(x1, y), line, StrokeCap.Round)
            if (tip > x0) {
                drawLine(Brush.horizontalGradient(listOf(tone.copy(alpha = 0.25f * a), tone.copy(alpha = 0.95f * a)), x0, tip), Offset(x0, y), Offset(tip, y), line * 1.5f, StrokeCap.Round)
                if (b.charging) {
                    // The glint: a short bright stretch that travels from the start to the bead.
                    val len = (tip - x0) * 0.22f
                    val gx = x0 + (tip - x0 + len) * sweep - len
                    val from = gx.coerceAtLeast(x0)
                    val to = (gx + len).coerceAtMost(tip)
                    if (to > from) drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * a), Color.Transparent), gx, gx + len), Offset(from, y), Offset(to, y), line * 1.5f, StrokeCap.Round)
                }
            }
            // The bead at the level, in a halo that breathes while charging.
            drawCircle(Brush.radialGradient(listOf(tone.copy(alpha = 0.45f * pulse * a), Color.Transparent), Offset(tip, y), r), r, Offset(tip, y))
            drawCircle(tone.copy(alpha = a), size.height * 0.17f, Offset(tip, y))
            drawCircle(Color.White.copy(alpha = 0.75f * a), size.height * 0.07f, Offset(tip, y))
        }
        Spacer(Modifier.width(u * 6))
        Text(text, color = (if (low) tone else p.ink).copy(alpha = 0.85f * a), fontSize = sp(u * 16), fontFamily = Latin, letterSpacing = 0.5.sp, maxLines = 1)
    }
}

// Small, slow, deterministic wander inside a ±14×±22 unit box.
private fun driftX(m: Int): Float = (((m * 37) % 29) - 14).toFloat()
private fun driftY(m: Int): Float = (((m * 53) % 45) - 22).toFloat()

/** A size in the Night Clock's own unit, as text size: the clock ignores the system font scale. */
@Composable
private fun sp(v: Dp): TextUnit = with(LocalDensity.current) { v.toSp() }

private fun dirStyle(rtl: Boolean) = TextStyle(textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr)

// ───────────────────────── blocks ─────────────────────────

@Composable
private fun DigitalClock(m: NightClock, u: Dp, a: Float, big: Boolean, time: Boolean = true) {
    val p = LocalNight.current
    m.hijri?.let {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StarIcon(u * 7, p.accent.copy(alpha = 0.7f * a))
            Spacer(Modifier.width(u * 7))
            Text(it, color = p.accent.copy(alpha = 0.82f * a), fontSize = sp(u * 14), fontFamily = Latin, letterSpacing = 0.6.sp, style = dirStyle(m.rtl))
            Spacer(Modifier.width(u * 7))
            StarIcon(u * 7, p.accent.copy(alpha = 0.7f * a))
        }
        Spacer(Modifier.height(u * if (big) 2 else 4))
    }
    if (!time) {
        // Dates only (under or beside a dial).
    } else if (big) {
        BigTime(m, u, a)
    } else {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(m.time, color = p.ink.copy(alpha = 0.9f * a), fontSize = sp(u * 34), fontFamily = Latin, fontWeight = FontWeight.Light, maxLines = 1)
            m.amPm?.let { Text(it, color = p.accent.copy(alpha = 0.7f * a), fontSize = sp(u * 12), fontFamily = Latin, modifier = Modifier.padding(start = u * 4, bottom = u * 8)) }
        }
    }
    m.date?.let {
        Text(it, color = p.ink.copy(alpha = 0.55f * a), fontSize = sp(u * 14), fontFamily = Latin, letterSpacing = 0.4.sp, textAlign = TextAlign.Center, style = dirStyle(m.rtl))
    }
}

/**
 * The large digits, in one of the five digital faces. [u] is the layout unit (1/360 of the face
 * width upright), so the same code draws the full screen and the small tiles in the settings.
 */
@Composable
internal fun BigTime(
    m: NightClock,
    u: Dp,
    a: Float,
    style: NightDigitalStyle = m.digitalStyle,
    scale: Float = m.size.scale,
) {
    val p = LocalNight.current
    val ink = p.ink.copy(alpha = 0.94f * a)
    if (style == NightDigitalStyle.STACKED) {
        // Hours over minutes: the largest digits of all, hour in the text colour, minutes in the accent.
        val size = u * 112 * scale
        val digits = TextStyle(fontSize = sp(size), fontFamily = Latin, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
        val row = Modifier.lineBox(size * 0.86f)
        val side = u * 32 * scale
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(u * 6))
            Text(m.hourText, color = ink, style = digits, maxLines = 1, softWrap = false, modifier = row)
            Row(verticalAlignment = Alignment.Bottom) {
                // An empty box as wide as the AM/PM box keeps the minutes centred under the hour.
                if (m.amPm != null) Spacer(Modifier.width(side))
                Text(m.minuteText, color = p.accent.copy(alpha = 0.95f * a), style = digits, maxLines = 1, softWrap = false, modifier = row)
                m.amPm?.let {
                    Box(Modifier.width(side).padding(start = u * 6, bottom = size * 0.07f)) {
                        Text(it, color = p.accent.copy(alpha = 0.7f * a), fontSize = sp(u * 15), fontFamily = Latin, maxLines = 1, softWrap = false)
                    }
                }
            }
            Spacer(Modifier.height(u * 6))
        }
        return
    }
    val size = u * scale * when (style) {
        NightDigitalStyle.BOLD -> 84
        NightDigitalStyle.ELEGANT -> 108
        else -> 92
    }
    val stroke = with(LocalDensity.current) { (u * 1.5f).toPx().coerceAtLeast(1f) }
    val look = when (style) {
        NightDigitalStyle.BOLD -> TextStyle(fontFamily = Latin, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp)
        // Lining, equal-width figures: old-style numerals would make the time look uneven.
        NightDigitalStyle.ELEGANT -> TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontFeatureSettings = "lnum, tnum")
        // A static font: the outlines of a variable font overlap inside each digit, and a stroke shows that.
        NightDigitalStyle.OUTLINE -> TextStyle(fontFamily = Round, drawStyle = Stroke(stroke, join = StrokeJoin.Round))
        else -> TextStyle(fontFamily = Latin, fontWeight = FontWeight.ExtraLight, letterSpacing = (-1).sp)
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(m.time, color = ink, fontSize = sp(size), maxLines = 1, softWrap = false, style = look)
        m.amPm?.let {
            Text(it, color = p.accent.copy(alpha = 0.7f * a), fontSize = sp(u * 17), fontFamily = Latin, modifier = Modifier.padding(start = u * 6, bottom = size * 0.217f))
        }
    }
}

/**
 * Gives one line of digits exactly [height]. A font's own line box is much taller than its digits,
 * which would push stacked rows apart; the line is centred in the new box and may overflow it.
 */
private fun Modifier.lineBox(height: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val h = height.roundToPx()
    layout(placeable.width, h) { placeable.place(0, (h - placeable.height) / 2) }
}

/** ───── ✦ ───── */
@Composable
private fun Ornament(u: Dp, a: Float) {
    val accent = LocalNight.current.accent
    Row(Modifier.padding(vertical = u * 13), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(u * 54).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.4f * a)))))
        Spacer(Modifier.width(u * 8))
        StarIcon(u * 9, accent.copy(alpha = 0.65f * a), filled = false)
        Spacer(Modifier.width(u * 8))
        Box(Modifier.width(u * 54).height(1.dp).background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.4f * a), Color.Transparent))))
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
    val night = LocalNight.current
    val rtl = m.prayer?.rtl ?: m.rtl
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(Modifier.width(u * 300), horizontalAlignment = Alignment.CenterHorizontally) {
            m.prayer?.let { p ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(u * 20)) {
                        drawIntoCanvas { c ->
                            // The icon is drawn in its own gold; the filter recolours it to the chosen accent.
                            val layer = android.graphics.Paint().apply {
                                alpha = (255 * 0.9f * a).toInt()
                                colorFilter = PorterDuffColorFilter(night.accent.toArgb(), PorterDuff.Mode.SRC_IN)
                            }
                            c.nativeCanvas.saveLayer(0f, 0f, size.width, size.height, layer)
                            PrayerPanelRenderer.drawIcon(c.nativeCanvas, p.icon, size.width / 2, size.height / 2, size.width * 0.95f)
                            c.nativeCanvas.restore()
                        }
                    }
                    Spacer(Modifier.width(u * 8))
                    Text(if (p.rtl) p.label else p.label.uppercase(), color = night.accent.copy(alpha = 0.6f * a), fontSize = sp(u * 11), fontFamily = Latin, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    Spacer(Modifier.width(u * 6))
                    Text(p.name, color = night.accent.copy(alpha = 0.95f * a), fontSize = sp(u * 19), fontFamily = Latin, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    if (p.countdown != null) Text("${p.countdown} ${p.countdownCaption.orEmpty()}", color = night.ink.copy(alpha = 0.78f * a), fontSize = sp(u * 13), fontFamily = Latin, fontWeight = FontWeight.Medium)
                }
                p.progress?.let { pr ->
                    Spacer(Modifier.height(u * 8))
                    Box(Modifier.fillMaxWidth().height(u * 2.5f).clip(RoundedCornerShape(50)).background(night.ink.copy(alpha = 0.1f * a))) {
                        Box(
                            Modifier.fillMaxWidth(pr.coerceIn(0.02f, 1f)).height(u * 2.5f).clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(listOf(night.accent.copy(alpha = 0.25f * a), night.accent.copy(alpha = 0.85f * a)))),
                        )
                    }
                }
            }
        }
    }
}

/** The Name of Allah for this hour with its meaning, crowning the digital clock (the analog dials carry it inside). */
@Composable
private fun NameCrown(m: NightClock, u: Dp, a: Float) {
    val name = m.name ?: return
    val p = LocalNight.current
    AnimatedContent(name, transitionSpec = { fadeIn(tween(1800)) togetherWith fadeOut(tween(1800)) }, label = "name") { n ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                n.arabic, color = p.accent.copy(alpha = 0.95f * a), fontSize = sp(u * if (n.arabic.length > 14) 24 else 32),
                fontFamily = QuoteTypefaces.family(QuoteFont.AMIRI_QURAN), textAlign = TextAlign.Center, maxLines = 1,
                lineHeight = sp(u * 52), style = TextStyle(textDirection = TextDirection.Rtl),
            )
            // What the Name means, in the language chosen for the lock screen (Arabic needs none).
            m.nameMeaning?.let { meaning ->
                val urdu = m.rtl
                Text(
                    meaning, color = p.ink.copy(alpha = 0.78f * a), fontSize = sp(u * (if (urdu) 15f else 13.5f)),
                    fontFamily = if (urdu) QuoteTypefaces.family(QuoteFont.NASTALIQ) else Latin, textAlign = TextAlign.Center, maxLines = 1,
                    lineHeight = sp(u * (if (urdu) 32 else 19)), style = dirStyle(urdu), modifier = Modifier.padding(top = u * (if (urdu) 0 else 2)),
                )
            }
            Spacer(Modifier.height(u * 14))
        }
    }
}

@Composable
private fun ReminderBlock(m: NightClock, u: Dp, a: Float) {
    val p = LocalNight.current
    fun fam(f: QuoteFont) = QuoteTypefaces.family(f)
    m.arabic?.let {
        Text(it, color = p.ink.copy(alpha = 0.82f * a), fontSize = sp(u * 19 * m.arabicFont.sizeAdj), fontFamily = fam(m.arabicFont),
            textAlign = TextAlign.Center, lineHeight = sp(u * 34 * m.arabicFont.sizeAdj), style = TextStyle(textDirection = TextDirection.Rtl))
        Spacer(Modifier.height(u * 8))
    }
    m.translation?.let {
        val nastaliq = m.translationFont == QuoteFont.NASTALIQ || m.translationFont == QuoteFont.GULZAR
        Text(it, color = p.ink.copy(alpha = 0.66f * a), fontSize = sp(u * 14 * m.translationFont.sizeAdj), fontFamily = fam(m.translationFont),
            textAlign = TextAlign.Center, lineHeight = sp(u * (if (nastaliq) 30 else if (m.translationRtl) 25 else 21) * m.translationFont.sizeAdj),
            style = dirStyle(m.translationRtl))
        Spacer(Modifier.height(u * 7))
    }
    m.reference?.let { Text(it, color = p.accent.copy(alpha = 0.68f * a), fontSize = sp(u * 11.5f), fontFamily = Latin, letterSpacing = 0.5.sp, textAlign = TextAlign.Center) }
}
