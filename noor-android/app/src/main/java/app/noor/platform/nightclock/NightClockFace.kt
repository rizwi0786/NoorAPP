package app.noor.platform.nightclock

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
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
import androidx.compose.material3.Text
import app.noor.R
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
 * Designed for OLED at night: pure black, few lit pixels, dim gold and soft white, no animation
 * except one slow drift per minute so no pixel stays lit in the same place (burn-in protection).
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

/** Minute counter used to move the layout a little every minute. */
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
 * @param dim 0..1 multiplier applied to all text (Ambient mode brightness levels).
 */
@Composable
fun NightClockFace(model: NightClock?, modifier: Modifier = Modifier, drift: Boolean = true, dim: Float = 1f) {
    val bg = if (model?.amoled != false) Modifier.background(Color.Black)
    else Modifier.background(Brush.verticalGradient(listOf(Color(0xFF0A1020), Color(0xFF04060C))))
    BoxWithConstraints(modifier.then(bg), contentAlignment = Alignment.Center) {
        if (model == null) return@BoxWithConstraints
        val landscape = maxWidth > maxHeight * 1.15f
        // One unit = 1/360 of a phone-portrait width; everything scales with the space we get.
        val u = if (landscape) minOf(maxWidth / 2f, maxHeight * 0.62f) / 360f else minOf(maxWidth, maxHeight * 0.56f) / 360f
        val minute = rememberMinute()
        val dx by animateDpAsState(if (drift) u * driftX(minute) else 0.dp, tween(2500), label = "dx")
        val dy by animateDpAsState(if (drift) u * driftY(minute) else 0.dp, tween(2500), label = "dy")
        val a = dim.coerceIn(0.15f, 1f)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (landscape) {
                Row(
                    Modifier.fillMaxSize().offset(dx, dy).padding(horizontal = u * 24),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(u * 28),
                ) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        ClockBlock(model, u, a)
                        model.prayer?.let { Spacer(Modifier.height(u * 22)); PrayerBlock(model, u, a) }
                    }
                    if (model.reference != null) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { ReminderBlock(model, u, a) }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().offset(dx, dy).padding(horizontal = u * 28),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ClockBlock(model, u, a)
                    model.prayer?.let { Spacer(Modifier.height(u * 30)); PrayerBlock(model, u, a) }
                    if (model.reference != null) { Spacer(Modifier.height(u * 34)); ReminderBlock(model, u, a) }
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

@Composable
private fun ClockBlock(m: NightClock, u: Dp, a: Float) {
    m.hijri?.let {
        Text(it, color = Gold.copy(alpha = 0.8f * a), fontSize = sp(u * 15), fontFamily = Latin, textAlign = TextAlign.Center,
            style = TextStyle(textDirection = if (m.rtl) TextDirection.Rtl else TextDirection.Ltr))
        Spacer(Modifier.height(u * 4))
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(m.time, color = Soft.copy(alpha = 0.92f * a), fontSize = sp(u * 84), fontFamily = Latin, fontWeight = FontWeight.Light, maxLines = 1)
        m.amPm?.let {
            Text(it, color = Soft.copy(alpha = 0.6f * a), fontSize = sp(u * 18), fontFamily = Latin, modifier = Modifier.padding(start = u * 6, bottom = u * 16))
        }
    }
    Text(m.date, color = Soft.copy(alpha = 0.55f * a), fontSize = sp(u * 15), fontFamily = Latin, textAlign = TextAlign.Center,
        style = TextStyle(textDirection = if (m.rtl) TextDirection.Rtl else TextDirection.Ltr))
}

@Composable
private fun PrayerBlock(m: NightClock, u: Dp, a: Float) {
    val p = m.prayer ?: return
    val dir = if (p.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Column(Modifier.width(u * 260), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(u * 22)) {
                    drawIntoCanvas { c ->
                        c.nativeCanvas.saveLayerAlpha(0f, 0f, size.width, size.height, (255 * 0.85f * a).toInt())
                        PrayerPanelRenderer.drawIcon(c.nativeCanvas, p.icon, size.width / 2, size.height / 2, size.width * 0.9f)
                        c.nativeCanvas.restore()
                    }
                }
                Spacer(Modifier.width(u * 8))
                Text(if (p.rtl) p.label else p.label.uppercase(), color = Gold.copy(alpha = 0.7f * a), fontSize = sp(u * 12), fontFamily = Latin, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(u * 6))
                Text(p.name, color = Gold.copy(alpha = 0.95f * a), fontSize = sp(u * 20), fontFamily = Latin, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(u * 8))
            p.progress?.let { pr ->
                Box(Modifier.fillMaxWidth().height(u * 3).clip(RoundedCornerShape(50)).background(Soft.copy(alpha = 0.12f * a))) {
                    Box(Modifier.fillMaxWidth(pr.coerceIn(0f, 1f)).height(u * 3).clip(RoundedCornerShape(50)).background(Gold.copy(alpha = 0.7f * a)))
                }
                Spacer(Modifier.height(u * 6))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(p.range, color = Soft.copy(alpha = 0.5f * a), fontSize = sp(u * 12), fontFamily = Latin)
                if (p.countdown != null) Text("${p.countdown} ${p.countdownCaption.orEmpty()}", color = Soft.copy(alpha = 0.75f * a), fontSize = sp(u * 12), fontFamily = Latin, fontWeight = FontWeight.SemiBold)
            }
            if (p.sunrise != null || p.sunset != null) {
                Spacer(Modifier.height(u * 4))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("↑ " + p.sunrise.orEmpty(), color = Soft.copy(alpha = 0.38f * a), fontSize = sp(u * 11), fontFamily = Latin)
                    Text("↓ " + p.sunset.orEmpty(), color = Soft.copy(alpha = 0.38f * a), fontSize = sp(u * 11), fontFamily = Latin)
                }
            }
        }
    }
}

@Composable
private fun ReminderBlock(m: NightClock, u: Dp, a: Float) {
    fun fam(f: QuoteFont) = QuoteTypefaces.family(f)
    m.arabic?.let {
        Text(it, color = Soft.copy(alpha = 0.8f * a), fontSize = sp(u * 20 * m.arabicFont.sizeAdj), fontFamily = fam(m.arabicFont),
            textAlign = TextAlign.Center, lineHeight = sp(u * 36 * m.arabicFont.sizeAdj), style = TextStyle(textDirection = TextDirection.Rtl))
        Spacer(Modifier.height(u * 10))
    }
    m.translation?.let {
        val nastaliq = m.translationFont == QuoteFont.NASTALIQ || m.translationFont == QuoteFont.GULZAR
        Text(it, color = Soft.copy(alpha = 0.66f * a), fontSize = sp(u * 15 * m.translationFont.sizeAdj), fontFamily = fam(m.translationFont),
            textAlign = TextAlign.Center, lineHeight = sp(u * (if (nastaliq) 32 else if (m.translationRtl) 27 else 22) * m.translationFont.sizeAdj),
            style = TextStyle(textDirection = if (m.translationRtl) TextDirection.Rtl else TextDirection.Ltr))
        Spacer(Modifier.height(u * 8))
    }
    m.reference?.let { Text(it, color = Gold.copy(alpha = 0.7f * a), fontSize = sp(u * 12), fontFamily = Latin, textAlign = TextAlign.Center) }
}
