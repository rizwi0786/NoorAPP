package app.noor.background

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.noor.data.prefs.SettingsRepository
import app.noor.data.repository.WallpaperRepositoryImpl
import app.noor.domain.model.RotationEventSource
import app.noor.domain.model.RotationInterval
import app.noor.domain.model.RotationTrigger
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.model.WallpaperRotationMode
import app.noor.domain.repository.ContentRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single entry point for every rotation signal (unlock, foreground, schedule, manual).
 * Clock data is never touched here (FR-005 "keep clock updates separate from content rotation").
 */
@Singleton
class RotationCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val content: ContentRepository,
    private val wallpapers: WallpaperRepositoryImpl,
    private val settings: SettingsRepository,
) {
    /** Fast path, safe inside a BroadcastReceiver's goAsync window: one small Room transaction. */
    suspend fun onUnlock(fromLiveWallpaper: Boolean = false) {
        // With the live wallpaper active, it detects unlocks itself (reliably); the broadcast path may
        // arrive late in batches on Android 14+ and would cause extra, random-looking rotations.
        if (!fromLiveWallpaper && wallpapers.isLiveOnLock()) return
        // "Every N unlocks": count this unlock; only every Nth one changes the reminder (and wallpaper).
        if (!settings.countUnlock(settings.current().unlocksPerChange)) return
        val rotated = content.rotate(RotationEventSource.UNLOCK)
        if (rotated != null) app.noor.widget.NoorWidgets.updateAllAsync(context)
        // Bitmap rendering + WallpaperManager is heavier: hand it to WorkManager (expedited).
        if (rotated != null || hasUnlockWallpaperRotation()) {
            enqueueWallpaperRefresh(RotationEventSource.UNLOCK, contentChanged = rotated != null)
        }
    }

    suspend fun reconcileOnForeground() {
        content.ensureSeeded()
        val rotated = content.rotate(RotationEventSource.FOREGROUND_RECONCILE)
        app.noor.widget.NoorWidgets.updateAllAsync(context)
        if (rotated != null) enqueueWallpaperRefresh(RotationEventSource.FOREGROUND_RECONCILE, contentChanged = true)
    }

    /** Executed by [ScheduledRotationWorker] (inexact timing). */
    suspend fun onScheduled() {
        content.ensureSeeded()
        val rotated = content.rotate(RotationEventSource.SCHEDULED)
        if (rotated != null) app.noor.widget.NoorWidgets.updateAll(context)
        refreshWallpapers(RotationEventSource.SCHEDULED, contentChanged = rotated != null)
    }

    suspend fun nextNow() {
        settings.resetUnlockCount() // a manual change starts a fresh count
        val rotated = content.rotate(RotationEventSource.MANUAL)
        if (rotated != null) app.noor.widget.NoorWidgets.updateAllAsync(context)
        if (rotated != null) enqueueWallpaperRefresh(RotationEventSource.MANUAL, contentChanged = true)
    }

    /**
     * Executed by [WallpaperRefreshWorker]. A manual "next reminder" only rotates screens set to
     * "With reminder"; those change whenever the reminder does.
     */
    suspend fun refreshWallpapers(source: RotationEventSource, contentChanged: Boolean) {
        val rotated = if (source == RotationEventSource.MANUAL && !contentChanged) emptySet() else wallpapers.rotateEligible(source, reminderChanged = contentChanged)
        // A rotated lock wallpaper already carries the new reminder; otherwise re-render the current one.
        if (contentChanged && WallpaperDestination.LOCK !in rotated) wallpapers.refreshLockReminder()
    }

    private suspend fun hasUnlockWallpaperRotation(): Boolean =
        wallpapers.observeDestinationPreferences().first().values.any { it.rotationEnabled && it.rotationMode == WallpaperRotationMode.ON_UNLOCK }

    private fun enqueueWallpaperRefresh(source: RotationEventSource, contentChanged: Boolean) {
        val request = OneTimeWorkRequestBuilder<WallpaperRefreshWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf(WallpaperRefreshWorker.KEY_SOURCE to source.name, WallpaperRefreshWorker.KEY_CONTENT_CHANGED to contentChanged))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WallpaperRefreshWorker.NAME, ExistingWorkPolicy.REPLACE, request)
    }

    /** (Re)schedules the inexact fallback rotation according to user settings. */
    suspend fun scheduleFallback() {
        val prefs = settings.current().content
        val wallpaperInterval = wallpapers.observeDestinationPreferences().first().values
            .any { it.rotationEnabled && it.rotationMode == WallpaperRotationMode.INTERVAL }
        val wm = WorkManager.getInstance(context)
        val minutes = when {
            prefs.trigger == RotationTrigger.INTERVAL && prefs.fallbackInterval == RotationInterval.OFF -> RotationInterval.HOURS_3.minutes
            prefs.trigger == RotationTrigger.MANUAL && !wallpaperInterval -> 0L
            prefs.fallbackInterval == RotationInterval.OFF && wallpaperInterval -> RotationInterval.HOURS_3.minutes
            else -> prefs.fallbackInterval.minutes
        }
        if (minutes <= 0) {
            wm.cancelUniqueWork(ScheduledRotationWorker.NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<ScheduledRotationWorker>(minutes.coerceAtLeast(15), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(ScheduledRotationWorker.NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
