package app.noor.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import app.noor.background.RotationCoordinator
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.LocationMode
import app.noor.domain.repository.PrayerRefreshReason
import app.noor.domain.repository.PrayerRepository
import app.noor.notifications.PrayerReminderScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Best-effort unlock detection (08 §2).
 *
 * ACTION_USER_PRESENT cannot be declared in the manifest for apps targeting Android 8+, so it is
 * registered at runtime while NOOR's process is alive. We do NOT keep the process alive with a
 * foreground service. When the process is dead, unlocks are missed by design and the next
 * foreground reconcile rotates at most once; the optional interval fallback covers the gap.
 */
@Singleton
class UnlockSignal @Inject constructor(
    private val coordinator: RotationCoordinator,
) {
    @Volatile private var registered = false
    @Volatile var lastDeliveredAt: Long? = null
        private set

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_USER_PRESENT) return
            lastDeliveredAt = System.currentTimeMillis()
            val pending = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    // Keep receiver work tiny and bounded (< 10 s budget).
                    withTimeoutOrNull(8_000) { coordinator.onUnlock() }
                } finally {
                    pending.finish()
                }
            }
        }
    }

    fun register(context: Context) {
        if (registered) return
        ContextCompat.registerReceiver(
            context.applicationContext,
            receiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        registered = true
    }

    val isRegistered: Boolean get() = registered
}

/**
 * Manifest receiver for broadcasts that remain deliverable to manifest receivers on modern Android:
 * time/timezone/locale changes, boot and app update. Recomputes prayer schedules and re-arms reminders.
 */
@AndroidEntryPoint
class SystemEventsReceiver : BroadcastReceiver() {
    @Inject lateinit var prayers: PrayerRepository
    @Inject lateinit var reminders: PrayerReminderScheduler
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var coordinator: RotationCoordinator

    override fun onReceive(context: Context, intent: Intent) {
        val reason = when (intent.action) {
            Intent.ACTION_TIMEZONE_CHANGED -> PrayerRefreshReason.TIMEZONE_CHANGED
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_LOCALE_CHANGED -> PrayerRefreshReason.SETTINGS_CHANGED
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> PrayerRefreshReason.APP_START
            else -> return
        }
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000) {
                    if (reason == PrayerRefreshReason.TIMEZONE_CHANGED) {
                        // A device-derived location follows the device timezone (travel, DST rules).
                        val loc = settings.current().location
                        if (loc != null && loc.mode == LocationMode.DEVICE) {
                            settings.setLocation(loc.copy(timezoneId = ZoneId.systemDefault().id))
                        }
                    }
                    prayers.refresh(reason)
                    reminders.scheduleNext()
                    app.noor.widget.NoorWidgets.updateAll(context.applicationContext)
                    if (reason == PrayerRefreshReason.APP_START) coordinator.scheduleFallback()
                }
            } finally {
                pending.finish()
            }
        }
    }
}
