package app.noor.platform.wallpaper

import android.content.Context
import android.content.res.Configuration
import app.noor.R
import app.noor.ui.util.iconName
import app.noor.ui.util.stateRes
import app.noor.ui.util.titleRes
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
            crown = if (s.lockNameCrown) {
                // Same Name as the Night Clock: changes on the hour (the live wallpaper redraws each minute).
                val n = app.noor.domain.names.AsmaUlHusna.forEpochMinute((now.toEpochSecond() + now.offset.totalSeconds) / 60)
                ReminderOverlayRenderer.Crown(n.arabic, n.meaning(lang), rtl = lang != "en")
            } else null,
            clock = s.clock.position,
        )
    }

    /**
     * Everything the Night Clock (screensaver + Ambient mode) shows. Unlike [build] it does not depend
     * on the lock-screen overlay switch; what it shows follows the Night clock settings (AodPreferences).
     */
    suspend fun nightClock(now: ZonedDateTime = ZonedDateTime.now()): NightClock {
        val s = settings.current()
        val aod = s.aod
        val tl = s.content.translationLanguage
        val lang = s.lockTextLanguage.resolve(tl)
        val numerals = s.clock.numerals
        fun digits(x: String) = Numerals.apply(x, numerals, lang)
        val is24 = s.clock.use24Hour ?: android.text.format.DateFormat.is24HourFormat(context)
        val clock = DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.US).format(now)
        val date = if (aod.showDate) DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale(lang)).format(now) else null
        val hijri = if (aod.showHijri) {
            val h = app.noor.data.hijri.HijriDates.resolve(now.toLocalDate(), s.clock.hijriCalendar, s.clock.hijriOffsetDays)
            "${h.day} ${app.noor.data.hijri.HijriDates.monthName(h.month, lang)} ${h.year}${app.noor.data.hijri.HijriDates.yearSuffix(lang)}"
        } else null

        // Prayer: the ongoing period plus the whole day as a strip (and as marks on the analog dial).
        val res = localized(lang)
        val day = now.toLocalDate()
        val today = if (aod.showNextPrayer) prayers.schedule(day) else null
        val current = today?.let { PrayerTimeCalculator.currentPrayer(it, prayers.schedule(day.plusDays(1)), now.toInstant(), prayers.schedule(day.minusDays(1))) }
        val prayer = if (aod.showNextPrayer) prayerPanel(now, lang, numerals, s.clock.use24Hour, live = true) else null
        val strip = today?.times.orEmpty().filter { it.name != PrayerName.SUNRISE }.map { t ->
            NightPrayer(
                name = res.getString(label(t.name)),
                time = digits(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.US).format(t.time)),
                minuteOfDay = t.time.hour * 60 + t.time.minute,
                current = current?.name == t.name,
            )
        }
        val window = current?.let {
            val start = it.start.withZoneSameInstant(now.zone)
            val minutes = Duration.between(it.start, it.end).toMinutes().toInt().coerceIn(0, 720)
            (start.hour * 60 + start.minute) to minutes
        }

        var arabic: String? = null
        var translation: String? = null
        var reference: String? = null
        var arabicFont = s.quoteFonts.quran
        if (aod.showReminder) {
            content.observeActiveContent().first()?.content?.let { c ->
                arabicFont = if (c.type == app.noor.domain.model.ContentType.QURAN) s.quoteFonts.quran else s.quoteFonts.hadith
                val t = c.translation(tl)?.text?.takeIf { tl != ContentLanguage.ARABIC }
                // Never cut sacred text: drop the Arabic for long items, and show only the reference if
                // even the translation is too long for a glanceable screen (same rule as the lock card).
                translation = t?.takeIf { it.length <= 300 }
                arabic = c.arabicForDisplay.takeIf { s.content.showArabic && it.length <= 200 && (t == null || t.length <= 160) }
                if (arabic == null && translation == null && tl == ContentLanguage.ARABIC && c.arabicForDisplay.length <= 300) arabic = c.arabicForDisplay
                reference = WallpaperRepositoryImpl.referenceLabel(c, tl)
            }
        }

        val epochMinute = now.toEpochSecond() / 60
        // Local wall-clock minutes, so the Name changes exactly on the hour (also in +5:30-style zones).
        val localMinute = (now.toEpochSecond() + now.offset.totalSeconds) / 60
        val name = if (aod.showNames) app.noor.domain.names.AsmaUlHusna.forEpochMinute(localMinute) else null
        return NightClock(
            time = digits(clock),
            hourText = digits(DateTimeFormatter.ofPattern(if (is24) "HH" else "hh", Locale.US).format(now)),
            minuteText = digits(DateTimeFormatter.ofPattern("mm", Locale.US).format(now)),
            amPm = if (is24) null else DateTimeFormatter.ofPattern("a", Locale(lang)).format(now),
            hour = now.hour,
            minute = now.minute,
            date = date?.let { digits(it) },
            hijri = hijri?.let { digits(it) },
            prayer = prayer,
            prayers = strip,
            windowStartMinute = window?.first,
            windowMinutes = window?.second,
            arabic = arabic,
            arabicFont = arabicFont,
            translation = translation,
            translationFont = if (tl == ContentLanguage.URDU) s.quoteFonts.urdu else s.quoteFonts.english,
            translationRtl = tl == ContentLanguage.URDU,
            reference = reference,
            name = name,
            nameMeaning = name?.meaning(lang),
            nameNumber = name?.let { digits("${it.number} / 99") },
            dialNumerals = (listOf(12) + (1..11)).map { digits(it.toString()) },
            rtl = lang != "en",
            amoled = aod.amoledBlack,
            showBattery = aod.showBattery,
            mode = aod.mode,
            digitalStyle = aod.digitalStyle,
            dialStyle = aod.dialStyle,
            color = aod.color,
            size = aod.size,
            secondsHand = aod.secondsHand,
            epochMinute = epochMinute,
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
        // Between sunrise and Dhuhr: Ishraq / Chasht, or "Next" in the makruh stretches (never "Sunrise").
        val cd = if (live) countdown(current.remaining(now.toInstant()), res, lang, numerals) else null
        return PrayerPanel(
            label = res.getString(current.stateRes()),
            name = res.getString(current.titleRes()),
            icon = icon(current.iconName),
            range = if (current.upcoming) res.getString(R.string.prayer_starts, time(current.end)) else "${time(current.start)} – ${time(current.end)}",
            progress = if (live) current.progress(now.toInstant()) else null,
            countdown = if (current.upcoming) cd?.let { res.getString(R.string.prayer_in, it) } else cd,
            countdownCaption = if (live && !current.upcoming) res.getString(R.string.lock_left_word) else null,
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

/** Night Clock content, already localized and formatted. */
data class NightClock(
    val time: String,
    /** Two-digit hour and minute on their own, for the stacked face. */
    val hourText: String,
    val minuteText: String,
    val amPm: String?,
    val hour: Int,
    val minute: Int,
    /** Weekday and date, or null when switched off. */
    val date: String?,
    val hijri: String?,
    val prayer: PrayerPanel?,
    /** Fajr … Isha for today (sunrise excluded). */
    val prayers: List<NightPrayer>,
    /** The ongoing prayer period, as minute-of-day start and length (for the arc on the analog dial). */
    val windowStartMinute: Int?,
    val windowMinutes: Int?,
    val arabic: String?,
    val arabicFont: app.noor.ui.theme.QuoteFont,
    val translation: String?,
    val translationFont: app.noor.ui.theme.QuoteFont,
    val translationRtl: Boolean,
    val reference: String?,
    val name: app.noor.domain.names.AllahName?,
    val nameMeaning: String?,
    val nameNumber: String?,
    /** "12", "1", "2" … "11" in the user's digits (index = hour position on the dial). */
    val dialNumerals: List<String>,
    val rtl: Boolean,
    val amoled: Boolean,
    /** Show the phone's battery level in a corner. */
    val showBattery: Boolean = true,
    val mode: app.noor.domain.model.NightClockMode = app.noor.domain.model.NightClockMode.AUTO,
    val digitalStyle: app.noor.domain.model.NightDigitalStyle = app.noor.domain.model.NightDigitalStyle.THIN,
    val dialStyle: app.noor.domain.model.NightDialStyle = app.noor.domain.model.NightDialStyle.ISLAMIC,
    val color: app.noor.domain.model.NightColor = app.noor.domain.model.NightColor.GOLD,
    val size: app.noor.domain.model.NightClockSize = app.noor.domain.model.NightClockSize.MEDIUM,
    val secondsHand: Boolean = false,
    val epochMinute: Long,
)

data class NightPrayer(val name: String, val time: String, val minuteOfDay: Int, val current: Boolean)
