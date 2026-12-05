package app.noor.data.repository

import app.noor.BuildConfig
import app.noor.data.db.ContentDao
import app.noor.data.db.ContentFavouriteEntity
import app.noor.data.db.ContentHiddenEntity
import app.noor.data.db.ContentReportEntity
import app.noor.data.db.ContentWithTranslations
import app.noor.data.prefs.SettingsRepository
import app.noor.data.seed.ContentSeeder
import app.noor.domain.model.ContentCategory
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentRotationState
import app.noor.domain.model.ContentSource
import app.noor.domain.model.ContentType
import app.noor.domain.model.ContentWithUserState
import app.noor.domain.model.HadithMeta
import app.noor.domain.model.QuranMeta
import app.noor.domain.model.ReligiousContent
import app.noor.domain.model.ReviewStatus
import app.noor.domain.model.RotationEventSource
import app.noor.domain.model.Translation
import app.noor.domain.repository.ContentQuery
import app.noor.domain.repository.ContentRepository
import app.noor.domain.rotation.ContentRotationPolicy
import app.noor.domain.rotation.RotationCandidate
import app.noor.domain.rotation.RotationReconciler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.Normalizer
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ContentRepositoryImpl @Inject constructor(
    private val dao: ContentDao,
    private val seeder: ContentSeeder,
    private val settings: SettingsRepository,
) : ContentRepository {

    /** Debug builds preview imported-but-unreviewed records (clearly badged); release never does. */
    private val allowUnreviewed = BuildConfig.ALLOW_UNREVIEWED_CONTENT
    private val rotationMutex = Mutex()

    private fun displayable(status: ReviewStatus) = ContentRotationPolicy.isEligibleStatus(status, allowUnreviewed)

    private val allContent: Flow<List<ReligiousContent>> = dao.observeAll()
        .map { rows -> rows.map { it.toDomain() }.filter { displayable(it.reviewStatus) } }
        .flowOn(Dispatchers.Default)

    private val userState = combine(dao.observeFavouriteIds(), dao.observeHiddenIds()) { f, h -> f.toSet() to h.toSet() }

    override fun observeActiveContent(): Flow<ContentWithUserState?> =
        dao.observeActiveId().distinctUntilChanged().flatMapLatest { id ->
            if (id == null) flowOf(null) else observeContent(id)
        }

    override fun observeContent(id: String): Flow<ContentWithUserState?> =
        combine(dao.observeById(id), userState) { row, (favs, hidden) ->
            row?.toDomain()?.takeIf { displayable(it.reviewStatus) }?.let { ContentWithUserState(it, it.id in favs, it.id in hidden) }
        }

    override fun observeLibrary(query: ContentQuery): Flow<List<ContentWithUserState>> =
        combine(allContent, userState) { items, (favs, hidden) ->
            val needle = normalizeForSearch(query.search)
            items.asSequence()
                .filter { query.filter.accepts(it.type) }
                .filter { query.categoryId == null || it.categoryId == query.categoryId }
                .map { ContentWithUserState(it, it.id in favs, it.id in hidden) }
                .filter { query.includeHidden || !it.isHidden }
                .filter { !query.favouritesOnly || it.isFavourite }
                .filter { needle.isEmpty() || it.content.matches(needle) }
                .toList()
        }.flowOn(Dispatchers.Default)

    override fun observeCategories(): Flow<List<ContentCategory>> =
        dao.observeCategories().map { list -> list.map { ContentCategory(it.id, it.name) }.sortedWith(ContentCategory.editorialOrder) }

    override suspend fun sources(): List<ContentSource> = dao.sources().map {
        ContentSource(it.id, it.name, it.language, it.licenseName, it.licenseUrl, it.url, it.notice, it.edition)
    }

    override suspend fun ensureSeeded() {
        seeder.seedIfNeeded()
    }

    override suspend fun rotate(source: RotationEventSource): ReligiousContent? = rotationMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val prefs = settings.current().content
            if (source == RotationEventSource.UNLOCK) dao.markPendingUnlock(now)
            val stateRow = dao.rotationState()
            // A reminder that a content update withdrew is no reminder at all: choose a new one now
            // instead of leaving the screen empty until the next unlock or interval.
            val activeId = stateRow?.activeContentId?.takeIf { id ->
                dao.getById(id)?.content?.let { it.isActive && displayable(ReviewStatus.valueOf(it.reviewStatus)) } == true
            }
            val state = ContentRotationState(activeId, stateRow?.lastRotatedAt, stateRow?.pendingUnlockAt)
            val decision = RotationReconciler.decide(source, now, state, prefs.trigger, prefs.fallbackInterval)
            if (decision is RotationReconciler.Decision.Skip) {
                // The unlock was received and handled (debounced or not applicable) — nothing to replay later.
                if (source == RotationEventSource.UNLOCK) dao.clearPendingUnlock()
                return@withContext null
            }
            val effective = (decision as RotationReconciler.Decision.Rotate).source
            val candidates = dao.rotationRows().map {
                RotationCandidate(
                    id = it.id,
                    type = ContentType.valueOf(it.contentType),
                    categoryId = it.categoryId,
                    reviewStatus = ReviewStatus.valueOf(it.reviewStatus),
                    isActive = it.isActive,
                    isFavourite = it.isFavourite,
                    isHidden = it.isHidden,
                    length = it.textLength,
                )
            }
            val recent = dao.recentHistoryIds(prefs.avoidRecentCount.coerceAtLeast(1))
            val next = ContentRotationPolicy.selectNext(candidates, recent, state.activeContentId, prefs, allowUnreviewed)
            if (next == null) {
                if (source == RotationEventSource.UNLOCK) dao.clearPendingUnlock()
                return@withContext null
            }
            dao.activate(next.id, effective.name, now, surface = null)
            // Keep history bounded (~90 days).
            dao.pruneHistory(now - 90L * 24 * 3_600_000)
            dao.getById(next.id)?.toDomain()
        }
    }

    override suspend fun setActive(contentId: String) = withContext(Dispatchers.IO) {
        dao.activate(contentId, RotationEventSource.MANUAL.name, System.currentTimeMillis(), surface = "library")
    }

    override suspend fun setFavourite(contentId: String, favourite: Boolean) = withContext(Dispatchers.IO) {
        if (favourite) dao.addFavourite(ContentFavouriteEntity(contentId, System.currentTimeMillis())) else dao.removeFavourite(contentId)
    }

    override suspend fun setHidden(contentId: String, hidden: Boolean) = withContext(Dispatchers.IO) {
        if (hidden) dao.addHidden(ContentHiddenEntity(contentId, System.currentTimeMillis())) else dao.removeHidden(contentId)
    }

    override suspend fun reportIssue(contentId: String, reason: String, note: String) = withContext(Dispatchers.IO) {
        val hash = dao.getById(contentId)?.content?.contentHash ?: ""
        dao.insertReport(ContentReportEntity(contentId = contentId, contentHash = hash, reason = reason, note = note, createdAt = System.currentTimeMillis()))
    }

    // --- mapping ----------------------------------------------------------------------

    private fun ReligiousContent.matches(needle: String): Boolean =
        normalizeForSearch(referenceKey).contains(needle) ||
            translations.any { normalizeForSearch(it.text).contains(needle) } ||
            normalizeForSearch(arabicText).contains(needle) ||
            (quran?.surahNameEnglish?.let { normalizeForSearch(it).contains(needle) } ?: false) ||
            (hadith?.titleEn?.let { normalizeForSearch(it).contains(needle) } ?: false)

    companion object {
        private val ARABIC_MARKS = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640\\uFEFF]")

        /**
         * Search-only normalization (stored/displayed text is never altered): lowercases,
         * strips Latin accents, Arabic diacritics/tatweel, unifies alef/ya/ta-marbuta forms.
         */
        fun normalizeForSearch(s: String): String {
            if (s.isEmpty()) return s
            val decomposed = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFKD)
            return decomposed
                .replace(ARABIC_MARKS, "")
                .replace(Regex("[\\u0622\\u0623\\u0625\\u0671]"), "ا")
                .replace('ى', 'ي')
                .replace('ة', 'ه')
                .replace(Regex("[\\u0300-\\u036f]"), "")
                .trim()
        }

        fun ContentWithTranslations.toDomain(): ReligiousContent {
            val c = content
            val type = ContentType.valueOf(c.contentType)
            return ReligiousContent(
                id = c.id,
                type = type,
                categoryId = c.categoryId,
                referenceKey = c.referenceKey,
                arabicText = c.arabicText,
                translations = translations.mapNotNull { t ->
                    val lang = ContentLanguage.entries.firstOrNull { it.code == t.languageCode } ?: return@mapNotNull null
                    Translation(lang, t.text, t.translatorOrEdition)
                },
                reviewStatus = runCatching { ReviewStatus.valueOf(c.reviewStatus) }.getOrDefault(ReviewStatus.NEEDS_METADATA),
                reviewedBy = c.reviewedBy,
                quran = if (type == ContentType.QURAN && c.surahNumber != null && c.ayahNumber != null) {
                    QuranMeta(c.surahNumber, c.ayahNumber, c.surahNameAr ?: "", c.surahNameEn ?: "", c.surahMeaningEn ?: "", c.basmalaPrefixLength)
                } else null,
                hadith = if (type == ContentType.HADITH) {
                    HadithMeta(
                        externalId = c.externalId ?: "",
                        titleEn = c.titleEn,
                        titleUr = c.titleUr,
                        attributionEn = c.attributionEn,
                        attributionUr = c.attributionUr,
                        gradeEn = c.gradeEn,
                        gradeUr = c.gradeUr,
                        gradingAuthority = c.gradingAuthority,
                        explanationEn = c.explanationEn,
                        explanationUr = c.explanationUr,
                        sourceUrl = c.sourceUrl,
                        sourceVersion = c.sourceVersion,
                    )
                } else null,
                contentHash = c.contentHash,
            )
        }
    }
}
