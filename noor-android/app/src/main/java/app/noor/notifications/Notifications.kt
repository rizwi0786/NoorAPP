package app.noor.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.noor.MainActivity
import app.noor.R
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.PrayerName
import app.noor.domain.prayer.PrayerStreak
import app.noor.domain.prayer.StreakNudge
import app.noor.domain.repository.PrayerRepository
import app.noor.ui.navigation.DeepLinks
import app.noor.ui.navigation.Routes
import app.noor.widget.NoorWidgets
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import javax.inject.Singleton

object NotificationChannels {
    const val PRAYER = "noor.prayer"
    const val STREAK = "noor.streak"
    const val BACKGROUND = "noor.background"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(PRAYER, context.getString(R.string.channel_prayer), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_prayer_desc)
            },
        )
        nm.createNotificationChannel(
            // Low importance: it waits in the shade, with no sound and no pop-up.
            NotificationChannel(STREAK, context.getString(R.string.channel_streak), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.channel_streak_desc)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(BACKGROUND, context.getString(R.string.channel_background), NotificationManager.IMPORTANCE_MIN),
        )
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
}

/**
 * Arms the two alarms behind the prayer notifications, each only while it is switched on:
 *  - the opt-in alert at a prayer's time, and
 *  - the evening streak reminder, an hour after Isha begins.
 *
 * Both are *inexact* window alarms (08 §6): no SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM. An alert may
 * arrive up to ~2 minutes late; this is disclosed in Settings.
 */
@Singleton
class PrayerReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prayers: PrayerRepository,
    private val settings: SettingsRepository,
) {
    private val alarm = context.getSystemService(AlarmManager::class.java)

    private fun pending(name: PrayerName?, at: Long, date: LocalDate? = null): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION
            putExtra(EXTRA_PRAYER, name?.name)
            putExtra(EXTRA_AT, at)
            putExtra(EXTRA_DATE, date?.toString())
        }
        return PendingIntent.getBroadcast(context, 7001, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun pendingNudge(): PendingIntent = PendingIntent.getBroadcast(
        context, 7002, Intent(context, PrayerAlarmReceiver::class.java).setAction(ACTION_NUDGE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    suspend fun scheduleNext() {
        val s = settings.current()
        if (s.location == null) {
            cancel(); return
        }
        val zone = runCatching { ZoneId.of(s.location.timezoneId) }.getOrDefault(ZoneId.systemDefault())
        val date = LocalDate.now(zone)
        val today = prayers.schedule(date) ?: return
        val tomorrow = prayers.schedule(date.plusDays(1))
        val now = Instant.now()

        // The next prayer's alert, with the day it belongs to (what its "Prayed" button ticks).
        val next = if (!s.prayer.notificationsEnabled) null else listOfNotNull(today, tomorrow)
            .flatMap { day -> day.times.map { day.date to it } }
            .filter { (_, t) -> t.name.isPrayer && t.name in s.prayer.notifyPrayers && t.time.toInstant().isAfter(now) }
            .minByOrNull { (_, t) -> t.time.toInstant() }
        if (next == null) {
            alarm.cancel(pending(null, 0))
        } else {
            val at = next.second.time.toInstant().toEpochMilli()
            alarm.setWindow(AlarmManager.RTC_WAKEUP, at, 2 * 60_000L, pending(next.second.name, at, next.first))
        }

        // The next evening's streak reminder. It does not wake a sleeping phone: it is there the next
        // time the phone is looked at, and whether it has anything to say is decided only then.
        val nudge = if (!s.prayer.streakReminder) null else listOfNotNull(prayers.schedule(date.minusDays(1)), today, tomorrow)
            .mapNotNull { PrayerStreak.nudgeTime(it)?.toInstant() }
            .filter { it.isAfter(now) }
            .minOrNull()
        if (nudge == null) alarm.cancel(pendingNudge()) else alarm.setWindow(AlarmManager.RTC, nudge.toEpochMilli(), 10 * 60_000L, pendingNudge())
    }

    fun cancel() {
        alarm.cancel(pending(null, 0))
        alarm.cancel(pendingNudge())
    }

    fun showTest() = PrayerNotifications.post(context, PrayerName.DHUHR, System.currentTimeMillis(), test = true)

    companion object {
        const val ACTION = "app.noor.PRAYER_REMINDER"
        const val ACTION_NUDGE = "app.noor.STREAK_REMINDER"
        const val ACTION_MARK = "app.noor.MARK_PRAYED"
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_AT = "at"
        const val EXTRA_DATE = "date"
    }
}

/** The notifications themselves: the alert at a prayer's time, and the evening streak reminder. */
object PrayerNotifications {
    internal const val ID_TEST = 9000
    /** Plus the prayer's ordinal: one alert per prayer, replaced by the next day's. */
    internal const val ID_PRAYER = 9001
    internal const val ID_STREAK = 9020

    fun prayerLabel(context: Context, p: PrayerName): String = context.getString(
        when (p) {
            PrayerName.FAJR -> R.string.prayer_fajr
            PrayerName.SUNRISE -> R.string.prayer_sunrise
            PrayerName.DHUHR -> R.string.prayer_dhuhr
            PrayerName.ASR -> R.string.prayer_asr
            PrayerName.MAGHRIB -> R.string.prayer_maghrib
            PrayerName.ISHA -> R.string.prayer_isha
        },
    )

    /** A tap on the notification opens the Prayer screen, where the tracker is. */
    private fun openPrayer(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(DeepLinks.uri(Routes.PRAYER))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * The "Prayed" button: ticks [prayer] on [date] without opening the app. The day and prayer are
     * also in the link, so every prayer of every day has a button of its own.
     */
    private fun markPrayed(context: Context, prayer: PrayerName, date: LocalDate): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, PrayerAlarmReceiver::class.java)
            .setAction(PrayerReminderScheduler.ACTION_MARK)
            .setData(Uri.parse("noor://mark/$date/${prayer.name}"))
            .putExtra(PrayerReminderScheduler.EXTRA_PRAYER, prayer.name)
            .putExtra(PrayerReminderScheduler.EXTRA_DATE, date.toString()),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** One line of encouragement for each prayer; in Ramadan mode Fajr and Maghrib speak of the fast. */
    internal fun message(context: Context, prayer: PrayerName, fasting: Boolean = false): String = context.getString(
        when (prayer) {
            PrayerName.FAJR -> if (fasting) R.string.notif_msg_fajr_fast else R.string.notif_msg_fajr
            PrayerName.SUNRISE -> R.string.notif_msg_sunrise
            PrayerName.DHUHR -> R.string.notif_msg_dhuhr
            PrayerName.ASR -> R.string.notif_msg_asr
            PrayerName.MAGHRIB -> if (fasting) R.string.notif_msg_maghrib_fast else R.string.notif_msg_maghrib
            PrayerName.ISHA -> R.string.notif_msg_isha
        },
    )

    /**
     * "Asr time", a line for that prayer, and under it [detail] (how long its time lasts, the day's
     * tally and the streak) or, when that is not known, the time itself. It has a "Prayed" button
     * when [date] (the day that prayer belongs to) is known.
     */
    fun post(context: Context, prayer: PrayerName, at: Long, date: LocalDate? = null, test: Boolean = false, detail: String? = null, fasting: Boolean = false) {
        NotificationChannels.ensure(context)
        if (!NotificationChannels.canPost(context)) return
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
        val title = if (test) context.getString(R.string.notif_test_title) else context.getString(R.string.notif_prayer_title, prayerLabel(context, prayer))
        val b = NotificationCompat.Builder(context, NotificationChannels.PRAYER)
            .setSmallIcon(R.drawable.ic_noor_notification)
            .setContentTitle(title)
            .setContentText(message(context, prayer, fasting))
            .setStyle(NotificationCompat.BigTextStyle().bigText(message(context, prayer, fasting) + "\n" + (detail ?: context.getString(R.string.notif_prayer_body, time))))
            .setContentIntent(openPrayer(context))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        if (!test && date != null && prayer.isPrayer) b.addAction(0, context.getString(R.string.notif_prayed), markPrayed(context, prayer, date))
        @Suppress("MissingPermission") // checked in canPost()
        NotificationManagerCompat.from(context).notify(if (test) ID_TEST else ID_PRAYER + prayer.ordinal, b.build())
    }

    /**
     * The evening reminder: which prayers of the day are not ticked yet and the run they would keep.
     * With one prayer left it carries the "Prayed" button. It leaves by itself after [endsIn] ms,
     * when the tracker moves on to the next day.
     */
    fun postStreak(context: Context, nudge: StreakNudge, endsIn: Long? = null) {
        NotificationChannels.ensure(context)
        if (!NotificationChannels.canPost(context)) return
        val one = nudge.missing.singleOrNull()
        val title = when {
            // Isha's time runs until Fajr; the others have ended by the evening.
            one != null && one.name == PrayerName.ISHA -> context.getString(R.string.streak_nudge_open, prayerLabel(context, one.name))
            one != null -> context.getString(R.string.streak_nudge_one, prayerLabel(context, one.name))
            nudge.missing.size == 2 -> context.getString(R.string.streak_nudge_two)
            else -> context.getString(R.string.streak_nudge_few, nudge.missing.size)
        }
        val text = if (nudge.streak > 0) {
            context.getString(R.string.streak_nudge_keep, context.getString(R.string.widget_streak, nudge.streak))
        } else {
            context.getString(R.string.streak_nudge_start)
        }
        val b = NotificationCompat.Builder(context, NotificationChannels.STREAK)
            .setSmallIcon(R.drawable.ic_noor_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openPrayer(context))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        if (endsIn != null && endsIn > 0) b.setTimeoutAfter(endsIn)
        if (one != null) b.addAction(0, context.getString(R.string.notif_prayed), markPrayed(context, one.name, nudge.date))
        @Suppress("MissingPermission") // checked in canPost()
        NotificationManagerCompat.from(context).notify(ID_STREAK, b.build())
    }

    fun cancelPrayer(context: Context, prayer: PrayerName) = NotificationManagerCompat.from(context).cancel(ID_PRAYER + prayer.ordinal)

    fun cancelStreak(context: Context) = NotificationManagerCompat.from(context).cancel(ID_STREAK)

    fun streakShowing(context: Context): Boolean =
        runCatching { context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == ID_STREAK } }.getOrDefault(false)
}

/** The alarms of [PrayerReminderScheduler], and the "Prayed" button of the notifications they show. */
@AndroidEntryPoint
class PrayerAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: PrayerReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val prayer = intent.getStringExtra(PrayerReminderScheduler.EXTRA_PRAYER)?.let { n -> PrayerName.entries.firstOrNull { it.name == n } }
        val date = intent.getStringExtra(PrayerReminderScheduler.EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        when (intent.action) {
            PrayerReminderScheduler.ACTION -> {
                val at = intent.getLongExtra(PrayerReminderScheduler.EXTRA_AT, System.currentTimeMillis())
                // An alarm armed by an older version carries no day: the day of the prayer's time then.
                val day = date ?: Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
                async {
                    if (prayer != null) {
                        // What the alert says under its line; without it (no location, an error) the plain time.
                        val info = runCatching { PrayerAlert.info(app, prayer, at) }.getOrNull()
                        PrayerNotifications.post(app, prayer, at, day, detail = info?.detail, fasting = info?.fasting == true)
                    }
                    scheduler.scheduleNext()
                }
            }
            PrayerReminderScheduler.ACTION_NUDGE -> async {
                runCatching { StreakReminder.fire(app) }
                scheduler.scheduleNext()
            }
            PrayerReminderScheduler.ACTION_MARK -> {
                if (prayer == null || !prayer.isPrayer) return
                // The notification said which day's prayer it was; one left over from long ago just goes.
                val today = LocalDate.now()
                if (date == null || date.isAfter(today) || date.isBefore(today.minusDays(2))) {
                    PrayerNotifications.cancelPrayer(app, prayer)
                    return
                }
                async {
                    PrayerTracker.mark(app, date, prayer)
                    NoorWidgets.updateAll(app)
                }
            }
        }
    }

    private fun async(block: suspend () -> Unit) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { withTimeoutOrNull(9_000) { block() } } finally { pending.finish() }
        }
    }
}
