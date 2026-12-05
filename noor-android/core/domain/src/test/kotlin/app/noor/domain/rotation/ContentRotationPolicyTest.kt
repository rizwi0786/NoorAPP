package app.noor.domain.rotation

import app.noor.domain.model.ContentFilter
import app.noor.domain.model.ContentSelectionPreferences
import app.noor.domain.model.ContentType
import app.noor.domain.model.ReviewStatus
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.random.Random

class ContentRotationPolicyTest {

    private fun c(
        id: String,
        type: ContentType = ContentType.QURAN,
        status: ReviewStatus = ReviewStatus.VERIFIED,
        cat: String = "a",
        fav: Boolean = false,
        hidden: Boolean = false,
        active: Boolean = true,
    ) = RotationCandidate(id, type, cat, status, active, fav, hidden)

    private val prefs = ContentSelectionPreferences()

    @Test
    fun unverifiedContent_neverEligible_inReleaseMode() {
        val pool = listOf(c("1", status = ReviewStatus.PENDING_REVIEW), c("2", status = ReviewStatus.IMPORTED), c("3"))
        repeat(50) {
            val next = ContentRotationPolicy.selectNext(pool, emptyList(), null, prefs, allowUnreviewed = false, Random(it))
            assertThat(next!!.id).isEqualTo("3")
        }
    }

    @Test
    fun rejectedAndWithdrawn_neverEligible_evenInDebug() {
        val pool = listOf(c("1", status = ReviewStatus.REJECTED), c("2", status = ReviewStatus.WITHDRAWN), c("3", status = ReviewStatus.NEEDS_METADATA))
        assertThat(ContentRotationPolicy.selectNext(pool, emptyList(), null, prefs, allowUnreviewed = true)).isNull()
    }

    @Test
    fun inactiveRecords_areExcluded() {
        val pool = listOf(c("1", active = false), c("2"))
        assertThat(ContentRotationPolicy.selectNext(pool, emptyList(), null, prefs, false)!!.id).isEqualTo("2")
    }

    @Test
    fun filter_quranOnly_and_hadithOnly() {
        val pool = listOf(c("q", ContentType.QURAN), c("h", ContentType.HADITH))
        val q = ContentRotationPolicy.selectNext(pool, emptyList(), null, prefs.copy(filter = ContentFilter.QURAN_ONLY), false)
        val h = ContentRotationPolicy.selectNext(pool, emptyList(), null, prefs.copy(filter = ContentFilter.HADITH_ONLY), false)
        assertThat(q!!.id).isEqualTo("q")
        assertThat(h!!.id).isEqualTo("h")
    }

    @Test
    fun hiddenAndExcludedCategories_areNeverShown() {
        val pool = listOf(c("1", hidden = true), c("2", cat = "x"), c("3", cat = "y"))
        repeat(30) {
            val next = ContentRotationPolicy.selectNext(pool, emptyList(), null, prefs.copy(excludedCategoryIds = setOf("x")), false, Random(it))
            assertThat(next!!.id).isEqualTo("3")
        }
    }

    @Test
    fun neverRepeatsCurrent_whenAlternativeExists() {
        val pool = listOf(c("1"), c("2"))
        repeat(50) {
            assertThat(ContentRotationPolicy.selectNext(pool, emptyList(), "1", prefs, false, Random(it))!!.id).isEqualTo("2")
        }
    }

    @Test
    fun avoidsRecentWindow() {
        val pool = (1..10).map { c(it.toString()) }
        val recent = listOf("1", "2", "3", "4", "5", "6", "7", "8")
        repeat(50) {
            val id = ContentRotationPolicy.selectNext(pool, recent, "1", prefs.copy(avoidRecentCount = 8), false, Random(it))!!.id
            assertThat(id).isAnyOf("9", "10")
        }
    }

    @Test
    fun recentWindowShrinks_whenPoolIsSmall() {
        val pool = listOf(c("1"), c("2"), c("3"))
        val recent = listOf("1", "2", "3")
        // Window clamps to pool.size-1 excluding current => some item other than current is always chosen.
        repeat(30) {
            val next = ContentRotationPolicy.selectNext(pool, recent, "1", prefs.copy(avoidRecentCount = 50), false, Random(it))
            assertThat(next).isNotNull()
            assertThat(next!!.id).isNotEqualTo("1")
        }
    }

    @Test
    fun favouritesOnly_fallsBackWhenNoFavourites() {
        val none = listOf(c("1"), c("2"))
        assertThat(ContentRotationPolicy.selectNext(none, emptyList(), null, prefs.copy(favouritesOnly = true), false)).isNotNull()
        val some = listOf(c("1"), c("2", fav = true))
        repeat(20) {
            assertThat(ContentRotationPolicy.selectNext(some, emptyList(), null, prefs.copy(favouritesOnly = true), false, Random(it))!!.id).isEqualTo("2")
        }
    }

    @Test
    fun pickAvoidingRecent_generic() {
        val pool = listOf("a", "b", "c")
        repeat(20) {
            assertThat(ContentRotationPolicy.pickAvoidingRecent(pool, { it }, listOf("b"), "a", 5, Random(it))).isEqualTo("c")
        }
    }

    @Test
    fun pickShuffled_showsEveryItemBeforeRepeating() {
        val pool = (1..50).map { "w$it" }
        val rnd = Random(7)
        val history = ArrayDeque<String>()
        val shown = mutableListOf<String>()
        repeat(500) {
            val next = ContentRotationPolicy.pickShuffled(pool, { it }, history, rnd)!!
            shown += next; history.addFirst(next)
        }
        // Every full round of 50 contains each wallpaper exactly once.
        for (r in 0 until 10) assertThat(shown.subList(r * 50, r * 50 + 50).toSet()).hasSize(50)
        // No wallpaper comes back within 25 changes, even across rounds.
        for (i in shown.indices) assertThat(shown.subList(maxOf(0, i - 25), i)).doesNotContain(shown[i])
        // Rounds are reshuffled, not replayed.
        assertThat(shown.subList(50, 100)).isNotEqualTo(shown.subList(100, 150))
    }

    @Test
    fun pickShuffled_smallPoolNeverRepeatsBackToBack() {
        val pool = listOf("a", "b")
        val history = ArrayDeque<String>()
        repeat(20) { val n = ContentRotationPolicy.pickShuffled(pool, { it }, history)!!; assertThat(n).isNotEqualTo(history.firstOrNull()); history.addFirst(n) }
    }

    @Test
    fun shortLength_prefersShortItems_butNeverEmptiesPool() {
        val pool = listOf(
            c("short").copy(length = 100),
            c("long").copy(length = 600),
            c("hadith", ContentType.HADITH).copy(length = 250),
        )
        repeat(40) {
            val id = ContentRotationPolicy.selectNext(pool, emptyList(), null, prefs.copy(maxLength = app.noor.domain.model.ReminderLength.SHORT), false, Random(it))!!.id
            assertThat(id).isAnyOf("short", "hadith")
        }
        val onlyLong = listOf(c("a").copy(length = 900), c("b").copy(length = 800))
        assertThat(ContentRotationPolicy.selectNext(onlyLong, emptyList(), null, prefs, false)).isNotNull()
    }
}
