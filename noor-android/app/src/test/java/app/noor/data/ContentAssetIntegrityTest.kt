package app.noor.data

import app.noor.data.repository.ContentRepositoryImpl
import app.noor.data.seed.AssetContentFile
import app.noor.data.seed.ContentSeeder
import app.noor.domain.model.ContentCategory
import app.noor.ui.util.contentCategoryLabel
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/**
 * Release-blocking content integrity checks (07 §4) on the bundled asset. These run on the JVM
 * against the exact file shipped in the APK.
 */
class ContentAssetIntegrityTest {

    companion object {
        private lateinit var asset: AssetContentFile

        @BeforeClass @JvmStatic
        fun load() {
            val file = listOf(
                File("src/main/assets/content/noor_content.json"),
                File("app/src/main/assets/content/noor_content.json"),
            ).first { it.exists() }
            asset = Json { ignoreUnknownKeys = true }.decodeFromString(file.readText(Charsets.UTF_8))
        }
    }

    /** The list is curated by hand, so its size is a floor, not a fixed number: a sudden drop means a broken build. */
    @Test fun hasExpectedVolume() {
        assertThat(asset.items.count { it.type == "QURAN" }).isAtLeast(800)
        assertThat(asset.items.count { it.type == "HADITH" }).isAtLeast(250)
    }

    @Test fun everyRecordHasAKnownTopic_andEveryTopicHasATranslatedName() {
        assertThat(asset.categories.map { it.id }).containsExactlyElementsIn(ContentCategory.ORDER).inOrder()
        asset.items.forEach { assertThat(it.category).isIn(ContentCategory.ORDER) }
        ContentCategory.ORDER.forEach { id ->
            assertThat(contentCategoryLabel(id)).isNotNull()
            assertThat(asset.items.count { it.category == id && it.type == "QURAN" }).isAtLeast(10)
            assertThat(asset.items.count { it.category == id && it.type == "HADITH" }).isAtLeast(5)
        }
    }

    /**
     * Reading a verse of prostration obliges the reader to prostrate, so none may reach a lock screen by
     * surprise. Where the schools place the prostration on different verses, both are kept out.
     */
    @Test fun noVerseOfProstrationIsListed() {
        val sajdah = setOf(
            "7:206", "13:15", "16:50", "17:109", "19:58", "22:18", "22:77", "25:60", "27:25", "27:26", "32:15",
            "38:24", "41:37", "41:38", "53:62", "84:21", "96:19",
        )
        assertThat(asset.items.filter { it.type == "QURAN" }.map { it.ref }.filter { it in sajdah }).isEmpty()
    }

    @Test fun idsAreUnique() {
        assertThat(asset.items.map { it.id }).containsNoDuplicates()
        assertThat(asset.items.filter { it.type == "QURAN" }.map { it.ref }).containsNoDuplicates()
        assertThat(asset.items.mapNotNull { it.externalId }).containsNoDuplicates()
    }

    @Test fun everyHashMatchesText_soNothingWasAlteredAfterImport() {
        asset.items.forEach { assertThat(ContentSeeder.sha256(it.ar, it.en, it.ur)).isEqualTo(it.hash) }
    }

    @Test fun everyRecordHasTextAndKnownSources() {
        val sourceIds = asset.sources.map { it.id }.toSet()
        asset.items.forEach {
            assertThat(it.ar).isNotEmpty(); assertThat(it.en).isNotEmpty(); assertThat(it.ur).isNotEmpty()
            assertThat(sourceIds).containsAtLeastElementsIn(setOf(it.sourceAr, it.sourceEn, it.sourceUr))
        }
    }

    @Test fun quranRecordsHaveValidReferences() {
        asset.items.filter { it.type == "QURAN" }.forEach {
            assertThat(it.surah).isIn(1..114)
            assertThat(it.ayah!!).isAtLeast(1)
            assertThat(it.ref).isEqualTo("${it.surah}:${it.ayah}")
            assertThat(it.basmalaPrefix).isAtMost(it.ar.length)
        }
    }

    @Test fun hadithRecordsHaveSourcedGradeAndAttribution() {
        asset.items.filter { it.type == "HADITH" }.forEach {
            assertThat(it.gradeEn).isNotEmpty()
            assertThat(it.attributionEn).isNotEmpty()
            assertThat(it.gradingAuthority).isNotEmpty()
            assertThat(it.sourceUrl).startsWith("https://hadeethenc.com/")
        }
    }

    @Test fun nothingIsVerifiedWithoutANamedReviewer() {
        asset.items.filter { it.status == "VERIFIED" }.forEach {
            assertThat(it.reviewedBy).isNotEmpty()
            assertThat(it.reviewedAt).isNotEmpty()
        }
        assertThat(asset.items.map { it.status }.toSet()).containsAnyOf("PENDING_REVIEW", "VERIFIED")
    }

    @Test fun tanzilNoticeIsRetained() {
        val tanzil = asset.sources.first { it.id == "tanzil-uthmani" }
        assertThat(tanzil.notice).contains("Tanzil Project")
        assertThat(tanzil.notice).contains("tanzil.net")
    }

    @Test fun searchNormalization_isLenientButNeverUsedForDisplay() {
        assertThat(ContentRepositoryImpl.normalizeForSearch("Ṣaḥīḥ")).isEqualTo("sahih")
        // Diacritics and alef variants fold together for search.
        assertThat(ContentRepositoryImpl.normalizeForSearch("ٱلرَّحْمَٰنِ")).isEqualTo(ContentRepositoryImpl.normalizeForSearch("الرحمن"))
    }
}
