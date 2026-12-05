package app.noor.domain.model

enum class ContentType { QURAN, HADITH }

/**
 * Publication workflow states (07_ISLAMIC_CONTENT_POLICY §4).
 * Only [VERIFIED] (and active) content is eligible for display in release builds.
 */
enum class ReviewStatus {
    IMPORTED, NEEDS_METADATA, PENDING_REVIEW, VERIFIED, REJECTED, WITHDRAWN;

    val isDisplayableWhenReviewed: Boolean get() = this == VERIFIED
}

enum class ContentFilter { COMBINED, QURAN_ONLY, HADITH_ONLY;

    fun accepts(type: ContentType): Boolean = when (this) {
        COMBINED -> true
        QURAN_ONLY -> type == ContentType.QURAN
        HADITH_ONLY -> type == ContentType.HADITH
    }
}

enum class ContentLanguage(val code: String) { ARABIC("ar"), ENGLISH("en"), URDU("ur") }

data class ContentCategory(val id: String, val name: String) {
    companion object {
        /** The topics in editorial order (as in the content asset). Ids not listed here sort last, by name. */
        val ORDER: List<String> = listOf(
            "trust_in_allah",
            "patience_and_gratitude",
            "mercy_forgiveness_and_repentance",
            "faith_and_knowing_allah",
            "prayer_remembrance_and_dua",
            "discipline_and_self_improvement",
            "charity_and_generosity",
            "good_character_and_kindness",
            "justice_and_honesty",
            "family_and_relationships",
            "the_prophet_muhammad",
            "knowledge_and_reflection",
            "the_hereafter_and_purpose_of_life",
        )

        val editorialOrder: Comparator<ContentCategory> =
            compareBy<ContentCategory> { c -> ORDER.indexOf(c.id).let { if (it < 0) Int.MAX_VALUE else it } }.thenBy { it.name }
    }
}

data class Translation(
    val language: ContentLanguage,
    val text: String,
    val sourceId: String,
)

/** A Quran verse or Hadith, as imported verbatim from an approved source. */
data class ReligiousContent(
    val id: String,
    val type: ContentType,
    val categoryId: String,
    /** "2:255" for Quran; "HadeethEnc #1234" for Hadith. Never derived from translated text. */
    val referenceKey: String,
    val arabicText: String,
    val translations: List<Translation>,
    val reviewStatus: ReviewStatus,
    val reviewedBy: String?,
    val quran: QuranMeta? = null,
    val hadith: HadithMeta? = null,
    val contentHash: String,
) {
    fun translation(language: ContentLanguage): Translation? = translations.firstOrNull { it.language == language }

    private val basmalaLength: Int get() = (quran?.basmalaPrefixLength ?: 0).coerceIn(0, arabicText.length)

    /**
     * Arabic for presentation only. Stored text is never altered (07 §2). Strips a leading BOM some
     * exports carry and, where the source edition prepends the Basmala to ayah 1, separates it so
     * it can be presented as a header rather than as part of the verse.
     */
    val arabicForDisplay: String get() = arabicText.substring(basmalaLength).removePrefix(BOM).trim()

    /** The Basmala header for ayah 1 when the source edition prepends it; otherwise null. */
    val basmalaHeader: String? get() = if (basmalaLength > 0) arabicText.substring(0, basmalaLength).removePrefix(BOM).trim() else null

    private companion object {
        const val BOM = "﻿"
    }
}

data class QuranMeta(
    val surahNumber: Int,
    val ayahNumber: Int,
    val surahNameArabic: String,
    val surahNameEnglish: String,
    val surahMeaningEnglish: String,
    val basmalaPrefixLength: Int = 0,
)

data class HadithMeta(
    val externalId: String,
    val titleEn: String?,
    val titleUr: String?,
    val attributionEn: String?,
    val attributionUr: String?,
    /** Grade string exactly as published by the source. Never inferred. */
    val gradeEn: String?,
    val gradeUr: String?,
    val gradingAuthority: String?,
    val explanationEn: String?,
    val explanationUr: String?,
    val sourceUrl: String?,
    val sourceVersion: String?,
)

data class ContentSource(
    val id: String,
    val name: String,
    val language: String,
    val licenseName: String,
    val licenseUrl: String?,
    val url: String?,
    val notice: String,
    val edition: String?,
)

/** A content item enriched with the user's relationship to it. */
data class ContentWithUserState(
    val content: ReligiousContent,
    val isFavourite: Boolean,
    val isHidden: Boolean,
)
