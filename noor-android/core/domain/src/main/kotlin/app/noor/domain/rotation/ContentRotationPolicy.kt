package app.noor.domain.rotation

import app.noor.domain.model.ContentSelectionPreferences
import app.noor.domain.model.ContentType
import app.noor.domain.model.ReviewStatus
import kotlin.random.Random

/** Lightweight projection of a content row used for rotation decisions. */
data class RotationCandidate(
    val id: String,
    val type: ContentType,
    val categoryId: String,
    val reviewStatus: ReviewStatus,
    val isActive: Boolean,
    val isFavourite: Boolean,
    val isHidden: Boolean,
    /** Longest of the Arabic (without a source-prepended Basmala) and translation texts, in chars. */
    val length: Int = 0,
)

/**
 * Chooses the next reminder. Pure and deterministic given a [Random], so it is fully unit-tested.
 *
 * Rules (FR-004/FR-005, 05 §3):
 *  - Only VERIFIED + active records are eligible, unless [allowUnreviewed] (debug builds only),
 *    which additionally admits PENDING_REVIEW/IMPORTED records. REJECTED/WITHDRAWN never appear.
 *  - Respects Quran/Hadith/Combined filter, hidden items, excluded categories, favourites-only.
 *  - Never repeats the current item when an alternative exists, and avoids the last N shown,
 *    shrinking the window gracefully when the eligible pool is small.
 */
object ContentRotationPolicy {

    fun isEligibleStatus(status: ReviewStatus, allowUnreviewed: Boolean): Boolean = when (status) {
        ReviewStatus.VERIFIED -> true
        ReviewStatus.PENDING_REVIEW, ReviewStatus.IMPORTED -> allowUnreviewed
        ReviewStatus.NEEDS_METADATA, ReviewStatus.REJECTED, ReviewStatus.WITHDRAWN -> false
    }

    fun eligible(
        candidates: List<RotationCandidate>,
        prefs: ContentSelectionPreferences,
        allowUnreviewed: Boolean,
    ): List<RotationCandidate> {
        val base = candidates.filter {
            it.isActive &&
                isEligibleStatus(it.reviewStatus, allowUnreviewed) &&
                prefs.filter.accepts(it.type) &&
                !it.isHidden &&
                it.categoryId !in prefs.excludedCategoryIds
        }
        // Prefer reminders that fit the chosen length; never leave the pool empty because of it.
        val sized = base.filter { prefs.maxLength.accepts(it.type, it.length) }.ifEmpty { base }
        if (!prefs.favouritesOnly) return sized
        val favs = sized.filter { it.isFavourite }
        return favs.ifEmpty { sized } // no favourites yet: fall back rather than show nothing
    }

    /**
     * @param recentIds ids shown most-recent-first (from content_history).
     */
    fun selectNext(
        candidates: List<RotationCandidate>,
        recentIds: List<String>,
        currentId: String?,
        prefs: ContentSelectionPreferences,
        allowUnreviewed: Boolean,
        random: Random = Random.Default,
    ): RotationCandidate? {
        val pool = eligible(candidates, prefs, allowUnreviewed)
        if (pool.isEmpty()) return null
        if (pool.size == 1) return pool.first()

        val withoutCurrent = pool.filter { it.id != currentId }
        // Window can be at most pool.size - 1 so at least one candidate always remains.
        val window = prefs.avoidRecentCount.coerceIn(0, withoutCurrent.size - 1)
        val avoid = recentIds.asSequence().distinct().take(window).toSet()
        val fresh = withoutCurrent.filter { it.id !in avoid }
        val choices = fresh.ifEmpty { withoutCurrent }
        return choices[random.nextInt(choices.size)]
    }

    /** Generic avoid-recent pick used for wallpaper rotation per destination. */
    fun <T> pickAvoidingRecent(
        pool: List<T>,
        idOf: (T) -> String,
        recentIds: List<String>,
        currentId: String?,
        avoidCount: Int,
        random: Random = Random.Default,
    ): T? {
        if (pool.isEmpty()) return null
        if (pool.size == 1) return pool.first()
        val withoutCurrent = pool.filter { idOf(it) != currentId }
        val window = avoidCount.coerceIn(0, withoutCurrent.size - 1)
        val avoid = recentIds.asSequence().distinct().take(window).toSet()
        val choices = withoutCurrent.filter { idOf(it) !in avoid }.ifEmpty { withoutCurrent }
        return choices[random.nextInt(choices.size)]
    }

    /**
     * Shuffle-bag pick: every item in [pool] is shown once, in random order, before any repeats.
     * [history] is newest first. Rounds are rebuilt by replaying it oldest first: a round ends once
     * every item has been shown. A new round also skips the most recent half, so the end of one
     * round never runs straight into the start of the next.
     */
    fun <T> pickShuffled(pool: List<T>, idOf: (T) -> String, history: List<String>, random: Random = Random.Default): T? {
        if (pool.size <= 1) return pool.firstOrNull()
        val ids = pool.mapTo(HashSet(), idOf)
        val round = HashSet<String>()
        for (h in history.asReversed()) {
            if (h !in ids) continue
            round += h
            if (round.size == ids.size) round.clear()
        }
        val recent = history.asSequence().filter { it in ids }.take(pool.size / 2).toSet()
        val unseen = pool.filter { idOf(it) !in round }
        val choices = unseen.filter { idOf(it) !in recent }.ifEmpty { unseen }
        return choices[random.nextInt(choices.size)]
    }
}
