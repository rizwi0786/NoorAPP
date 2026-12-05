package app.noor.ui.util

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.Numerals
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale

/** Current app UI language ("en", "ar", "ur"). */
@Composable
fun currentLanguage(): String = LocalConfiguration.current.locales[0].language

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/**
 * System time, ticking while composed (lifecycle-bound; no background work, no network time).
 * Reads [ZoneId.systemDefault] on every tick so timezone changes apply immediately.
 */
@Composable
fun rememberNow(withSeconds: Boolean = true): State<ZonedDateTime> {
    val state = remember { mutableStateOf(ZonedDateTime.now(ZoneId.systemDefault())) }
    LaunchedEffect(withSeconds) {
        while (true) {
            val now = ZonedDateTime.now(ZoneId.systemDefault())
            state.value = now
            val millis = System.currentTimeMillis()
            val wait = if (withSeconds) 1000 - (millis % 1000) else 60_000 - (millis % 60_000)
            delay(wait.coerceAtLeast(16))
        }
    }
    return state
}

/**
 * Milliseconds since the epoch, updated on every display frame (at most [maxFps] times a second) while
 * [enabled]: drives a continuously sweeping seconds hand. Read it inside a draw lambda so only the
 * drawing is repeated, not the composition.
 */
@Composable
fun rememberSweepClock(enabled: Boolean, maxFps: Int = 60): State<Long> {
    val state = remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(enabled, maxFps) {
        if (!enabled) return@LaunchedEffect
        val minGap = 1000L / maxFps.coerceIn(1, 120)
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameMillis { }
            val now = System.currentTimeMillis()
            if (now - last >= minGap - 2) { state.value = now; last = now }
        }
    }
    return state
}

/** Seconds into the current minute (0 until 60, with fractions) for [epochMillis] in the device time zone. */
fun secondsOfMinute(epochMillis: Long): Float {
    val offset = java.util.TimeZone.getDefault().getOffset(epochMillis)
    return (((epochMillis + offset) % 60_000L + 60_000L) % 60_000L) / 1000f
}

@Composable
fun is24Hour(override: Boolean?): Boolean {
    val ctx = LocalContext.current
    return override ?: DateFormat.is24HourFormat(ctx)
}

object TimeFmt {
    fun time(t: ZonedDateTime, use24: Boolean, withSeconds: Boolean, numerals: ClockNumerals, lang: String, locale: Locale): Pair<String, String?> {
        val pattern = when {
            use24 && withSeconds -> "HH:mm:ss"
            use24 -> "HH:mm"
            withSeconds -> "h:mm:ss"
            else -> "h:mm"
        }
        val main = Numerals.apply(DateTimeFormatter.ofPattern(pattern, Locale.US).format(t), numerals, lang)
        val ampm = if (use24) null else DateTimeFormatter.ofPattern("a", locale).format(t)
        return main to ampm
    }

    fun shortTime(t: ZonedDateTime, use24: Boolean, lang: String, locale: Locale): String {
        val p = if (use24) "HH:mm" else "h:mm a"
        return Numerals.apply(DateTimeFormatter.ofPattern(p, locale).withDecimalStyle(DecimalStyle.STANDARD).format(t), ClockNumerals.LOCALE, lang)
    }

    fun date(t: ZonedDateTime, weekday: Boolean, numerals: ClockNumerals, lang: String, locale: Locale): String {
        val p = if (weekday) "EEEE, d MMMM" else "d MMMM yyyy"
        return Numerals.apply(DateTimeFormatter.ofPattern(p, locale).withDecimalStyle(DecimalStyle.STANDARD).format(t), numerals, lang)
    }

    /**
     * Hijri date in the user's chosen calendar, after their moon-sighting adjustment.
     * See [app.noor.data.hijri.HijriDates] for how each calendar is resolved.
     */
    fun hijri(
        date: LocalDate,
        numerals: ClockNumerals,
        lang: String,
        @Suppress("UNUSED_PARAMETER") locale: Locale,
        offsetDays: Int,
        calendar: app.noor.domain.hijri.HijriCalendar,
    ): String {
        val h = app.noor.data.hijri.HijriDates.resolve(date, calendar, offsetDays)
        val text = "${h.day} ${app.noor.data.hijri.HijriDates.monthName(h.month, lang)} ${h.year}" + app.noor.data.hijri.HijriDates.yearSuffix(lang)
        return Numerals.apply(text, numerals, lang)
    }

    fun countdown(d: Duration, lang: String): String {
        val total = d.seconds.coerceAtLeast(0)
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        val text = if (h > 0) "%d:%02d:%02d".format(Locale.US, h, m, s) else "%02d:%02d".format(Locale.US, m, s)
        return Numerals.apply(text, ClockNumerals.LOCALE, lang)
    }

    fun digits(text: String, lang: String) = Numerals.apply(text, ClockNumerals.LOCALE, lang)
}
