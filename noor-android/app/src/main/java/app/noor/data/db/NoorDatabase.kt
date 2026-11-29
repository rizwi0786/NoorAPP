package app.noor.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * NOOR local database. Schema JSON is exported to app/schemas for migration review.
 * Future schema changes MUST add a Migration (or AutoMigration) — never destructive
 * migration in production (05 §3).
 */
@Database(
    entities = [
        ReligiousContentEntity::class,
        ContentTranslationEntity::class,
        ContentCategoryEntity::class,
        ContentSourceEntity::class,
        ContentFavouriteEntity::class,
        ContentHiddenEntity::class,
        ContentHistoryEntity::class,
        ContentRotationStateEntity::class,
        ContentReportEntity::class,
        WallpaperFavouriteEntity::class,
        WallpaperDestinationPreferenceEntity::class,
        WallpaperHistoryEntity::class,
        PrayerScheduleEntity::class,
        PrayerAdjustmentEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class NoorDatabase : RoomDatabase() {
    abstract fun contentDao(): ContentDao
    abstract fun wallpaperDao(): WallpaperDao
    abstract fun prayerDao(): PrayerDao

    companion object {
        const val NAME = "noor.db"
    }
}
