package app.noor.data.seed

import android.content.Context
import androidx.room.withTransaction
import app.noor.data.db.ContentCategoryEntity
import app.noor.data.db.ContentSourceEntity
import app.noor.data.db.ContentTranslationEntity
import app.noor.data.db.NoorDatabase
import app.noor.data.db.ReligiousContentEntity
import app.noor.data.prefs.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class AssetContentFile(
    val schema: Int,
    val contentVersion: Int,
    val generatedAt: String,
    val sources: List<AssetSource>,
    val categories: List<AssetCategory>,
    val items: List<AssetItem>,
)

@Serializable
data class AssetSource(
    val id: String,
    val name: String,
    val language: String,
    val licenseName: String,
    val licenseUrl: String? = null,
    val url: String? = null,
    val notice: String,
    val edition: String? = null,
)

@Serializable
data class AssetCategory(val id: String, val name: String)

@Serializable
data class AssetItem(
    val id: String,
    val type: String,
    val category: String,
    val ref: String,
    val ar: String,
    val en: String,
    val ur: String,
    val sourceAr: String,
    val sourceEn: String,
    val sourceUr: String,
    val hash: String,
    val status: String,
    val reviewedBy: String? = null,
    val reviewedAt: String? = null,
    val surah: Int? = null,
    val ayah: Int? = null,
    val surahAr: String? = null,
    val surahEn: String? = null,
    val surahEnMeaning: String? = null,
    val basmalaPrefix: Int = 0,
    val externalId: String? = null,
    val titleEn: String? = null,
    val titleUr: String? = null,
    val attributionEn: String? = null,
    val attributionUr: String? = null,
    val gradeEn: String? = null,
    val gradeUr: String? = null,
    val gradingAuthority: String? = null,
    val explanationEn: String? = null,
    val explanationUr: String? = null,
    val sourceUrl: String? = null,
    val sourceVersion: String? = null,
)

/**
 * Imports the bundled, pre-validated content asset into Room.
 *  - Idempotent and versioned: runs only when the asset's contentVersion is newer.
 *  - Validates each record's content hash; mismatches are imported as NEEDS_METADATA (never displayed).
 *  - Records removed from the asset are WITHDRAWN (kept for audit, removed from rotation); topics
 *    removed from the asset are deleted, so a re-listing leaves no empty filters behind.
 */
@Singleton
class ContentSeeder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: NoorDatabase,
    private val settings: SettingsRepository,
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun seedIfNeeded(): Int = mutex.withLock {
        withContext(Dispatchers.IO) {
            val file = context.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { json.decodeFromString<AssetContentFile>(it.readText()) }
            val seeded = settings.seededContentVersion()
            if (seeded >= file.contentVersion && db.contentDao().count() > 0) return@withContext 0
            import(file)
            settings.setSeededContentVersion(file.contentVersion)
            file.items.size
        }
    }

    /** Imports a verified remote feed if it is newer than what is installed. */
    suspend fun importRemote(file: AssetContentFile): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (file.contentVersion <= settings.seededContentVersion()) return@withContext false
            import(file)
            settings.setSeededContentVersion(file.contentVersion)
            true
        }
    }

    internal suspend fun import(file: AssetContentFile) {
        val dao = db.contentDao()
        val sourcesById = file.sources.associateBy { it.id }
        val content = file.items.map { it.toEntity() }
        val translations = file.items.flatMap { item ->
            listOf(
                Triple("en", item.en, item.sourceEn),
                Triple("ur", item.ur, item.sourceUr),
            ).map { (lang, text, sourceId) ->
                val src = sourcesById[sourceId]
                ContentTranslationEntity(
                    id = "${item.id}:$lang:$sourceId",
                    contentId = item.id,
                    languageCode = lang,
                    text = text,
                    translatorOrEdition = sourceId,
                    licenseName = src?.licenseName,
                    licenseUrl = src?.licenseUrl,
                )
            }
        }
        db.withTransaction {
            dao.upsertSources(file.sources.map { ContentSourceEntity(it.id, it.name, it.language, it.licenseName, it.licenseUrl, it.url, it.notice, it.edition) })
            dao.upsertCategories(file.categories.map { ContentCategoryEntity(it.id, it.name) })
            dao.deleteCategoriesExcept(file.categories.map { it.id })
            dao.upsertContent(content)
            dao.upsertTranslations(translations)
            val incoming = file.items.mapTo(HashSet()) { it.id }
            val removed = dao.allIds().filterNot { it in incoming }
            if (removed.isNotEmpty()) dao.withdraw(removed)
        }
    }

    private fun AssetItem.toEntity(): ReligiousContentEntity {
        val hashOk = sha256(ar, en, ur) == hash
        val effectiveStatus = if (hashOk) status else "NEEDS_METADATA"
        return ReligiousContentEntity(
            id = id,
            contentType = type,
            categoryId = category,
            sourceId = sourceAr,
            referenceKey = ref,
            arabicText = ar,
            reviewStatus = effectiveStatus,
            reviewedBy = reviewedBy,
            reviewedAt = reviewedAt?.let { runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() },
            contentHash = hash,
            isActive = hashOk,
            surahNumber = surah,
            ayahNumber = ayah,
            surahNameAr = surahAr,
            surahNameEn = surahEn,
            surahMeaningEn = surahEnMeaning,
            basmalaPrefixLength = basmalaPrefix,
            externalId = externalId,
            titleEn = titleEn,
            titleUr = titleUr,
            attributionEn = attributionEn,
            attributionUr = attributionUr,
            gradeEn = gradeEn,
            gradeUr = gradeUr,
            gradingAuthority = gradingAuthority,
            explanationEn = explanationEn,
            explanationUr = explanationUr,
            sourceUrl = sourceUrl,
            sourceVersion = sourceVersion,
        )
    }

    companion object {
        const val ASSET_PATH = "content/noor_content.json"

        /** Must match tools/content-import/build_content.mjs: sha256(ar + NUL + en + NUL + ur). */
        fun sha256(vararg parts: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val bytes = md.digest(parts.joinToString("\u0000").toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
