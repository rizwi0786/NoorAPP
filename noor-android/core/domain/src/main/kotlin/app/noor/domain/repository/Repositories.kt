package app.noor.domain.repository

import app.noor.domain.model.ContentCategory
import app.noor.domain.model.ContentFilter
import app.noor.domain.model.ContentSource
import app.noor.domain.model.ContentWithUserState
import app.noor.domain.model.DestinationPreference
import app.noor.domain.model.LocationSnapshot
import app.noor.domain.model.PrayerDaySchedule
import app.noor.domain.model.ReligiousContent
import app.noor.domain.model.RotationEventSource
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperApplyResult
import app.noor.domain.model.WallpaperCategory
import app.noor.domain.model.WallpaperDestination
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class ContentQuery(
    val filter: ContentFilter = ContentFilter.COMBINED,
    val categoryId: String? = null,
    val search: String = "",
    val favouritesOnly: Boolean = false,
    val includeHidden: Boolean = false,
)

interface ContentRepository {
    fun observeActiveContent(): Flow<ContentWithUserState?>
    fun observeLibrary(query: ContentQuery): Flow<List<ContentWithUserState>>
    fun observeContent(id: String): Flow<ContentWithUserState?>
    fun observeCategories(): Flow<List<ContentCategory>>
    suspend fun sources(): List<ContentSource>
    suspend fun ensureSeeded()
    /** Returns the newly active content, or null if nothing was eligible / rotation skipped. */
    suspend fun rotate(source: RotationEventSource): ReligiousContent?
    suspend fun setFavourite(contentId: String, favourite: Boolean)
    suspend fun setHidden(contentId: String, hidden: Boolean)
    suspend fun reportIssue(contentId: String, reason: String, note: String)
    suspend fun setActive(contentId: String)
}

enum class PrayerRefreshReason { APP_START, DATE_CHANGED, TIMEZONE_CHANGED, LOCATION_CHANGED, SETTINGS_CHANGED, USER_REQUEST }

interface PrayerRepository {
    fun observeToday(): Flow<PrayerDaySchedule?>
    fun observeLocation(): Flow<LocationSnapshot?>
    suspend fun schedule(date: LocalDate): PrayerDaySchedule?
    /** Sunrise / solar noon / sunset for the saved location (not cached; cheap to compute). */
    suspend fun sunTimes(date: LocalDate): app.noor.domain.prayer.PrayerTimeCalculator.SunTimes?
    suspend fun refresh(reason: PrayerRefreshReason)
    suspend fun setLocation(snapshot: LocationSnapshot)
    suspend fun clearLocation()
}

interface WallpaperRepository {
    fun catalog(): List<Wallpaper>
    fun byId(id: String): Wallpaper?
    fun observeCatalog(category: WallpaperCategory?, amoledOnly: Boolean, favouritesOnly: Boolean): Flow<List<Pair<Wallpaper, Boolean>>>
    fun observeDestinationPreferences(): Flow<Map<WallpaperDestination, DestinationPreference>>
    suspend fun apply(id: String, destination: WallpaperDestination): WallpaperApplyResult
    suspend fun setFavourite(id: String, favourite: Boolean)
    suspend fun updateDestinationPreference(pref: DestinationPreference)
    /** Rotates destinations whose rotation is enabled for [source]. Returns applied destinations. */
    suspend fun rotateEligible(source: RotationEventSource, reminderChanged: Boolean = false): Set<WallpaperDestination>
}
