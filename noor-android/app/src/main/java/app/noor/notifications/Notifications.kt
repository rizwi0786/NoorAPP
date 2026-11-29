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
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.noor.MainActivity
import app.noor.R
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.PrayerName
import app.noor.domain.repository.PrayerRepository
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import javax.inject.Singleton

object NotificationChannels {
    const val PRAYER = "noor.prayer"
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
            NotificationChannel(BACKGROUND, context.getString(R.string.channel_background), NotificationManager.IMPORTANCE_MIN),
        )
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
}

/**
 * Opt-in prayer reminders using *inexact* window alarms (08 §6): no SCHEDULE_EXACT_ALARM /
 * USE_EXACT_ALARM. A reminder may arrive up to ~2 minutes late; this is disclosed in Settings.
 */
@Singleton
class PrayerReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prayers: PrayerRepository,
    private val settings: SettingsRepository,
) {
    private val alarm = context.getSystemService(AlarmManager::class.java)

    private fun pending(name: PrayerName?, at: Long): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION
            putExtra(EXTRA_PRAYER, name?.name)
            putExtra(EXTRA_AT, at)
        }
        return PendingIntent.getBroadcast(context, 7001, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    suspend fun scheduleNext() {
        val s = settings.current()
        if (!s.prayer.notificationsEnabled || s.location == null) {
            cancel(); return
        }
        val zone = runCatching { java.time.ZoneId.of(s.location.timezoneId) }.getOrDefault(java.time.ZoneId.systemDefault())
        val today = prayers.schedule(LocalDate.now(zone)) ?: return
        val tomorrow = prayers.schedule(LocalDate.now(zone).plusDays(1))
        val now = Instant.now()
        val next = (today.times + (tomorrow?.times ?: emptyList()))
            .filter { it.name.isPrayer && it.name in s.prayer.notifyPrayers && it.time.toInstant().isAfter(now) }
            .minByOrNull { it.time.toInstant() } ?: return
        val at = next.time.toInstant().toEpochMilli()
        alarm.setWindow(AlarmManager.RTC_WAKEUP, at, 2 * 60_000L, pending(next.name, at))
    }

    fun cancel() = alarm.cancel(pending(null, 0))

    fun showTest() = post(context, PrayerName.DHUHR, System.currentTimeMillis(), test = true)

    companion object {
        const val ACTION = "app.noor.PRAYER_REMINDER"
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_AT = "at"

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

        fun post(context: Context, prayer: PrayerName, at: Long, test: Boolean = false) {
            NotificationChannels.ensure(context)
            if (!NotificationChannels.canPost(context)) return
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()))
            val title = if (test) context.getString(R.string.notif_test_title) else context.getString(R.string.notif_prayer_title, prayerLabel(context, prayer))
            val n = NotificationCompat.Builder(context, NotificationChannels.PRAYER)
                .setSmallIcon(R.drawable.ic_noor_notification)
                .setContentTitle(title)
                .setContentText(context.getString(R.string.notif_prayer_body, time))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .build()
            @Suppress("MissingPermission") // checked in canPost()
            NotificationManagerCompat.from(context).notify(if (test) 9000 else 9001 + prayer.ordinal, n)
        }
    }
}

@AndroidEntryPoint
class PrayerAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: PrayerReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PrayerReminderScheduler.ACTION) return
        val prayer = intent.getStringExtra(PrayerReminderScheduler.EXTRA_PRAYER)?.let { n -> PrayerName.entries.firstOrNull { it.name == n } }
        val at = intent.getLongExtra(PrayerReminderScheduler.EXTRA_AT, System.currentTimeMillis())
        if (prayer != null) PrayerReminderScheduler.post(context, prayer, at)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { scheduler.scheduleNext() } finally { pending.finish() }
        }
    }
}
