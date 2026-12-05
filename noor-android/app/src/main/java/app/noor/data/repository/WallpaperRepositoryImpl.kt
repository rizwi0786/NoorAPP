package app.noor.data.repository

import android.content.Intent
import app.noor.data.db.WallpaperDao
import app.noor.data.db.WallpaperDestinationPreferenceEntity
import app.noor.data.db.WallpaperFavouriteEntity
import app.noor.data.db.WallpaperHistoryEntity
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentType
import app.noor.domain.model.DestinationPreference
import app.noor.domain.model.ReligiousContent
import app.noor.domain.model.RotationEventSource
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperApplyResult
import app.noor.domain.model.WallpaperCategory
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.model.WallpaperRotationMode
import app.noor.domain.repository.ContentRepository
import app.noor.domain.repository.WallpaperRepository
import app.noor.domain.rotation.ContentRotationPolicy
import app.noor.platform.wallpaper.ReminderOverlayRenderer
import app.noor.platform.wallpaper.WallpaperCatalog
import app.noor.platform.wallpaper.WallpaperPlatformDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WallpaperRepositoryImpl @Inject constructor(
    private val dao: WallpaperDao,
    private val platform: WallpaperPlatformDataSource,
    private val settings: SettingsRepository,
    private val content: ContentRepository,
    private val overlays: app.noor.platform.wallpaper.LockOverlayBuilder,
) : WallpaperRepository {

    private val applyMutex = Mutex()

    override fun catalog(): List<Wallpaper> = WallpaperCatalog.all
    override fun byId(id: String): Wallpaper? = WallpaperCatalog.byId(id)

    override fun observeCatalog(category: WallpaperCategory?, amoledOnly: Boolean, favouritesOnly: Boolean): Flow<List<Pair<Wallpaper, Boolean>>> =
        kotlinx.coroutines.flow.combine(dao.observeFavouriteIds(), app.noor.platform.wallpaper.PhotoWallpapers.photos) { favIds, photos -> favIds to photos }.map { (favIds, photos) ->
            val favs = favIds.toSet()
            (photos + WallpaperCatalog.all)
                .filter { category == null || it.category == category }
                .filter { !amoledOnly || it.isAmoled }
                .filter { !favouritesOnly || it.id in favs }
                .map { it to (it.id in favs) }
        }

    override fun observeDestinationPreferences(): Flow<Map<WallpaperDestination, DestinationPreference>> =
        dao.observePreferences().map { rows ->
            val byDest = rows.associateBy { it.destination }
            listOf(WallpaperDestination.LOCK, WallpaperDestination.HOME).associateWith { d ->
                byDest[d.name]?.toDomain() ?: defaultPref(d)
            }
        }

    fun lockMirrorsHome(): Boolean = platform.lockMirrorsHome()
    fun isSupported(): Boolean = platform.isSupported()

    override suspend fun apply(id: String, destination: WallpaperDestination): WallpaperApplyResult = applyMutex.withLock {
        val wallpaper = byId(id) ?: return@withLock WallpaperApplyResult.Failed(app.noor.domain.model.NoorError.WallpaperApplyFailed("Unknown wallpaper"))
        val overlay = lockOverlay()
        val result = if (destination == WallpaperDestination.BOTH && overlay != null) {
            // Home and lock differ (lock carries the reminder), so apply each independently.
            val home = platform.apply(platform.render(wallpaper, null), WallpaperDestination.HOME)
            val lock = platform.apply(platform.render(wallpaper, overlay), WallpaperDestination.LOCK)
            merge(home, lock)
        } else {
            val bmp = platform.render(wallpaper, if (destination == WallpaperDestination.LOCK) overlay else null)
            platform.apply(bmp, destination)
        }
        val applied = when (result) {
            is WallpaperApplyResult.Success -> result.applied
            is WallpaperApplyResult.Partial -> result.applied
            else -> emptySet()
        }
        recordApplied(wallpaper.id, applied)
        result
    }

    fun isLiveOnLock(): Boolean = platform.isNoorLiveOnLock()

    suspend fun addPhoto(context: android.content.Context, uri: android.net.Uri): Wallpaper? = app.noor.platform.wallpaper.PhotoWallpapers.add(context, uri)

    fun deletePhoto(id: String) = app.noor.platform.wallpaper.PhotoWallpapers.delete(id)

    /** Selects [id] as the lock design for the live wallpaper and returns Android's live-wallpaper picker. */
    suspend fun prepareLive(id: String): Intent {
        recordApplied(id, setOf(WallpaperDestination.LOCK))
        settings.setPreviewWallpaper(id)
        return platform.liveWallpaperIntent()
    }

    suspend fun systemPickerIntent(id: String): Intent? {
        val wallpaper = byId(id) ?: return null
        return platform.systemPickerIntent(platform.render(wallpaper, null))
    }

    override suspend fun setFavourite(id: String, favourite: Boolean) = withContext(Dispatchers.IO) {
        if (favourite) dao.addFavourite(WallpaperFavouriteEntity(id, System.currentTimeMillis())) else dao.removeFavourite(id)
    }

    override suspend fun updateDestinationPreference(pref: DestinationPreference) = withContext(Dispatchers.IO) {
        require(pref.destination != WallpaperDestination.BOTH) { "Preferences are stored per destination (LOCK/HOME)" }
        dao.upsertPreference(pref.toEntity())
    }

    /**
     * "New wallpaper now": a fresh shuffle pick for the screens set to change automatically; if none
     * are, for the screens NOOR set before (or the lock screen).
     */
    suspend fun shuffleNow(): Set<WallpaperDestination> {
        val prefs = withContext(Dispatchers.IO) { listOf(WallpaperDestination.LOCK, WallpaperDestination.HOME).associateWith { dao.preference(it.name)?.toDomain() } }
        val targets = prefs.filterValues { it?.rotationEnabled == true }.keys
            .ifEmpty { prefs.filterValues { it?.lastAppliedAt != null }.keys }
            .ifEmpty { setOf(WallpaperDestination.LOCK) }
        return rotate { dest, _ -> dest in targets }
    }

    override suspend fun rotateEligible(source: RotationEventSource, reminderChanged: Boolean): Set<WallpaperDestination> = rotate { _, pref ->
        pref != null && pref.rotationEnabled && run {
                val modeMatches = if (pref.rotationMode == WallpaperRotationMode.WITH_REMINDER) reminderChanged else when (source) {
                    RotationEventSource.UNLOCK -> pref.rotationMode == WallpaperRotationMode.ON_UNLOCK
                    RotationEventSource.SCHEDULED, RotationEventSource.FOREGROUND_RECONCILE -> pref.rotationMode == WallpaperRotationMode.INTERVAL &&
                        System.currentTimeMillis() - (pref.lastRotatedAt ?: 0L) >= settings.current().content.fallbackInterval.minutes.coerceAtLeast(60) * 60_000
                    RotationEventSource.MANUAL -> false // only "With reminder" screens follow a manual change
                    RotationEventSource.INITIAL -> false
                }
                modeMatches
        }
    }

    private suspend fun rotate(eligible: suspend (WallpaperDestination, DestinationPreference?) -> Boolean): Set<WallpaperDestination> = applyMutex.withLock {
        withContext(Dispatchers.IO) {
            val favourites = dao.favouriteIds().toSet()
            val done = mutableSetOf<WallpaperDestination>()
            for (dest in listOf(WallpaperDestination.LOCK, WallpaperDestination.HOME)) {
                val pref = dao.preference(dest.name)?.toDomain()
                if (!eligible(dest, pref)) continue
                val pool = WallpaperCatalog.all.filter { pref?.favouritesOnly != true || it.id in favourites }.ifEmpty { WallpaperCatalog.all }
                val next = ContentRotationPolicy.pickShuffled(pool, { it.id }, dao.recent(dest.name, 10_000)) ?: continue
                if (dest == WallpaperDestination.LOCK && platform.isNoorLiveOnLock()) {
                    // The live wallpaper redraws itself from the saved selection.
                    recordApplied(next.id, setOf(dest), rotated = true)
                    done += dest
                    continue
                }
                val overlay = if (dest == WallpaperDestination.LOCK) lockOverlay() else null
                val result = platform.apply(platform.render(next, overlay), dest)
                if (result is WallpaperApplyResult.Success) {
                    recordApplied(next.id, setOf(dest), rotated = true)
                    done += dest
                }
            }
            done
        }
    }

    /** Re-renders the NOOR lock wallpaper with the new active reminder (only if the user enabled it). */
    suspend fun refreshLockReminder(): Boolean = applyMutex.withLock {
        withContext(Dispatchers.IO) {
            // Live wallpaper draws the current reminder itself; never overwrite it with a static image.
            if (platform.isNoorLiveOnLock()) {
                settings.setLockOverlayRenderedDate(java.time.LocalDate.now().toString())
                return@withContext true
            }
            val overlay = lockOverlay() ?: return@withContext false
            val pref = dao.preference(WallpaperDestination.LOCK.name) ?: return@withContext false
            val id = pref.selectedWallpaperId ?: return@withContext false
            if (pref.lastAppliedAt == null) return@withContext false
            val wallpaper = byId(id) ?: return@withContext false
            platform.apply(platform.render(wallpaper, overlay), WallpaperDestination.LOCK) is WallpaperApplyResult.Success
        }
    }

    /** Re-renders the lock wallpaper once after the local date changes, so the Hijri date stays current. */
    suspend fun refreshLockIfDateChanged(): Boolean {
        val s = settings.current()
        if (!s.lockReminderOverlay || !s.clock.showHijriDate) return false
        if (settings.lockOverlayRenderedDate() == java.time.LocalDate.now().toString()) return false
        return refreshLockReminder()
    }

    private suspend fun lockOverlay(): ReminderOverlayRenderer.Overlay? {
        settings.setLockOverlayRenderedDate(java.time.LocalDate.now().toString())
        return overlays.build(live = false)
    }

    private suspend fun recordApplied(id: String, destinations: Set<WallpaperDestination>, rotated: Boolean = false) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        for (d in destinations) {
            val existing = dao.preference(d.name)?.toDomain() ?: defaultPref(d)
            dao.upsertPreference(
                existing.copy(selectedWallpaperId = id, lastAppliedAt = now, lastRotatedAt = if (rotated) now else existing.lastRotatedAt).toEntity(),
            )
            dao.insertHistory(WallpaperHistoryEntity(wallpaperId = id, destination = d.name, appliedAt = now))
        }
    }

    private fun merge(home: WallpaperApplyResult, lock: WallpaperApplyResult): WallpaperApplyResult {
        val applied = buildSet {
            if (home is WallpaperApplyResult.Success) add(WallpaperDestination.HOME)
            if (lock is WallpaperApplyResult.Success) add(WallpaperDestination.LOCK)
        }
        return when {
            applied.size == 2 -> WallpaperApplyResult.Success(applied)
            applied.isNotEmpty() -> WallpaperApplyResult.Partial(applied, setOf(WallpaperDestination.HOME, WallpaperDestination.LOCK) - applied)
            home is WallpaperApplyResult.Failed -> home
            lock is WallpaperApplyResult.Failed -> lock
            else -> home
        }
    }

    companion object {
        fun defaultPref(d: WallpaperDestination) = DestinationPreference(d, null, false, WallpaperRotationMode.MANUAL, false, null, null)

        fun referenceLabel(c: ReligiousContent, language: ContentLanguage): String = when (c.type) {
            ContentType.QURAN -> {
                val q = c.quran
                when {
                    q == null -> c.referenceKey
                    language == ContentLanguage.ENGLISH -> "Qur'an · ${q.surahNameEnglish} ${c.referenceKey}"
                    else -> "${q.surahNameArabic} · ${c.referenceKey}"
                }
            }
            ContentType.HADITH -> {
                val h = c.hadith
                val attribution = if (language == ContentLanguage.ENGLISH) h?.attributionEn else h?.attributionUr ?: h?.attributionEn
                val grade = if (language == ContentLanguage.ENGLISH) h?.gradeEn else h?.gradeUr ?: h?.gradeEn
                listOfNotNull(attribution, grade, "HadeethEnc.com").joinToString(" · ")
            }
        }

        private fun WallpaperDestinationPreferenceEntity.toDomain() = DestinationPreference(
            destination = WallpaperDestination.valueOf(destination),
            selectedWallpaperId = selectedWallpaperId,
            rotationEnabled = rotationEnabled,
            rotationMode = runCatching { WallpaperRotationMode.valueOf(rotationMode) }.getOrDefault(WallpaperRotationMode.MANUAL),
            favouritesOnly = favouritesOnly,
            lastAppliedAt = lastAppliedAt,
            lastRotatedAt = lastRotatedAt,
        )

        private fun DestinationPreference.toEntity() = WallpaperDestinationPreferenceEntity(
            destination = destination.name,
            selectedWallpaperId = selectedWallpaperId,
            rotationEnabled = rotationEnabled,
            rotationMode = rotationMode.name,
            favouritesOnly = favouritesOnly,
            lastAppliedAt = lastAppliedAt,
            lastRotatedAt = lastRotatedAt,
        )
    }
}
