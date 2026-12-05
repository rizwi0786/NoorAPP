package app.noor.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class RotationRow(
    val id: String,
    val contentType: String,
    val categoryId: String,
    val reviewStatus: String,
    val isActive: Boolean,
    val isFavourite: Boolean,
    val isHidden: Boolean,
    val textLength: Int,
)

@Dao
interface ContentDao {

    @Transaction
    @Query("SELECT * FROM religious_content WHERE review_status NOT IN ('REJECTED','WITHDRAWN') ORDER BY content_type DESC, id")
    fun observeAll(): Flow<List<ContentWithTranslations>>

    @Transaction
    @Query("SELECT * FROM religious_content WHERE id = :id")
    fun observeById(id: String): Flow<ContentWithTranslations?>

    @Transaction
    @Query("SELECT * FROM religious_content WHERE id = :id")
    suspend fun getById(id: String): ContentWithTranslations?

    @Query(
        """
        SELECT c.id AS id, c.content_type AS contentType, c.category_id AS categoryId,
               c.review_status AS reviewStatus, c.is_active AS isActive,
               (f.content_id IS NOT NULL) AS isFavourite, (h.content_id IS NOT NULL) AS isHidden,
               MAX(length(c.arabic_text) - c.basmala_prefix_length,
                   COALESCE((SELECT MAX(length(t.text)) FROM content_translation t WHERE t.content_id = c.id), 0)) AS textLength
        FROM religious_content c
        LEFT JOIN content_favourite f ON f.content_id = c.id
        LEFT JOIN content_hidden h ON h.content_id = c.id
        """,
    )
    suspend fun rotationRows(): List<RotationRow>

    @Query("SELECT COUNT(*) FROM religious_content")
    suspend fun count(): Int

    @Query("SELECT id FROM religious_content")
    suspend fun allIds(): List<String>

    @Upsert suspend fun upsertContent(items: List<ReligiousContentEntity>)
    @Upsert suspend fun upsertTranslations(items: List<ContentTranslationEntity>)
    @Upsert suspend fun upsertCategories(items: List<ContentCategoryEntity>)
    @Upsert suspend fun upsertSources(items: List<ContentSourceEntity>)

    @Query("UPDATE religious_content SET review_status = 'WITHDRAWN', is_active = 0 WHERE id IN (:ids)")
    suspend fun withdraw(ids: List<String>)

    /** Topics that are no longer in the content (a re-listing replaced them) must not stay as empty filters. */
    @Query("DELETE FROM content_category WHERE id NOT IN (:keep)")
    suspend fun deleteCategoriesExcept(keep: List<String>)

    @Query("SELECT * FROM content_category ORDER BY name")
    fun observeCategories(): Flow<List<ContentCategoryEntity>>

    @Query("SELECT * FROM content_source ORDER BY id")
    suspend fun sources(): List<ContentSourceEntity>

    // --- user state -------------------------------------------------------------------

    @Query("SELECT content_id FROM content_favourite")
    fun observeFavouriteIds(): Flow<List<String>>

    @Query("SELECT content_id FROM content_hidden")
    fun observeHiddenIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addFavourite(e: ContentFavouriteEntity)
    @Query("DELETE FROM content_favourite WHERE content_id = :id") suspend fun removeFavourite(id: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addHidden(e: ContentHiddenEntity)
    @Query("DELETE FROM content_hidden WHERE content_id = :id") suspend fun removeHidden(id: String)

    @Insert suspend fun insertReport(e: ContentReportEntity)
    @Query("SELECT * FROM content_report ORDER BY created_at DESC")
    fun observeReports(): Flow<List<ContentReportEntity>>

    // --- rotation ---------------------------------------------------------------------

    @Query("SELECT * FROM content_rotation_state WHERE id = 0")
    suspend fun rotationState(): ContentRotationStateEntity?

    @Query("SELECT active_content_id FROM content_rotation_state WHERE id = 0")
    fun observeActiveId(): Flow<String?>

    @Upsert suspend fun setRotationState(e: ContentRotationStateEntity)
    @Insert suspend fun insertHistory(e: ContentHistoryEntity)

    @Query("SELECT content_id FROM content_history ORDER BY shown_at DESC LIMIT :limit")
    suspend fun recentHistoryIds(limit: Int): List<String>

    @Query("DELETE FROM content_history WHERE shown_at < :before")
    suspend fun pruneHistory(before: Long)

    @Query("SELECT COUNT(*) FROM content_history")
    suspend fun historyCount(): Int

    /** Atomically records the new active item and its history row (05 §3). */
    @Transaction
    suspend fun activate(contentId: String, trigger: String, now: Long, surface: String?) {
        setRotationState(
            ContentRotationStateEntity(
                activeContentId = contentId,
                lastRotatedAt = now,
                // Any pending unlock is resolved by this rotation.
                pendingUnlockAt = null,
            ),
        )
        insertHistory(ContentHistoryEntity(contentId = contentId, triggerType = trigger, shownAt = now, destinationSurface = surface))
    }

    @Transaction
    suspend fun markPendingUnlock(now: Long) {
        val prev = rotationState()
        setRotationState(
            ContentRotationStateEntity(
                activeContentId = prev?.activeContentId,
                lastRotatedAt = prev?.lastRotatedAt,
                pendingUnlockAt = now,
            ),
        )
    }

    @Query("UPDATE content_rotation_state SET pending_unlock_at = NULL WHERE id = 0")
    suspend fun clearPendingUnlock()

    @Query("DELETE FROM content_history") suspend fun clearHistory()
    @Query("DELETE FROM content_favourite") suspend fun clearFavourites()
    @Query("DELETE FROM content_hidden") suspend fun clearHidden()
    @Query("DELETE FROM content_report") suspend fun clearReports()
    @Query("DELETE FROM content_rotation_state") suspend fun clearRotationState()
    @Query("SELECT COUNT(*) FROM content_report") suspend fun reportCount(): Int
}

@Dao
interface WallpaperDao {
    @Query("SELECT wallpaper_id FROM wallpaper_favourite")
    fun observeFavouriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addFavourite(e: WallpaperFavouriteEntity)
    @Query("DELETE FROM wallpaper_favourite WHERE wallpaper_id = :id") suspend fun removeFavourite(id: String)
    @Query("SELECT wallpaper_id FROM wallpaper_favourite") suspend fun favouriteIds(): List<String>

    @Query("SELECT * FROM wallpaper_destination_preference")
    fun observePreferences(): Flow<List<WallpaperDestinationPreferenceEntity>>

    @Query("SELECT * FROM wallpaper_destination_preference WHERE destination = :destination")
    suspend fun preference(destination: String): WallpaperDestinationPreferenceEntity?

    @Upsert suspend fun upsertPreference(e: WallpaperDestinationPreferenceEntity)
    @Insert suspend fun insertHistory(e: WallpaperHistoryEntity)

    @Query("SELECT wallpaper_id FROM wallpaper_history WHERE destination = :destination ORDER BY applied_at DESC LIMIT :limit")
    suspend fun recent(destination: String, limit: Int): List<String>

    @Query("DELETE FROM wallpaper_history") suspend fun clearHistory()
    @Query("DELETE FROM wallpaper_favourite") suspend fun clearFavourites()
    @Query("DELETE FROM wallpaper_destination_preference") suspend fun clearPreferences()
}

@Dao
interface PrayerDao {
    @Query("SELECT * FROM prayer_schedule WHERE id = :id")
    suspend fun byId(id: String): PrayerScheduleEntity?

    @Query("SELECT * FROM prayer_schedule WHERE id = :id")
    fun observeById(id: String): Flow<PrayerScheduleEntity?>

    @Query("SELECT * FROM prayer_schedule ORDER BY fetched_at DESC LIMIT 1")
    suspend fun latest(): PrayerScheduleEntity?

    @Upsert suspend fun upsert(items: List<PrayerScheduleEntity>)

    @Query("DELETE FROM prayer_schedule WHERE local_date < :beforeIsoDate")
    suspend fun pruneBefore(beforeIsoDate: String)

    @Query("DELETE FROM prayer_schedule") suspend fun clear()

    @Query("SELECT * FROM prayer_adjustment")
    fun observeAdjustments(): Flow<List<PrayerAdjustmentEntity>>

    @Query("SELECT * FROM prayer_adjustment")
    suspend fun adjustments(): List<PrayerAdjustmentEntity>

    @Upsert suspend fun upsertAdjustment(e: PrayerAdjustmentEntity)
    @Query("DELETE FROM prayer_adjustment") suspend fun clearAdjustments()
}
