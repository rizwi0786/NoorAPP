package app.noor.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import app.noor.BuildConfig
import app.noor.MainActivity
import app.noor.background.RotationCoordinator
import app.noor.data.db.NoorDatabase
import app.noor.data.prefs.AppSettings
import app.noor.data.prefs.SettingsRepository
import app.noor.data.repository.WallpaperRepositoryImpl
import app.noor.domain.model.AppLanguage
import app.noor.domain.model.ContentCategory
import app.noor.domain.model.ContentFilter
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentSource
import app.noor.domain.model.DestinationPreference
import app.noor.domain.model.RotationInterval
import app.noor.domain.model.RotationTrigger
import app.noor.domain.model.ThemeMode
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.model.WallpaperRotationMode
import app.noor.domain.repository.ContentRepository
import app.noor.notifications.NotificationChannels
import app.noor.notifications.PrayerReminderScheduler
import app.noor.platform.DeviceCapabilities
import app.noor.platform.DeviceCompatibility
import app.noor.platform.UnlockSignal
import app.noor.ui.components.WallpaperBitmapCache
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val categories: List<ContentCategory> = emptyList(),
    val destinations: Map<WallpaperDestination, DestinationPreference> = emptyMap(),
)

data class Diagnostics(
    val device: DeviceCompatibility,
    val unlockRegistered: Boolean,
    val lastUnlockAt: Long?,
    val counts: Map<String, Int>,
    val historyCount: Int,
    val lastRotatedAt: Long?,
    val reportCount: Int,
    val notificationsAllowed: Boolean,
    val buildType: String,
    val allowUnreviewed: Boolean,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val content: ContentRepository,
    private val wallpapers: WallpaperRepositoryImpl,
    private val coordinator: RotationCoordinator,
    private val reminders: PrayerReminderScheduler,
    private val db: NoorDatabase,
    private val capabilities: DeviceCapabilities,
    private val unlock: UnlockSignal,
    private val contentSync: app.noor.data.seed.RemoteContentSync,
    private val prayerLog: app.noor.data.prayer.PrayerLogRepository,
    private val fastLog: app.noor.data.prayer.FastLogRepository,
) : ViewModel() {

    val contentSyncEnabled: Boolean get() = contentSync.enabled
    val contentVersion = MutableStateFlow(0)
    val contentSyncResult = MutableStateFlow<app.noor.data.seed.RemoteContentSync.Result?>(null)
    val contentSyncing = MutableStateFlow(false)
    fun loadContentVersion() = viewModelScope.launch { contentVersion.value = settings.seededContentVersion() }
    fun checkContentNow() = viewModelScope.launch {
        contentSyncing.value = true
        val r = contentSync.sync()
        contentSyncResult.value = r
        contentVersion.value = settings.seededContentVersion()
        if (r == app.noor.data.seed.RemoteContentSync.Result.UPDATED) app.noor.widget.NoorWidgets.updateAll(context)
        contentSyncing.value = false
    }

    val state: StateFlow<SettingsUiState> = combine(settings.settings, content.observeCategories(), wallpapers.observeDestinationPreferences()) { s, c, d ->
        SettingsUiState(s, c, d)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    private val _sources = MutableStateFlow<List<ContentSource>>(emptyList())
    val sources: StateFlow<List<ContentSource>> = _sources.asStateFlow()

    private val _diagnostics = MutableStateFlow<Diagnostics?>(null)
    val diagnostics: StateFlow<Diagnostics?> = _diagnostics.asStateFlow()

    fun loadSources() = viewModelScope.launch { content.ensureSeeded(); _sources.value = content.sources() }

    fun loadDiagnostics() = viewModelScope.launch {
        _diagnostics.value = withContext(Dispatchers.IO) {
            val dao = db.contentDao()
            val rows = dao.rotationRows()
            val counts = rows.groupingBy { "${it.contentType} · ${it.reviewStatus}" }.eachCount().toSortedMap()
            Diagnostics(
                device = capabilities.snapshot(),
                unlockRegistered = unlock.isRegistered,
                lastUnlockAt = unlock.lastDeliveredAt,
                counts = counts,
                historyCount = dao.historyCount(),
                lastRotatedAt = dao.rotationState()?.lastRotatedAt,
                reportCount = dao.reportCount(),
                notificationsAllowed = NotificationChannels.canPost(context),
                buildType = BuildConfig.BUILD_TYPE,
                allowUnreviewed = BuildConfig.ALLOW_UNREVIEWED_CONTENT,
            )
        }
    }

    // Appearance
    fun setLanguage(l: AppLanguage) = viewModelScope.launch { settings.setLanguage(l); MainActivity.applyLanguage(l) }
    fun setTheme(t: ThemeMode) = viewModelScope.launch { settings.setThemeMode(t) }
    fun setReducedMotion(v: Boolean) = viewModelScope.launch { settings.setReducedMotion(v) }

    // Content & rotation
    fun setTranslation(l: ContentLanguage) = viewModelScope.launch { settings.updateContent { it.copy(translationLanguage = l) } }
    fun setShowArabic(v: Boolean) = viewModelScope.launch { settings.updateContent { it.copy(showArabic = v) } }
    fun setFilter(f: ContentFilter) = viewModelScope.launch { settings.updateContent { it.copy(filter = f) } }
    fun setTrigger(t: RotationTrigger) = viewModelScope.launch { settings.updateContent { it.copy(trigger = t) }; coordinator.scheduleFallback() }
    fun setInterval(i: RotationInterval) = viewModelScope.launch { settings.updateContent { it.copy(fallbackInterval = i) }; coordinator.scheduleFallback() }
    fun setAvoidRecent(n: Int) = viewModelScope.launch { settings.updateContent { it.copy(avoidRecentCount = n) } }
    fun setFavouritesOnly(v: Boolean) = viewModelScope.launch { settings.updateContent { it.copy(favouritesOnly = v) } }
    fun toggleCategory(id: String) = viewModelScope.launch {
        settings.updateContent { c -> c.copy(excludedCategoryIds = if (id in c.excludedCategoryIds) c.excludedCategoryIds - id else c.excludedCategoryIds + id) }
    }
    /** Changing length takes effect immediately: show a reminder that fits. */
    fun setMaxLength(l: app.noor.domain.model.ReminderLength) = viewModelScope.launch {
        settings.updateContent { it.copy(maxLength = l) }
        coordinator.nextNow()
    }
    fun rotateNow() = viewModelScope.launch { coordinator.nextNow() }
    /** One new wallpaper right away (shuffle pick); reports how many screens changed. */
    fun shuffleWallpapersNow(done: (Int) -> Unit) = viewModelScope.launch { done(runCatching { wallpapers.shuffleNow().size }.getOrDefault(0)) }
    fun setUnlocksPerChange(n: Int) = viewModelScope.launch { settings.setUnlocksPerChange(n) }
    val unlockCount: StateFlow<Int> = settings.unlockCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    fun setLockOverlay(v: Boolean) = viewModelScope.launch { settings.setLockReminderOverlay(v) }
    fun setHomeOverlay(v: Boolean) = viewModelScope.launch { settings.setHomeOverlay(v); runCatching { wallpapers.homeOverlayChanged() } }

    fun updateDestination(d: WallpaperDestination, transform: (DestinationPreference) -> DestinationPreference) = viewModelScope.launch {
        val current = state.value.destinations[d] ?: WallpaperRepositoryImpl.defaultPref(d)
        val next = transform(current).let { if (it.rotationEnabled && it.rotationMode == WallpaperRotationMode.MANUAL) it.copy(rotationMode = WallpaperRotationMode.WITH_REMINDER) else it }
        wallpapers.updateDestinationPreference(next)
        coordinator.scheduleFallback()
    }

    // Privacy
    fun clearCache() = viewModelScope.launch {
        WallpaperBitmapCache.clear()
        withContext(Dispatchers.IO) { File(context.cacheDir, "wallpapers").deleteRecursively() }
    }

    /** FR-009 data deletion: preferences, favourites, history, reports, schedules, location, prayer ticks, tasbih count. */
    fun deleteAllData(onDone: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            val c = db.contentDao(); val w = db.wallpaperDao(); val p = db.prayerDao()
            c.clearHistory(); c.clearFavourites(); c.clearHidden(); c.clearReports()
            w.clearHistory(); w.clearFavourites()
            p.clear(); p.clearAdjustments()
            w.clearPreferences()
            c.clearRotationState()
        }
        reminders.cancel()
        prayerLog.clear()
        fastLog.clear()
        app.noor.widget.TasbihStore.clear(context)
        app.noor.notifications.PrayerNotifications.cancelStreak(context)
        WorkManager.getInstance(context).cancelAllWork()
        settings.resetAll()
        MainActivity.applyLanguage(AppLanguage.SYSTEM)
        clearCache().join()
        app.noor.widget.NoorWidgets.updateAllAsync(context)
        onDone()
    }
}
