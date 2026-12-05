package app.noor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.noor.domain.model.ClockAlignment
import app.noor.domain.model.ClockFont
import app.noor.domain.model.ClockPreferences
import app.noor.domain.model.ClockStyle
import app.noor.ui.theme.NoorPalette
import app.noor.ui.theme.clockFontFamily
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.currentLanguage
import app.noor.ui.util.currentLocale
import app.noor.ui.util.is24Hour
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders the user's clock configuration. Always fed from system time ([rememberNow]),
 * never a remote time API (FR-002).
 *
 * @param baseSize nominal digit size; scaled by prefs.sizeScale (preview frames pass smaller sizes).
 */
@Composable
fun ClockDisplay(
    prefs: ClockPreferences,
    now: ZonedDateTime,
    modifier: Modifier = Modifier,
    baseSize: Float = 76f,
    shadow: Boolean = true,
    colorOverride: Color? = null,
) {
    val lang = currentLanguage()
    val locale = currentLocale()
    val use24 = is24Hour(prefs.use24Hour)
    val color = colorOverride ?: NoorPalette.clockColors.getOrElse(prefs.colorIndex) { Color.White }
    val hAlign = when (prefs.alignment) {
        ClockAlignment.START -> Alignment.Start
        ClockAlignment.CENTER -> Alignment.CenterHorizontally
        ClockAlignment.END -> Alignment.End
    }
    val tAlign = when (prefs.alignment) {
        ClockAlignment.START -> TextAlign.Start
        ClockAlignment.CENTER -> TextAlign.Center
        ClockAlignment.END -> TextAlign.End
    }
    val textShadow = if (shadow) Shadow(Color(0x66000000), Offset(0f, 2f), 12f) else null
    val weight = if (prefs.font == ClockFont.THIN) FontWeight(minOf(prefs.weight, 300)) else FontWeight(prefs.weight)
    val digitStyle = TextStyle(
        fontFamily = clockFontFamily(prefs.font),
        fontWeight = weight,
        fontSize = (baseSize * prefs.sizeScale).sp,
        lineHeight = (baseSize * prefs.sizeScale * 1.02f).sp,
        color = color,
        shadow = textShadow,
        textAlign = tAlign,
    )
    val small = MaterialTheme.typography.titleSmall.copy(color = color.copy(alpha = 0.92f), shadow = textShadow, textAlign = tAlign, fontSize = (baseSize * 0.2f).coerceIn(11f, 18f).sp)

    val (time, ampm) = TimeFmt.time(now, use24, prefs.showSeconds, prefs.numerals, lang, locale)
    val a11y = TimeFmt.shortTime(now, use24, lang, locale)

    Column(modifier.semantics(mergeDescendants = true) { contentDescription = a11y }, horizontalAlignment = hAlign) {
        if (prefs.showDate) {
            Text(TimeFmt.date(now, prefs.showWeekday, prefs.numerals, lang, locale), style = small)
            Spacer(Modifier.height(4.dp))
        }
        when (prefs.style) {
            ClockStyle.DIGITAL -> Row(verticalAlignment = Alignment.Bottom) {
                Text(time, style = digitStyle)
                if (ampm != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(ampm, style = small, modifier = Modifier.padding(bottom = (baseSize * prefs.sizeScale * 0.16f).dp))
                }
            }
            ClockStyle.DIGITAL_STACKED -> {
                val parts = time.split(":")
                parts.take(2).forEach { Text(it, style = digitStyle.copy(lineHeight = (baseSize * prefs.sizeScale * 0.92f).sp)) }
                if (ampm != null) Text(ampm, style = small)
            }
            ClockStyle.ANALOG, ClockStyle.ANALOG_MINIMAL -> {
                AnalogClock(
                    now = now,
                    size = (baseSize * 2.3f * prefs.sizeScale).dp,
                    color = color,
                    minimal = prefs.style == ClockStyle.ANALOG_MINIMAL,
                    showSeconds = prefs.showSeconds,
                )
            }
        }
        if (prefs.showHijriDate) {
            Spacer(Modifier.height(4.dp))
            Text(TimeFmt.hijri(now.toLocalDate(), prefs.numerals, lang, locale, prefs.hijriOffsetDays, prefs.hijriCalendar), style = small.copy(color = NoorPalette.Gold300))
        }
    }
}

@Composable
fun AnalogClock(now: ZonedDateTime, size: Dp, color: Color, minimal: Boolean, showSeconds: Boolean, modifier: Modifier = Modifier) {
    val gold = NoorPalette.Gold300
    // The seconds hand sweeps continuously (no ticking); only this Canvas redraws each frame.
    val sweep = app.noor.ui.util.rememberSweepClock(showSeconds)
    Canvas(modifier.width(size).aspectRatio(1f)) {
        val r = min(this.size.width, this.size.height) / 2
        val c = center
        if (!minimal) {
            drawCircle(color.copy(alpha = 0.08f), r)
            drawCircle(color.copy(alpha = 0.35f), r, style = Stroke(r * 0.012f))
            drawStar8(c, r * 0.16f, gold.copy(alpha = 0.55f), r * 0.012f)
        }
        for (i in 0 until 60) {
            val major = i % 5 == 0
            if (minimal && !major) continue
            val a = i * PI / 30 - PI / 2
            val inner = if (major) r * 0.84f else r * 0.9f
            drawLine(
                color.copy(alpha = if (major) 0.9f else 0.35f),
                Offset(c.x + (inner * cos(a)).toFloat(), c.y + (inner * sin(a)).toFloat()),
                Offset(c.x + (r * 0.95f * cos(a)).toFloat(), c.y + (r * 0.95f * sin(a)).toFloat()),
                strokeWidth = if (major) r * 0.025f else r * 0.01f,
                cap = StrokeCap.Round,
            )
        }
        val h = (now.hour % 12) + now.minute / 60f
        val sec = if (showSeconds) app.noor.ui.util.secondsOfMinute(sweep.value) else now.second.toFloat()
        // Before the once-a-second time update lands, keep the minute hand from stepping back.
        val minute = if (showSeconds && sec < now.second) (now.minute + 1) % 60 else now.minute
        val m = minute + sec / 60f
        rotate(h * 30f, c) { drawLine(color, c, Offset(c.x, c.y - r * 0.5f), r * 0.06f, StrokeCap.Round) }
        rotate(m * 6f, c) { drawLine(color, c, Offset(c.x, c.y - r * 0.74f), r * 0.035f, StrokeCap.Round) }
        if (showSeconds) rotate(sec * 6f, c) {
            drawLine(gold, Offset(c.x, c.y + r * 0.18f), Offset(c.x, c.y - r * 0.86f), r * 0.014f, StrokeCap.Round)
            drawCircle(gold, r * 0.035f, Offset(c.x, c.y + r * 0.16f)) // counterweight
        }
        drawCircle(gold, r * 0.04f, c)
    }
}

/** Compact time label used on prayer rows / pills. */
@Composable
fun TimeLabel(t: ZonedDateTime, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleMedium, color: Color = MaterialTheme.colorScheme.onSurface) {
    val lang = currentLanguage()
    Text(TimeFmt.shortTime(t, is24Hour(null), lang, currentLocale()), modifier = modifier, style = style, color = color)
}
