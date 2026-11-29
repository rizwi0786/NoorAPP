package app.noor.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContentDaoTest {
    private lateinit var db: NoorDatabase
    private lateinit var dao: ContentDao

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, NoorDatabase::class.java).allowMainThreadQueries().build()
        dao = db.contentDao()
    }

    @After fun tearDown() = db.close()

    private fun item(id: String, status: String = "VERIFIED") = ReligiousContentEntity(
        id = id, contentType = "QURAN", categoryId = "c", sourceId = "tanzil-uthmani", referenceKey = "1:$id",
        arabicText = "نص", reviewStatus = status, reviewedBy = null, reviewedAt = null, contentHash = "h", isActive = true,
        surahNumber = 1, ayahNumber = 1, surahNameAr = null, surahNameEn = null, surahMeaningEn = null, basmalaPrefixLength = 0,
        externalId = null, titleEn = null, titleUr = null, attributionEn = null, attributionUr = null, gradeEn = null, gradeUr = null,
        gradingAuthority = null, explanationEn = null, explanationUr = null, sourceUrl = null, sourceVersion = null,
    )

    @Test fun activate_updatesStateAndHistoryTogether_andClearsPendingUnlock() = runTest {
        dao.upsertContent(listOf(item("1"), item("2")))
        dao.markPendingUnlock(100)
        dao.activate("2", "UNLOCK", 200, null)
        val state = dao.rotationState()!!
        assertThat(state.activeContentId).isEqualTo("2")
        assertThat(state.lastRotatedAt).isEqualTo(200)
        assertThat(state.pendingUnlockAt).isNull()
        assertThat(dao.recentHistoryIds(10)).containsExactly("2")
    }

    @Test fun favouritesAndHidden_areReflectedInRotationRows() = runTest {
        dao.upsertContent(listOf(item("1"), item("2")))
        dao.addFavourite(ContentFavouriteEntity("1", 1))
        dao.addHidden(ContentHiddenEntity("2", 1))
        val rows = dao.rotationRows().associateBy { it.id }
        assertThat(rows.getValue("1").isFavourite).isTrue()
        assertThat(rows.getValue("2").isHidden).isTrue()
    }

    @Test fun withdraw_removesFromLibraryButKeepsAuditRow() = runTest {
        dao.upsertContent(listOf(item("1"), item("2")))
        dao.withdraw(listOf("2"))
        assertThat(dao.observeAll().first().map { it.content.id }).containsExactly("1")
        assertThat(dao.getById("2")!!.content.reviewStatus).isEqualTo("WITHDRAWN")
    }

    @Test fun translations_cascadeWithContent() = runTest {
        dao.upsertContent(listOf(item("1")))
        dao.upsertTranslations(listOf(ContentTranslationEntity("1:en", "1", "en", "text", "en-ahmedraza", null, null)))
        assertThat(dao.getById("1")!!.translations.single().text).isEqualTo("text")
    }
}
