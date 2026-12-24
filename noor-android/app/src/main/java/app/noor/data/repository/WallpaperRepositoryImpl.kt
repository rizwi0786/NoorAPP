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

    /**
     * Sets [id] on [destination]. Two things are kept in mind here, both learnt from phones in use:
     *  - While NOOR's live wallpaper covers a screen, a still picture set on that screen would replace
     *    the live wallpaper and take the reminder off the lock screen with it. The choice is saved
     *    instead, and the live wallpaper redraws itself from it.
     *  - Some phones copy a new home wallpaper onto the lock screen. So the home screen is set first
     *    and the lock screen last, and a lock screen NOOR had set is put back after a home change.
     */
    override suspend fun apply(id: String, destination: WallpaperDestination): WallpaperApplyResult = applyMutex.withLock {
        val wallpaper = byId(id) ?: return@withLock WallpaperApplyResult.Failed(app.noor.domain.model.NoorError.WallpaperApplyFailed("Unknown wallpaper"))
        val liveLock = isLiveOnLock()
        val liveHome = platform.isNoorLiveOnHome()
        if (liveLock && liveHome) {
            // One live wallpaper on both screens: it is one design, whichever screen was asked for.
            val both = setOf(WallpaperDestination.LOCK, WallpaperDestination.HOME)
            recordApplied(wallpaper.id, both)
            return@withLock WallpaperApplyResult.Success(destination.targets)
        }
        val results = LinkedHashMap<WallpaperDestination, WallpaperApplyResult>()
        var homeChanged = false
        if (WallpaperDestination.HOME in destination.targets) {
            results[WallpaperDestination.HOME] = if (liveHome) WallpaperApplyResult.Success(setOf(WallpaperDestination.HOME)) else
                platform.apply(platform.render(wallpaper, homeOverlay()), WallpaperDestination.HOME).also { homeChanged = it is WallpaperApplyResult.Success }
        }
        if (WallpaperDestination.LOCK in destination.targets) {
            results[WallpaperDestination.LOCK] = if (liveLock) WallpaperApplyResult.Success(setOf(WallpaperDestination.LOCK)) else
                applyLock(platform.render(wallpaper, lockOverlay()))
        } else if (homeChanged) {
            restoreLockAfterHome()
        }
        val result = if (results.size == 1) results.values.first() else merge(results.getValue(WallpaperDestination.HOME), results.getValue(WallpaperDestination.LOCK))
        val applied = when (result) {
            is WallpaperApplyResult.Success -> result.applied
            is WallpaperApplyResult.Partial -> result.applied
            else -> emptySet()
        }
        recordApplied(wallpaper.id, applied)
        result
    }

    /** Draws NOOR's own lock wallpaper again after the home wallpaper changed, in case the phone copied the home one over it. */
    private suspend fun restoreLockAfterHome() {
        if (isLiveOnLock()) return
        val pref = withContext(Dispatchers.IO) { dao.preference(WallpaperDestination.LOCK.name) } ?: return
        if (pref.lastAppliedAt == null) return
        val wallpaper = pref.selectedWallpaperId?.let { byId(it) } ?: return
        applyLock(platform.render(wallpaper, lockOverlay()))
    }

    /** True when NOOR's live wallpaper is on the home screen (with or without a wallpaper chosen for it here). */
    fun isLiveOnHome(): Boolean = platform.isNoorLiveOnHome()

    /**
     * Takes NOOR off the home screen: the phone's default wallpaper comes back. Android does not let
     * an app read the wallpaper that was there before, so that exact picture cannot be restored.
     *
     * When the live wallpaper is one picture for both screens, the lock screen first gets a still
     * NOOR wallpaper of its own, so it keeps its design and reminder.
     */
    suspend fun removeFromHome(): Boolean = applyMutex.withLock {
        withContext(Dispatchers.IO) {
            if (platform.isNoorLiveOnHome() && platform.lockMirrorsHome()) {
                dao.preference(WallpaperDestination.LOCK.name)?.selectedWallpaperId?.let { byId(it) }?.let { w ->
                    applyLock(platform.render(w, lockOverlay()))
                }
            }
            settings.setLiveWanted(false)
            if (!platform.clearHome()) return@withContext false
            val home = dao.preference(WallpaperDestination.HOME.name)?.toDomain() ?: defaultPref(WallpaperDestination.HOME)
            dao.upsertPreference(home.copy(selectedWallpaperId = null, lastAppliedAt = null, rotationEnabled = false).toEntity())
            true
        }
    }

    /**
     * True when the lock screen shows NOOR's live wallpaper, or is meant to.
     *
     * Before Android 14 a live wallpaper is the home wallpaper, and the lock screen shows it only
     * while it has no still wallpaper of its own. Some phones leave NOOR's earlier still lock
     * wallpaper in place when Live is chosen; it then hides the live one, and NOOR used to keep
     * refreshing it. Here that leftover is taken away so the live wallpaper shows.
     */
    suspend fun isLiveOnLock(): Boolean {
        if (platform.isNoorLiveOnLock()) return true
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        if (!settings.liveWanted()) return false
        if (!platform.isNoorLiveOnHome()) {
            // Another wallpaper was chosen outside NOOR: Live is over.
            settings.setLiveWanted(false)
            return false
        }
        val id = platform.lockId()
        if (id >= 0 && (id == settings.noorLockId() || id == settings.liveLockIdBefore())) {
            platform.clearLock()
            if (platform.isNoorLiveOnLock()) return true
            // This phone keeps a lock wallpaper of its own whatever is done: Live cannot reach its lock screen.
            settings.setLiveWanted(false)
        }
        return false
    }

    /** Sets a still lock wallpaper and remembers Android's id for it, to know it again as NOOR's. */
    private suspend fun applyLock(bitmap: android.graphics.Bitmap): WallpaperApplyResult =
        platform.apply(bitmap, WallpaperDestination.LOCK).also { if (it is WallpaperApplyResult.Success) settings.setNoorLockId(platform.lockId()) }

    /** The overlay for the home screen, when the user asked for the reminder there too. */
    private suspend fun homeOverlay(): ReminderOverlayRenderer.Overlay? = if (settings.current().homeOverlay) lockOverlay() else null

    /** The "on the home screen too" switch changed: draw a still home wallpaper NOOR set again, with or without the reminder. */
    suspend fun homeOverlayChanged() = applyMutex.withLock {
        withContext(Dispatchers.IO) {
            if (platform.isNoorLiveOnHome()) return@withContext
            val pref = dao.preference(WallpaperDestination.HOME.name) ?: return@withContext
            if (pref.lastAppliedAt == null) return@withContext
            val wallpaper = pref.selectedWallpaperId?.let { byId(it) } ?: return@withContext
            if (platform.apply(platform.render(wallpaper, homeOverlay()), WallpaperDestination.HOME) is WallpaperApplyResult.Success) restoreLockAfterHome()
        }
    }

    suspend fun addPhoto(context: android.content.Context, uri: android.net.Uri): Wallpaper? = app.noor.platform.wallpaper.PhotoWallpapers.add(context, uri)

    fun deletePhoto(id: String) = app.noor.platform.wallpaper.PhotoWallpapers.delete(id)

    /** Selects [id] as the lock design for the live wallpaper and returns Android's live-wallpaper picker. */
    suspend fun prepareLive(id: String): Intent {
        // A still lock wallpaper NOOR set earlier would hide the live one on older Android: note which it is.
        val hadLock = withContext(Dispatchers.IO) { dao.preference(WallpaperDestination.LOCK.name)?.lastAppliedAt != null }
        settings.setLiveLockIdBefore(if (hadLock) platform.lockId() else -1)
        settings.setLiveWanted(true)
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
            val liveLock = isLiveOnLock()
            val liveHome = platform.isNoorLiveOnHome()
            // One pick for both screens when both change together, so they never drift apart.
            var shared: Wallpaper? = null
            var homeChanged = false
            // Home first, lock last: see apply().
            for (dest in listOf(WallpaperDestination.HOME, WallpaperDestination.LOCK)) {
                val pref = dao.preference(dest.name)?.toDomain()
                if (!eligible(dest, pref)) continue
                val pool = WallpaperCatalog.all.filter { pref?.favouritesOnly != true || it.id in favourites }.ifEmpty { WallpaperCatalog.all }
                val next = shared?.takeIf { s -> pool.any { it.id == s.id } }
                    ?: ContentRotationPolicy.pickShuffled(pool, { it.id }, dao.recent(dest.name, 10_000)) ?: continue
                shared = next
                if (if (dest == WallpaperDestination.LOCK) liveLock else liveHome) {
                    // The live wallpaper redraws itself from the saved selection. A still picture here would replace it.
                    recordApplied(next.id, setOf(dest), rotated = true)
                    done += dest
                    continue
                }
                val result = if (dest == WallpaperDestination.LOCK) applyLock(platform.render(next, lockOverlay()))
                else platform.apply(platform.render(next, homeOverlay()), dest)
                if (result is WallpaperApplyResult.Success) {
                    recordApplied(next.id, setOf(dest), rotated = true)
                    done += dest
                    if (dest == WallpaperDestination.HOME) homeChanged = true
                }
            }
            if (liveLock && liveHome && done.size == 1) {
                // One live wallpaper on both screens is one design: the other screen follows.
                shared?.let { recordApplied(it.id, setOf(WallpaperDestination.LOCK, WallpaperDestination.HOME) - done, rotated = true) }
            }
            if (homeChanged && WallpaperDestination.LOCK !in done) restoreLockAfterHome()
            done
        }
    }

    /** Re-renders the NOOR lock wallpaper with the new active reminder (only if the user enabled it). */
    suspend fun refreshLockReminder(): Boolean = applyMutex.withLock {
        withContext(Dispatchers.IO) {
            // A still home wallpaper that carries the reminder is drawn again first (home before lock: see apply()).
            refreshHomeOverlay()
            // Live wallpaper draws the current reminder itself; never overwrite it with a static image.
            if (isLiveOnLock()) {
                settings.setLockOverlayRenderedDate(java.time.LocalDate.now().toString())
                return@withContext true
            }
            val overlay = lockOverlay() ?: return@withContext false
            val pref = dao.preference(WallpaperDestination.LOCK.name) ?: return@withContext false
            val id = pref.selectedWallpaperId ?: return@withContext false
            if (pref.lastAppliedAt == null) return@withContext false
            val wallpaper = byId(id) ?: return@withContext false
            applyLock(platform.render(wallpaper, overlay)) is WallpaperApplyResult.Success
        }
    }

    private suspend fun refreshHomeOverlay(): Boolean {
        if (!settings.current().homeOverlay || platform.isNoorLiveOnHome()) return false
        val pref = dao.preference(WallpaperDestination.HOME.name) ?: return false
        if (pref.lastAppliedAt == null) return false
        val wallpaper = pref.selectedWallpaperId?.let { byId(it) } ?: return false
        val overlay = lockOverlay() ?: return false
        return platform.apply(platform.render(wallpaper, overlay), WallpaperDestination.HOME) is WallpaperApplyResult.Success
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
