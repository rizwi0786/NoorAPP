package app.noor.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import app.noor.background.RotationCoordinator
import app.noor.data.hijri.HijriDates
import app.noor.data.hijri.Occasions
import app.noor.data.hijri.UpcomingOccasion
import app.noor.data.prayer.PrayerLogRepository
import app.noor.data.prefs.SettingsRepository
import app.noor.data.repository.WallpaperRepositoryImpl
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.CurrentPrayer
import app.noor.domain.model.Forenoon
import app.noor.domain.model.Numerals
import app.noor.domain.model.PrayerTime
import app.noor.domain.model.ReligiousContent
import app.noor.domain.names.AllahName
import app.noor.domain.names.AsmaUlHusna
import app.noor.domain.prayer.PrayerStreak
import app.noor.domain.prayer.PrayerTimeCalculator
import app.noor.domain.prayer.TrackerDay
import app.noor.domain.repository.ContentRepository
import app.noor.domain.repository.PrayerRepository
import app.noor.ui.theme.QuoteFontPrefs
import app.noor.ui.util.TimeFmt
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun settings(): SettingsRepository
    fun content(): ContentRepository
    fun prayers(): PrayerRepository
    fun coordinator(): RotationCoordinator
    fun wallpapers(): WallpaperRepositoryImpl
    fun prayerLog(): PrayerLogRepository
}

fun Context.widgetDeps(): WidgetEntryPoint = EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

/** The Qibla from the saved place: degrees from true north, kilometres to the Kaaba, and the place's name. */
data class QiblaInfo(val bearing: Double, val distanceKm: Int, val place: String)

/** Snapshot of everything the widgets show, loaded once per widget update. */
data class WidgetData(
    /** Language of the widgets' labels: "en", "ar" or "ur". */
    val uiLang: String,
    /** Context whose resources use that language. */
    val ctx: Context,
    val numerals: ClockNumerals,
    val is24: Boolean,
    val now: ZonedDateTime,
    /** Corner radius of the card, dp: the phone's own widget radius where it has one. */
    val radius: Float,
    // Reminder
    val content: ReligiousContent?,
    val favourite: Boolean,
    val translation: ContentLanguage,
    val showArabic: Boolean,
    val reference: String?,
    val fonts: QuoteFontPrefs,
    // Prayer
    /** The ongoing prayer (e.g. Dhuhr between Dhuhr and Asr) with its start and end. */
    val current: CurrentPrayer?,
    /** The prayer that comes after it. */
    val after: PrayerTime?,
    /** Today's five prayers and which are ticked; null until a location is set. */
    val tracker: TrackerDay?,
    // Dates
    val hijri: String,
    val hijriDay: String,
    val hijriMonth: String,
    val hijriYear: String,
    /** Day of the lunar month, for the moon's phase. */
    val moonDay: Int,
    val gregorianShort: String,
    val occasion: UpcomingOccasion?,
    /** The Name of Allah for this hour (the same one as the lock screen's medallion). */
    val name: AllahName,
    /** Ramadan mode: "Iftar 5:24 PM" while fasting, "Suhoor ends 5:37 AM" at night; null when the mode is off. */
    val fastLine: (WidgetData.() -> String?)? = null,
    /** Null until a location is set. */
    val qibla: QiblaInfo? = null,
) {
    val rtl: Boolean get() = uiLang == "ar" || uiLang == "ur"

    fun digits(text: String): String = Numerals.apply(text, numerals, uiLang)

    /** "5:21 AM", or "05:21" in 24-hour time. */
    fun time(t: ZonedDateTime): String {
        val digits = DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.US).format(t)
        val text = digits(if (is24) digits else digits + " " + DateTimeFormatter.ofPattern("a", Locale(uiLang)).format(t))
        // Urdu writes AM and PM in Latin letters. Inside right-to-left text that would come out as
        // "AM 4:18", so the time is kept together as one left-to-right piece (a Unicode isolate).
        return if (rtl && text.any { it in 'A'..'Z' || it in 'a'..'z' }) "\u2066" + text + "\u2069" else text
    }

    /** "5:21": the time without AM/PM, for narrow columns. */
    fun clock(t: ZonedDateTime): String = digits(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.US).format(t))

    fun isCurrent(p: PrayerTime): Boolean = current?.let { it.name == p.name && it.start.toInstant() == p.time.toInstant() } == true

    val translationText: String?
        get() = content?.translation(translation)?.text?.takeIf { translation != ContentLanguage.ARABIC }

    companion object {
        suspend fun load(context: Context): WidgetData {
            val d = context.widgetDeps()
            runCatching { d.content().ensureSeeded() }
            val s = d.settings().current()
            val uiLang = (s.lockTextLanguage.code ?: context.resources.configuration.locales[0].language).let { if (it == "ar" || it == "ur") it else "en" }
            val ctx = context.createConfigurationContext(
                android.content.res.Configuration(context.resources.configuration).apply { setLocale(Locale(uiLang)) },
            )
            val locale = Locale(uiLang)
            val now = ZonedDateTime.now()
            val date = now.toLocalDate()
            val hd = HijriDates.resolve(date, s.clock.hijriCalendar, s.clock.hijriOffsetDays)
            val active = runCatching { d.content().observeActiveContent().first() }.getOrNull()
            val today = runCatching { d.prayers().schedule(date) }.getOrNull()
            val tomorrow = runCatching { d.prayers().schedule(date.plusDays(1)) }.getOrNull()
            val yesterday = runCatching { d.prayers().schedule(date.minusDays(1)) }.getOrNull()
            val current = today?.let { PrayerTimeCalculator.currentPrayer(it, tomorrow, Instant.now(), yesterday) }
            val coming = (today?.times.orEmpty() + tomorrow?.times.orEmpty()).filter { it.name.isPrayer }
            val after = current?.let { c ->
                val from = coming.filter { !it.time.isBefore(c.end) }
                // Before Dhuhr's time the card already names Dhuhr as what is next; "then" is the one after.
                if (c.forenoon == Forenoon.ZAWAL) from.getOrNull(1) else from.firstOrNull()
            }
            val log = runCatching { d.prayerLog().current() }.getOrDefault(emptyMap())
            fun digits(x: String) = Numerals.apply(x, s.clock.numerals, uiLang)
            return WidgetData(
                uiLang = uiLang,
                ctx = ctx,
                numerals = s.clock.numerals,
                is24 = s.clock.use24Hour ?: DateFormat.is24HourFormat(context),
                now = now,
                radius = cardRadius(context),
                content = active?.content,
                favourite = active?.isFavourite == true,
                translation = s.content.translationLanguage,
                showArabic = s.content.showArabic,
                reference = active?.content?.let { WallpaperRepositoryImpl.referenceLabel(it, s.content.translationLanguage) },
                fonts = s.quoteFonts,
                current = current,
                after = after,
                tracker = today?.let { PrayerStreak.day(now, it, yesterday, log) },
                hijri = TimeFmt.hijri(date, s.clock.numerals, uiLang, locale, s.clock.hijriOffsetDays, s.clock.hijriCalendar),
                hijriDay = digits(hd.day.toString()),
                hijriMonth = HijriDates.monthName(hd.month, uiLang),
                hijriYear = digits(hd.year.toString()) + HijriDates.yearSuffix(uiLang),
                moonDay = hd.day,
                gregorianShort = digits(DateTimeFormatter.ofPattern("EEE, d MMM", locale).withDecimalStyle(DecimalStyle.STANDARD).format(now)),
                occasion = runCatching { Occasions.next(date, s.clock.hijriCalendar, s.clock.hijriOffsetDays) }.getOrNull(),
                name = AsmaUlHusna.forEpochMinute((now.toEpochSecond() + now.offset.totalSeconds) / 60),
                qibla = s.location?.let { QiblaInfo(app.noor.domain.prayer.Qibla.bearing(it.latitude, it.longitude), Math.round(app.noor.domain.prayer.Qibla.distanceKm(it.latitude, it.longitude)).toInt(), it.label) },
                fastLine = today?.takeIf { s.prayer.ramadanMode.active(hd.month) }?.let { app.noor.domain.prayer.Fasting.times(now, it, tomorrow) }?.let { f ->
                    { ctx.getString(if (f.fasting) app.noor.R.string.fast_iftar_at else app.noor.R.string.fast_suhoor_at, time(f.next)) }
                },
            )
        }

        /** Android 12+ gives every widget the same rounded corners; older phones get NOOR's own. */
        private fun cardRadius(context: Context): Float {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 24f
            val r = context.resources
            return runCatching { r.getDimension(android.R.dimen.system_app_widget_background_radius) / r.displayMetrics.density }
                .getOrDefault(24f).coerceIn(16f, 28f)
        }
    }
}

/**
 * Bumped whenever something the widgets show has changed. A widget that is already on screen keeps
 * its Glance session (and the data it loaded) alive for a while, so each one watches this number and
 * loads again when it moves.
 */
internal object WidgetRefresh {
    val version = MutableStateFlow(0)
    fun bump() = version.update { it + 1 }
}

/** Refreshes every NOOR widget and arms the alarms that keep them current. */
object NoorWidgets {
    private fun all(): List<GlanceAppWidget> = listOf(
        VerseWidget(), TransparentVerseWidget(), NextPrayerWidget(), PrayerTimesWidget(),
        HijriDateWidget(), DashboardWidget(), NameWidget(), TasbihWidget(), QiblaWidget(),
    )

    suspend fun updateAll(context: Context) {
        WidgetRefresh.bump()
        all().forEach { w -> runCatching { w.updateAll(context) } }
        runCatching { scheduleNextBoundary(context) }
        runCatching { scheduleNextHour(context) }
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

    /** The Name of Allah widget shows a new Name each hour: wake at the next one, only while it is placed. */
    private suspend fun scheduleNextHour(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, 7102, Intent(context, WidgetTickReceiver::class.java).setAction(WidgetTickReceiver.ACTION_HOUR),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (GlanceAppWidgetManager(context).getGlanceIds(NameWidget::class.java).isEmpty()) {
            alarm.cancel(pi)
            return
        }
        val next = ZonedDateTime.now().truncatedTo(ChronoUnit.HOURS).plusHours(1)
        alarm.setWindow(AlarmManager.RTC, next.toInstant().toEpochMilli() + 5_000, 60_000, pi)
    }
}

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val hourOnly = intent.action == ACTION_HOUR
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(8_000) {
                    if (!hourOnly) runCatching { context.widgetDeps().wallpapers().refreshLockReminder() }
                    NoorWidgets.updateAll(context.applicationContext)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_HOUR = "app.noor.widget.HOUR"
    }
}
