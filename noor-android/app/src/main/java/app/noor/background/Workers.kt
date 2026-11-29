package app.noor.background

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.noor.R
import app.noor.domain.model.RotationEventSource
import app.noor.domain.repository.PrayerRefreshReason
import app.noor.domain.repository.PrayerRepository
import app.noor.notifications.NotificationChannels
import app.noor.notifications.PrayerReminderScheduler
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Inexact fallback rotation (WorkManager timing is not exact — FR-005). */
@HiltWorker
class ScheduledRotationWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val coordinator: RotationCoordinator,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching { coordinator.onScheduled() }
        .fold({ Result.success() }, { if (runAttemptCount < 3) Result.retry() else Result.failure() })

    companion object { const val NAME = "noor.rotation.scheduled" }
}

/** Renders and applies wallpapers after a rotation, off the receiver's short window. */
@HiltWorker
class WallpaperRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val coordinator: RotationCoordinator,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val source = inputData.getString(KEY_SOURCE)?.let { s -> RotationEventSource.entries.firstOrNull { it.name == s } } ?: RotationEventSource.SCHEDULED
        val contentChanged = inputData.getBoolean(KEY_CONTENT_CHANGED, false)
        return runCatching { coordinator.refreshWallpapers(source, contentChanged) }
            .fold({ Result.success() }, { if (runAttemptCount < 2) Result.retry() else Result.failure() })
    }

    /** Required for expedited work on Android 11 and below. */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        NotificationChannels.ensure(applicationContext)
        val n = NotificationCompat.Builder(applicationContext, NotificationChannels.BACKGROUND)
            .setSmallIcon(R.drawable.ic_noor_notification)
            .setContentTitle(applicationContext.getString(R.string.work_updating_wallpaper))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .build()
        // Only invoked on Android 11 and below; Android 12+ runs expedited work as a JobScheduler job.
        return ForegroundInfo(NOTIFICATION_ID, n)
    }

    companion object {
        const val NAME = "noor.wallpaper.refresh"
        const val KEY_SOURCE = "source"
        const val KEY_CONTENT_CHANGED = "content_changed"
        private const val NOTIFICATION_ID = 4101
    }
}

/** Shortly after local midnight: refresh the lock wallpaper so its Hijri date is current (inexact timing). */
@HiltWorker
class DateRolloverWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val wallpapers: app.noor.data.repository.WallpaperRepositoryImpl,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching { wallpapers.refreshLockIfDateChanged(); app.noor.widget.NoorWidgets.updateAll(applicationContext) }
        .fold({ Result.success() }, { Result.retry() })

    companion object { const val NAME = "noor.date.rollover" }
}

/**
 * Syncs the online Hijri calendar the user chose (Saudi-announced or Unified) — month tables only,
 * no location — then refreshes the lock wallpaper and widgets. Runs daily with a network constraint.
 */
@HiltWorker
class HijriSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val settings: app.noor.data.prefs.SettingsRepository,
    private val wallpapers: app.noor.data.repository.WallpaperRepositoryImpl,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val cal = settings.current().clock.hijriCalendar
        if (!cal.needsSync) return Result.success()
        val ok = app.noor.data.hijri.HijriDates.sync(cal)
        if (ok) {
            runCatching { wallpapers.refreshLockReminder() }
            app.noor.widget.NoorWidgets.updateAll(applicationContext)
        }
        return if (ok) Result.success() else Result.retry()
    }

    companion object { const val NAME = "noor.hijri.sync" }
}

/** Daily check of the Review Portal feed for newly approved content. */
@HiltWorker
class ContentSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sync: app.noor.data.seed.RemoteContentSync,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = when (sync.sync()) {
        app.noor.data.seed.RemoteContentSync.Result.UPDATED -> { app.noor.widget.NoorWidgets.updateAll(applicationContext); Result.success() }
        app.noor.data.seed.RemoteContentSync.Result.FAILED -> if (runAttemptCount < 3) Result.retry() else Result.success()
        else -> Result.success()
    }

    companion object { const val NAME = "noor.content.sync" }
}

/** Daily prayer cache refresh + reminder re-arm (date rollover safety net). */
@HiltWorker
class PrayerRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val prayers: PrayerRepository,
    private val reminders: PrayerReminderScheduler,
    private val wallpapers: app.noor.data.repository.WallpaperRepositoryImpl,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching {
        prayers.refresh(PrayerRefreshReason.DATE_CHANGED)
        reminders.scheduleNext()
        wallpapers.refreshLockIfDateChanged()
        app.noor.widget.NoorWidgets.updateAll(applicationContext)
    }.fold({ Result.success() }, { Result.retry() })

    companion object { const val NAME = "noor.prayer.refresh" }
}
