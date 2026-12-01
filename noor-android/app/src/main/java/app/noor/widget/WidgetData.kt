package app.noor.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.glance.appwidget.updateAll
import app.noor.background.RotationCoordinator
import app.noor.data.prefs.SettingsRepository
import app.noor.data.repository.WallpaperRepositoryImpl
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import app.noor.domain.model.ReligiousContent
import app.noor.domain.prayer.PrayerTimeCalculator
import app.noor.domain.repository.ContentRepository
import app.noor.domain.repository.PrayerRepository
import app.noor.ui.util.TimeFmt
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun settings(): SettingsRepository
    fun content(): ContentRepository
    fun prayers(): PrayerRepository
    fun coordinator(): RotationCoordinator
    fun wallpapers(): WallpaperRepositoryImpl
}

fun Context.widgetDeps(): WidgetEntryPoint = EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

/** Snapshot of everything the widgets show, loaded once per widget update. */
data class WidgetData(
    val uiLang: String,
    val hijri: String,
    val gregorian: String,
    val content: ReligiousContent?,
    val translation: ContentLanguage,
    val showArabic: Boolean,
    val reference: String?,
    val times: List<PrayerTime>,
    /** The ongoing prayer (e.g. Dhuhr between Dhuhr and Asr) with its start and end. */
    val current: app.noor.domain.model.CurrentPrayer?,
    /** Context whose resources use the chosen lock-screen/widget language. */
    val ctx: Context,
    val numerals: ClockNumerals,
    val locationLabel: String?,
    val is24: Boolean,
    val hijriDay: String,
    val hijriMonth: String,
    val hijriYear: String,
    val gregorianShort: String,
) {
    /** Time digits for the dot-matrix display (always Latin digits) and the AM/PM marker if 12-hour. */
    fun dotTime(t: ZonedDateTime): Pair<String, String?> {
        val digits = java.time.format.DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.US).format(t)
        val ampm = if (is24) null else java.time.format.DateTimeFormatter.ofPattern("a", Locale(uiLang)).format(t)
        return digits to ampm
    }

    fun time(t: ZonedDateTime): String {
        val digits = java.time.format.DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.US).format(t)
        val text = if (is24) digits else digits + " " + java.time.format.DateTimeFormatter.ofPattern("a", Locale(uiLang)).format(t)
        return app.noor.domain.model.Numerals.apply(text, numerals, uiLang)
    }

    fun isCurrent(p: PrayerTime): Boolean = current?.let { it.name == p.name && it.start.toInstant() == p.time.toInstant() } == true

    val translationText: String?
        get() = content?.translation(translation)?.text?.takeIf { translation != ContentLanguage.ARABIC }

    companion object {
        suspend fun load(context: Context): WidgetData {
            val d = context.widgetDeps()
            runCatching { d.content().ensureSeeded() }
            val s = d.settings().current()
            val uiLang = s.lockTextLanguage.code ?: context.resources.configuration.locales[0].language
            val ctx = context.createConfigurationContext(
                android.content.res.Configuration(context.resources.configuration).apply { setLocale(Locale(uiLang)) },
            )
            val locale = Locale(uiLang)
            val now = ZonedDateTime.now()
            val hd = app.noor.data.hijri.HijriDates.resolve(now.toLocalDate(), s.clock.hijriCalendar, s.clock.hijriOffsetDays)
            val active = runCatching { d.content().observeActiveContent().first()?.content }.getOrNull()
            val today = runCatching { d.prayers().schedule(LocalDate.now()) }.getOrNull()
            val tomorrow = runCatching { d.prayers().schedule(LocalDate.now().plusDays(1)) }.getOrNull()
            val yesterday = runCatching { d.prayers().schedule(LocalDate.now().minusDays(1)) }.getOrNull()
            val current = today?.let { PrayerTimeCalculator.currentPrayer(it, tomorrow, Instant.now(), yesterday) }
            return WidgetData(
                uiLang = uiLang,
                hijri = TimeFmt.hijri(now.toLocalDate(), s.clock.numerals, uiLang, locale, s.clock.hijriOffsetDays, s.clock.hijriCalendar),
                gregorian = TimeFmt.date(now, true, ClockNumerals.LOCALE, uiLang, locale),
                content = active,
                translation = s.content.translationLanguage,
                showArabic = s.content.showArabic,
                reference = active?.let { WallpaperRepositoryImpl.referenceLabel(it, s.content.translationLanguage) },
                times = today?.times.orEmpty(),
                current = current,
                ctx = ctx,
                numerals = s.clock.numerals,
                locationLabel = s.location?.label,
                is24 = s.clock.use24Hour ?: DateFormat.is24HourFormat(context),
                hijriDay = hd.day.toString(),
                hijriMonth = app.noor.data.hijri.HijriDates.monthName(hd.month, uiLang),
                hijriYear = app.noor.domain.model.Numerals.apply(hd.year.toString(), s.clock.numerals, uiLang) + app.noor.data.hijri.HijriDates.yearSuffix(uiLang),
                gregorianShort = app.noor.domain.model.Numerals.apply(
                    java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", locale).withDecimalStyle(java.time.format.DecimalStyle.STANDARD).format(now),
                    s.clock.numerals, uiLang,
                ),
            )
        }
    }
}

/** Refreshes every NOOR widget and arms an inexact alarm for the next prayer boundary. */
object NoorWidgets {
    suspend fun updateAll(context: Context) {
        // Generic (Material You)
        runCatching { VerseWidget().updateAll(context) }
        runCatching { NextPrayerWidget().updateAll(context) }
        runCatching { PrayerTimesWidget().updateAll(context) }
        runCatching { HijriDateWidget().updateAll(context) }
        runCatching { DashboardWidget().updateAll(context) }
        // Special styles
        runCatching { TransparentVerseWidget().updateAll(context) }
        runCatching { DotNextPrayerWidget().updateAll(context) }
        runCatching { DotHijriWidget().updateAll(context) }
        runCatching { DotDashboardWidget().updateAll(context) }
        runCatching { scheduleNextBoundary(context) }
    }

    fun updateAllAsync(context: Context) {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { updateAll(context.applicationContext) }
    }

    /** At each prayer time (and forenoon boundary): widgets advance to the next prayer and a static lock wallpaper re-renders its prayer line. */
    private suspend fun scheduleNextBoundary(context: Context) {
        val prayers = context.widgetDeps().prayers()
        val today = prayers.schedule(LocalDate.now()) ?: return
        val tomorrow = prayers.schedule(LocalDate.now().plusDays(1))
        // Also the Ishraq / Chasht / Dahwa-e-Kubra boundaries, so the forenoon period stays current.
        val forenoon = listOfNotNull(today, tomorrow).mapNotNull { PrayerTimeCalculator.forenoon(it) }
            .flatMap { listOf(it.ishraq, it.chasht, it.dahwaKubra) }
        val next = (today.times.map { it.time } + tomorrow?.times.orEmpty().map { it.time } + forenoon)
            .map { it.toInstant() }
            .filter { it.isAfter(Instant.now()) }
            .minOrNull() ?: return
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, 7101, Intent(context, WidgetTickReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Inexact window (no exact-alarm permission): at most ~1 minute late.
        alarm.setWindow(AlarmManager.RTC, next.toEpochMilli() + 15_000, 60_000, pi)
    }
}

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(8_000) {
                    runCatching { context.widgetDeps().wallpapers().refreshLockReminder() }
                    NoorWidgets.updateAll(context.applicationContext)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
