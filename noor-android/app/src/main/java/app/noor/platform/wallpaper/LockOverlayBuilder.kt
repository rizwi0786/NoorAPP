package app.noor.platform.wallpaper

import android.content.Context
import android.content.res.Configuration
import app.noor.R
import app.noor.data.prefs.SettingsRepository
import app.noor.data.repository.WallpaperRepositoryImpl
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.Numerals
import app.noor.domain.model.PrayerName
import app.noor.domain.prayer.PrayerTimeCalculator
import app.noor.domain.repository.ContentRepository
import app.noor.domain.repository.PrayerRepository
import app.noor.ui.util.TimeFmt
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds what NOOR draws on the lock screen: the active reminder, the Hijri date and the
 * current/next prayer. Shared by the static lock wallpaper and the live wallpaper so both look the same.
 * Text for these lines follows the user's translation language (same as the reminder card).
 */
@Singleton
class LockOverlayBuilder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val content: ContentRepository,
    private val prayers: PrayerRepository,
) {
    /**
     * @param live true for the live wallpaper (redrawn every minute while visible), which can show a
     *             countdown; static wallpapers omit it because it would go stale.
     */
    suspend fun build(live: Boolean, now: ZonedDateTime = ZonedDateTime.now()): ReminderOverlayRenderer.Overlay? {
        val s = settings.current()
        if (!s.lockReminderOverlay) return null
        val active = content.observeActiveContent().first()?.content ?: return null
        val tl = s.content.translationLanguage
        val lang = s.lockTextLanguage.resolve(tl)
        val hijri = if (s.clock.showHijriDate) {
            val h = app.noor.data.hijri.HijriDates.resolve(now.toLocalDate(), s.clock.hijriCalendar, s.clock.hijriOffsetDays)
            fun digits(x: String) = Numerals.apply(x, s.clock.numerals, lang)
            ReminderOverlayRenderer.HijriHeader(
                day = digits(h.day.toString()),
                month = app.noor.data.hijri.HijriDates.monthName(h.month, lang),
                year = digits(h.year.toString()) + app.noor.data.hijri.HijriDates.yearSuffix(lang),
                rtl = lang != "en",
            )
        } else null
        return ReminderOverlayRenderer.Overlay(
            content = active,
            translationLanguage = tl,
            showArabic = s.content.showArabic,
            referenceLabel = WallpaperRepositoryImpl.referenceLabel(active, tl),
            hijri = hijri,
            glass = s.lockGlass,
            fonts = s.quoteFonts,
            prayer = if (s.preview.showPrayer) prayerPanel(now, lang, s.clock.numerals, s.clock.use24Hour, live) else null,
        )
    }

    private suspend fun prayerPanel(now: ZonedDateTime, lang: String, numerals: ClockNumerals, use24: Boolean?, live: Boolean): PrayerPanel? {
        val date = now.toLocalDate()
        val today = prayers.schedule(date) ?: return null
        val current = PrayerTimeCalculator.currentPrayer(
            today, prayers.schedule(date.plusDays(1)), now.toInstant(), prayers.schedule(date.minusDays(1)),
        ) ?: return null
        val res = localized(lang)
        val is24 = use24 ?: android.text.format.DateFormat.is24HourFormat(context)
        fun time(t: ZonedDateTime) = formatTime(t, is24, lang, numerals)
        val sun = prayers.sunTimes(date)
        return PrayerPanel(
            label = res.getString(R.string.lock_now),
            name = res.getString(label(current.name)),
            icon = icon(current.name),
            range = "${time(current.start)} – ${time(current.end)}",
            progress = if (live) current.progress(now.toInstant()) else null,
            countdown = if (live) countdown(current.remaining(now.toInstant()), res, lang, numerals) else null,
            countdownCaption = if (live) res.getString(R.string.lock_left_word) else null,
            sunrise = sun?.let { res.getString(R.string.prayer_sunrise) + "  " + time(it.sunrise) },
            sunset = sun?.let { res.getString(R.string.sun_sunset) + "  " + time(it.sunset) },
            rtl = lang != "en",
        )
    }

    private fun icon(p: PrayerName): SkyIcon = when (p) {
        PrayerName.FAJR -> SkyIcon.DAWN
        PrayerName.SUNRISE -> SkyIcon.SUNRISE
        PrayerName.DHUHR -> SkyIcon.SUN
        PrayerName.ASR -> SkyIcon.AFTERNOON
        PrayerName.MAGHRIB -> SkyIcon.SUNSET
        PrayerName.ISHA -> SkyIcon.MOON
    }

    private fun countdown(d: Duration, res: android.content.res.Resources, lang: String, numerals: ClockNumerals): String {
        val mins = d.toMinutes().coerceAtLeast(0)
        val text = if (mins >= 60) String.format(Locale.US, res.getString(R.string.cd_hm), mins / 60, mins % 60)
        else String.format(Locale.US, res.getString(R.string.cd_m), mins)
        return Numerals.apply(text, numerals, lang)
    }

    /** "3:45 PM" / "٣:٤٥ م" / "۳:۴۵ PM" — digits follow the numerals setting, AM/PM the label language. */
    private fun formatTime(t: ZonedDateTime, is24: Boolean, lang: String, numerals: ClockNumerals): String {
        val digits = DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.US).format(t)
        val text = if (is24) digits else digits + " " + DateTimeFormatter.ofPattern("a", Locale(lang)).format(t)
        return Numerals.apply(text, numerals, lang)
    }

    private fun localized(lang: String): android.content.res.Resources {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale(lang)) }
        return context.createConfigurationContext(config).resources
    }

    private fun label(p: PrayerName): Int = when (p) {
        PrayerName.FAJR -> R.string.prayer_fajr
        PrayerName.SUNRISE -> R.string.prayer_sunrise
        PrayerName.DHUHR -> R.string.prayer_dhuhr
        PrayerName.ASR -> R.string.prayer_asr
        PrayerName.MAGHRIB -> R.string.prayer_maghrib
        PrayerName.ISHA -> R.string.prayer_isha
    }
}
