package app.noor

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.noor.background.DateRolloverWorker
import app.noor.background.PrayerRefreshWorker
import app.noor.background.RotationCoordinator
import app.noor.domain.repository.PrayerRefreshReason
import app.noor.domain.repository.PrayerRepository
import app.noor.notifications.NotificationChannels
import app.noor.notifications.PrayerReminderScheduler
import app.noor.platform.UnlockSignal
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class NoorApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var unlockSignal: UnlockSignal
    @Inject lateinit var coordinator: RotationCoordinator
    @Inject lateinit var prayers: PrayerRepository
    @Inject lateinit var reminders: PrayerReminderScheduler
    @Inject lateinit var wallpapers: app.noor.data.repository.WallpaperRepositoryImpl

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensure(this)
        app.noor.data.hijri.HijriDates.init(this)
        app.noor.platform.wallpaper.PhotoWallpapers.init(this)
        // Best effort: delivered only while this process is alive. No foreground service (08 §2).
        unlockSignal.register(this)

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                // Foreground reconciliation: at most one rotation for any missed unlock/interval.
                appScope.launch { runCatching { coordinator.reconcileOnForeground(); wallpapers.refreshLockIfDateChanged() } }
                appScope.launch { runCatching { prayers.refresh(PrayerRefreshReason.APP_START); reminders.scheduleNext() } }
            }

            override fun onStop(owner: LifecycleOwner) {
                // Leaving the app: favourites, ticked prayers, language or fonts changed inside it
                // now show on the home-screen widgets.
                app.noor.widget.NoorWidgets.updateAllAsync(this@NoorApplication)
            }
        })

        appScope.launch {
            runCatching { coordinator.scheduleFallback() }
            WorkManager.getInstance(this@NoorApplication).enqueueUniquePeriodicWork(
                PrayerRefreshWorker.NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<PrayerRefreshWorker>(12, TimeUnit.HOURS).build(),
            )
            WorkManager.getInstance(this@NoorApplication).enqueueUniquePeriodicWork(
                app.noor.background.HijriSyncWorker.NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<app.noor.background.HijriSyncWorker>(1, TimeUnit.DAYS)
                    .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                    .build(),
            )
            if (app.noor.BuildConfig.CONTENT_FEED_URL.startsWith("https://")) {
                WorkManager.getInstance(this@NoorApplication).enqueueUniquePeriodicWork(
                    app.noor.background.ContentSyncWorker.NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<app.noor.background.ContentSyncWorker>(1, TimeUnit.DAYS)
                        .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
                        .build(),
                )
            }
            // First run ~2 minutes after the next local midnight, then daily (WorkManager timing is inexact).
            val now = java.time.ZonedDateTime.now()
            val firstRun = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusMinutes(2)
            WorkManager.getInstance(this@NoorApplication).enqueueUniquePeriodicWork(
                DateRolloverWorker.NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DateRolloverWorker>(1, TimeUnit.DAYS)
                    .setInitialDelay(java.time.Duration.between(now, firstRun).toMillis(), TimeUnit.MILLISECONDS)
                    .build(),
            )
        }
    }
}
