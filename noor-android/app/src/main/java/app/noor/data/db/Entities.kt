package app.noor.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "religious_content",
    indices = [Index("content_type"), Index("category_id"), Index("review_status")],
)
data class ReligiousContentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "source_id") val sourceId: String,
    @ColumnInfo(name = "reference_key") val referenceKey: String,
    /** Verbatim source Arabic. Never modified in place. */
    @ColumnInfo(name = "arabic_text") val arabicText: String,
    @ColumnInfo(name = "review_status") val reviewStatus: String,
    @ColumnInfo(name = "reviewed_by") val reviewedBy: String?,
    @ColumnInfo(name = "reviewed_at") val reviewedAt: Long?,
    @ColumnInfo(name = "content_hash") val contentHash: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean,
    @ColumnInfo(name = "surah_number") val surahNumber: Int?,
    @ColumnInfo(name = "ayah_number") val ayahNumber: Int?,
    @ColumnInfo(name = "surah_name_ar") val surahNameAr: String?,
    @ColumnInfo(name = "surah_name_en") val surahNameEn: String?,
    @ColumnInfo(name = "surah_meaning_en") val surahMeaningEn: String?,
    /** Presentation hint: length of a source-prepended Basmala on ayah 1 (text itself unchanged). */
    @ColumnInfo(name = "basmala_prefix_length", defaultValue = "0") val basmalaPrefixLength: Int,
    @ColumnInfo(name = "external_id") val externalId: String?,
    @ColumnInfo(name = "title_en") val titleEn: String?,
    @ColumnInfo(name = "title_ur") val titleUr: String?,
    @ColumnInfo(name = "attribution_en") val attributionEn: String?,
    @ColumnInfo(name = "attribution_ur") val attributionUr: String?,
    @ColumnInfo(name = "hadith_grade") val gradeEn: String?,
    @ColumnInfo(name = "hadith_grade_ur") val gradeUr: String?,
    @ColumnInfo(name = "grading_authority") val gradingAuthority: String?,
    @ColumnInfo(name = "explanation_en") val explanationEn: String?,
    @ColumnInfo(name = "explanation_ur") val explanationUr: String?,
    @ColumnInfo(name = "source_url") val sourceUrl: String?,
    @ColumnInfo(name = "source_version") val sourceVersion: String?,
)

@Entity(
    tableName = "content_translation",
    foreignKeys = [
        ForeignKey(
            entity = ReligiousContentEntity::class,
            parentColumns = ["id"],
            childColumns = ["content_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["content_id", "language_code", "translator_or_edition"], unique = true)],
)
data class ContentTranslationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "content_id") val contentId: String,
    @ColumnInfo(name = "language_code") val languageCode: String,
    val text: String,
    @ColumnInfo(name = "translator_or_edition") val translatorOrEdition: String,
    @ColumnInfo(name = "license_name") val licenseName: String?,
    @ColumnInfo(name = "license_url") val licenseUrl: String?,
)

@Entity(tableName = "content_category")
data class ContentCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
)

@Entity(tableName = "content_source")
data class ContentSourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val language: String,
    @ColumnInfo(name = "license_name") val licenseName: String,
    @ColumnInfo(name = "license_url") val licenseUrl: String?,
    val url: String?,
    val notice: String,
    val edition: String?,
)

@Entity(tableName = "content_favourite")
data class ContentFavouriteEntity(
    @PrimaryKey @ColumnInfo(name = "content_id") val contentId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "content_hidden")
data class ContentHiddenEntity(
    @PrimaryKey @ColumnInfo(name = "content_id") val contentId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "content_history",
    indices = [Index("shown_at"), Index(value = ["content_id", "shown_at"])],
)
data class ContentHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "content_id") val contentId: String,
    @ColumnInfo(name = "trigger_type") val triggerType: String,
    @ColumnInfo(name = "shown_at") val shownAt: Long,
    @ColumnInfo(name = "destination_surface") val destinationSurface: String?,
)

/** Single-row table (id = 0) so active content and history change in one Room transaction. */
@Entity(tableName = "content_rotation_state")
data class ContentRotationStateEntity(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = "active_content_id") val activeContentId: String?,
    @ColumnInfo(name = "last_rotated_at") val lastRotatedAt: Long?,
    @ColumnInfo(name = "pending_unlock_at") val pendingUnlockAt: Long?,
)

@Entity(tableName = "content_report", indices = [Index("content_id")])
data class ContentReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "content_id") val contentId: String,
    @ColumnInfo(name = "content_hash") val contentHash: String,
    val reason: String,
    val note: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "wallpaper_favourite")
data class WallpaperFavouriteEntity(
    @PrimaryKey @ColumnInfo(name = "wallpaper_id") val wallpaperId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "wallpaper_destination_preference")
data class WallpaperDestinationPreferenceEntity(
    @PrimaryKey val destination: String,
    @ColumnInfo(name = "selected_wallpaper_id") val selectedWallpaperId: String?,
    @ColumnInfo(name = "rotation_enabled") val rotationEnabled: Boolean,
    @ColumnInfo(name = "rotation_mode") val rotationMode: String,
    @ColumnInfo(name = "favourites_only") val favouritesOnly: Boolean,
    @ColumnInfo(name = "last_applied_at") val lastAppliedAt: Long?,
    @ColumnInfo(name = "last_rotated_at") val lastRotatedAt: Long?,
)

@Entity(tableName = "wallpaper_history", indices = [Index(value = ["destination", "applied_at"])])
data class WallpaperHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "wallpaper_id") val wallpaperId: String,
    val destination: String,
    @ColumnInfo(name = "applied_at") val appliedAt: Long,
)

@Entity(
    tableName = "prayer_schedule",
    indices = [
        // Uniqueness is enforced by the composite primary key (date|zone|provider|method|school|rule|lat|lng|offsets).
        Index(value = ["local_date", "timezone_id", "provider", "calculation_method", "asr_school"]),
    ],
)
data class PrayerScheduleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    @ColumnInfo(name = "latitude_rounded") val latitudeRounded: Double,
    @ColumnInfo(name = "longitude_rounded") val longitudeRounded: Double,
    @ColumnInfo(name = "location_label") val locationLabel: String,
    @ColumnInfo(name = "timezone_id") val timezoneId: String,
    val provider: String,
    @ColumnInfo(name = "calculation_method") val calculationMethod: String,
    @ColumnInfo(name = "asr_school") val asrSchool: String,
    /** ISO-8601 offset date-times. */
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
    @ColumnInfo(name = "is_manual_override") val isManualOverride: Boolean,
)

@Entity(tableName = "prayer_adjustment")
data class PrayerAdjustmentEntity(
    @PrimaryKey @ColumnInfo(name = "prayer_name") val prayerName: String,
    @ColumnInfo(name = "offset_minutes") val offsetMinutes: Int,
)

data class ContentWithTranslations(
    @Embedded val content: ReligiousContentEntity,
    @Relation(parentColumn = "id", entityColumn = "content_id")
    val translations: List<ContentTranslationEntity>,
)
