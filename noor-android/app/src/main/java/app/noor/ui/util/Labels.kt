package app.noor.ui.util

import androidx.annotation.StringRes
import app.noor.R
import app.noor.domain.model.AsrSchool
import app.noor.domain.model.CalculationMethod
import app.noor.domain.model.ClockFont
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.ClockStyle
import app.noor.domain.model.HighLatitudeRule
import app.noor.domain.model.CurrentPrayer
import app.noor.domain.model.Forenoon
import app.noor.domain.model.PrayerName
import app.noor.domain.model.ReviewStatus
import app.noor.domain.model.RotationInterval
import app.noor.domain.model.WallpaperCategory

@StringRes fun PrayerName.label(): Int = when (this) {
    PrayerName.FAJR -> R.string.prayer_fajr
    PrayerName.SUNRISE -> R.string.prayer_sunrise
    PrayerName.DHUHR -> R.string.prayer_dhuhr
    PrayerName.ASR -> R.string.prayer_asr
    PrayerName.MAGHRIB -> R.string.prayer_maghrib
    PrayerName.ISHA -> R.string.prayer_isha
}

/** Name of the ongoing period; between sunrise and Dhuhr: Ishraq / Chasht, or Dhuhr when it is next. */
@StringRes fun CurrentPrayer.titleRes(): Int = when (forenoon) {
    Forenoon.BEFORE_ISHRAQ, Forenoon.ISHRAQ -> R.string.prayer_ishraq
    Forenoon.CHASHT -> R.string.prayer_chasht
    Forenoon.ZAWAL -> R.string.prayer_dhuhr
    null -> name.label()
}

/** "Now", or "Next" in the makruh stretches (see [CurrentPrayer.upcoming]). */
@StringRes fun CurrentPrayer.stateRes(): Int = if (upcoming) R.string.prayer_next else R.string.lock_now

/** Which prayer icon fits: sunrise-like for Ishraq, sun for Chasht and Dhuhr. */
val CurrentPrayer.iconName: PrayerName get() = when (forenoon) {
    Forenoon.BEFORE_ISHRAQ, Forenoon.ISHRAQ -> PrayerName.SUNRISE
    Forenoon.CHASHT, Forenoon.ZAWAL -> PrayerName.DHUHR
    null -> name
}

/** The time shown with the name: when an upcoming one starts, else when this one started. */
val CurrentPrayer.shownTime: java.time.ZonedDateTime get() = if (upcoming) end else start

@StringRes fun CalculationMethod.label(): Int = when (this) {
    CalculationMethod.MUSLIM_WORLD_LEAGUE -> R.string.method_mwl
    CalculationMethod.KARACHI -> R.string.method_karachi
    CalculationMethod.EGYPTIAN -> R.string.method_egypt
    CalculationMethod.UMM_AL_QURA -> R.string.method_umm_al_qura
    CalculationMethod.ISNA -> R.string.method_isna
    CalculationMethod.DUBAI -> R.string.method_dubai
    CalculationMethod.KUWAIT -> R.string.method_kuwait
    CalculationMethod.QATAR -> R.string.method_qatar
    CalculationMethod.SINGAPORE -> R.string.method_singapore
    CalculationMethod.TURKEY -> R.string.method_turkey
    CalculationMethod.MOONSIGHTING_COMMITTEE -> R.string.method_moonsighting
    CalculationMethod.TEHRAN -> R.string.method_tehran
}

@StringRes fun AsrSchool.label(): Int = when (this) {
    AsrSchool.STANDARD -> R.string.asr_standard
    AsrSchool.HANAFI -> R.string.asr_hanafi
}

@StringRes fun HighLatitudeRule.label(): Int = when (this) {
    HighLatitudeRule.MIDDLE_OF_NIGHT -> R.string.highlat_middle
    HighLatitudeRule.SEVENTH_OF_NIGHT -> R.string.highlat_seventh
    HighLatitudeRule.TWILIGHT_ANGLE -> R.string.highlat_angle
}

@StringRes fun RotationInterval.label(): Int = when (this) {
    RotationInterval.OFF -> R.string.interval_off
    RotationInterval.HOUR_1 -> R.string.interval_1h
    RotationInterval.HOURS_3 -> R.string.interval_3h
    RotationInterval.HOURS_6 -> R.string.interval_6h
    RotationInterval.DAILY -> R.string.interval_daily
}

@StringRes fun WallpaperCategory.label(): Int = when (this) {
    WallpaperCategory.PHOTOS -> R.string.wp_cat_photos
    WallpaperCategory.GEOMETRIC -> R.string.wp_cat_geometric
    WallpaperCategory.ARCHES -> R.string.wp_cat_arches
    WallpaperCategory.NIGHT -> R.string.wp_cat_night
    WallpaperCategory.MINIMAL -> R.string.wp_cat_minimal
    WallpaperCategory.AMOLED -> R.string.wp_cat_amoled
    WallpaperCategory.GARDEN -> R.string.wp_cat_garden
}

@StringRes fun ClockStyle.label(): Int = when (this) {
    ClockStyle.DIGITAL -> R.string.clock_style_digital
    ClockStyle.DIGITAL_STACKED -> R.string.clock_style_stacked
    ClockStyle.ANALOG -> R.string.clock_style_analog
    ClockStyle.ANALOG_MINIMAL -> R.string.clock_style_analog_min
}

@StringRes fun ClockFont.label(): Int = when (this) {
    ClockFont.MODERN -> R.string.clock_font_modern
    ClockFont.ELEGANT_SERIF -> R.string.clock_font_serif
    ClockFont.MONO -> R.string.clock_font_mono
    ClockFont.THIN -> R.string.clock_font_thin
}

@StringRes fun ClockNumerals.label(): Int = when (this) {
    ClockNumerals.LOCALE -> R.string.numerals_locale
    ClockNumerals.LATIN -> R.string.numerals_latin
    ClockNumerals.ARABIC_INDIC -> R.string.numerals_arabic
    ClockNumerals.EXTENDED_ARABIC_INDIC -> R.string.numerals_urdu
}

@StringRes fun ReviewStatus.label(): Int = when (this) {
    ReviewStatus.VERIFIED -> R.string.review_verified
    ReviewStatus.PENDING_REVIEW, ReviewStatus.IMPORTED -> R.string.review_pending
    ReviewStatus.NEEDS_METADATA -> R.string.review_needs_metadata
    ReviewStatus.REJECTED, ReviewStatus.WITHDRAWN -> R.string.review_withdrawn
}

/** Localized names for NOOR topic ids (from the content asset; order: [ContentCategory.ORDER]). */
@StringRes fun contentCategoryLabel(id: String): Int? = when (id) {
    "trust_in_allah" -> R.string.cat_trust
    "patience_and_gratitude" -> R.string.cat_patience
    "mercy_forgiveness_and_repentance" -> R.string.cat_mercy
    "faith_and_knowing_allah" -> R.string.cat_faith
    "prayer_remembrance_and_dua" -> R.string.cat_prayer
    "discipline_and_self_improvement" -> R.string.cat_discipline
    "charity_and_generosity" -> R.string.cat_charity
    "good_character_and_kindness" -> R.string.cat_character
    "justice_and_honesty" -> R.string.cat_justice
    "family_and_relationships" -> R.string.cat_family
    "the_prophet_muhammad" -> R.string.cat_prophet
    "knowledge_and_reflection" -> R.string.cat_knowledge
    "the_hereafter_and_purpose_of_life" -> R.string.cat_hereafter
    else -> null
}

/** Wallpaper display names composed from palette + pattern resources. */
@StringRes fun paletteLabel(key: String): Int = when (key) {
    "emerald_night" -> R.string.pal_emerald_night
    "midnight_gold" -> R.string.pal_midnight_gold
    "desert_dawn" -> R.string.pal_desert_dawn
    "ivory_sand" -> R.string.pal_ivory_sand
    "sapphire" -> R.string.pal_sapphire
    "rose_madinah" -> R.string.pal_rose
    "amoled_gold" -> R.string.pal_amoled_gold
    "amoled_emerald" -> R.string.pal_amoled_emerald
    "teal_mist" -> R.string.pal_teal_mist
    "plum_dusk" -> R.string.pal_plum_dusk
    "olive_garden" -> R.string.pal_olive_garden
    else -> R.string.pal_amoled_silver
}

@StringRes fun patternLabel(kind: app.noor.domain.model.PatternKind): Int = when (kind) {
    app.noor.domain.model.PatternKind.STAR_8 -> R.string.pat_star8
    app.noor.domain.model.PatternKind.STAR_6_HEX -> R.string.pat_hex
    app.noor.domain.model.PatternKind.GIRIH_10 -> R.string.pat_girih
    app.noor.domain.model.PatternKind.ARABESQUE_LATTICE -> R.string.pat_lattice
    app.noor.domain.model.PatternKind.MASHRABIYA -> R.string.pat_mashrabiya
    app.noor.domain.model.PatternKind.ARCH_COLONNADE -> R.string.pat_colonnade
    app.noor.domain.model.PatternKind.MIHRAB -> R.string.pat_mihrab
    app.noor.domain.model.PatternKind.CRESCENT_SKY -> R.string.pat_crescent
    app.noor.domain.model.PatternKind.DOME_SILHOUETTE -> R.string.pat_domes
    app.noor.domain.model.PatternKind.LANTERNS -> R.string.pat_lanterns
    app.noor.domain.model.PatternKind.MINIMAL_RING -> R.string.pat_rings
    app.noor.domain.model.PatternKind.GRADIENT_VEIL -> R.string.pat_veil
    app.noor.domain.model.PatternKind.CAIRO_STAR_8 -> R.string.pat_cairo_star
    app.noor.domain.model.PatternKind.ROSETTE_12 -> R.string.pat_rosette12
    app.noor.domain.model.PatternKind.MEDALLION_12 -> R.string.pat_medallion12
    app.noor.domain.model.PatternKind.HEXAGRAM_WEAVE -> R.string.pat_hex_weave
    app.noor.domain.model.PatternKind.DECAGON_GIRIH -> R.string.pat_girih10
    app.noor.domain.model.PatternKind.ZELLIGE_STAR -> R.string.pat_zellige
    app.noor.domain.model.PatternKind.PERSIAN_TILE -> R.string.pat_persian_tile
    app.noor.domain.model.PatternKind.SAMARKAND_TILE -> R.string.pat_samarkand
    app.noor.domain.model.PatternKind.JALI_SCREEN -> R.string.pat_jali
    app.noor.domain.model.PatternKind.ARDABIL_WOOD -> R.string.pat_ardabil
    app.noor.domain.model.PatternKind.PHOTO -> R.string.pat_photo
}
