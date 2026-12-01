package app.noor.domain.model

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

enum class PrayerName(val isPrayer: Boolean) {
    FAJR(true), SUNRISE(false), DHUHR(true), ASR(true), MAGHRIB(true), ISHA(true)
}

/**
 * Calculation methods with their published twilight angles.
 * [ishaMinutes] is used instead of an angle by methods that define Isha as a fixed interval after Maghrib.
 */
enum class CalculationMethod(
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaMinutes: Int? = null,
    /** Methods that define Maghrib by a twilight angle rather than sunset. */
    val maghribAngle: Double? = null,
) {
    MUSLIM_WORLD_LEAGUE(18.0, 17.0),
    KARACHI(18.0, 18.0),
    EGYPTIAN(19.5, 17.5),
    UMM_AL_QURA(18.5, null, ishaMinutes = 90),
    ISNA(15.0, 15.0),
    DUBAI(18.2, 18.2),
    KUWAIT(18.0, 17.5),
    QATAR(18.0, null, ishaMinutes = 90),
    SINGAPORE(20.0, 18.0),
    TURKEY(18.0, 17.0),
    MOONSIGHTING_COMMITTEE(18.0, 18.0),
    TEHRAN(17.7, 14.0, maghribAngle = 4.5),
}

enum class AsrSchool(val shadowFactor: Int) {
    /** Shafi'i, Maliki, Hanbali — shadow length equals object height. */
    STANDARD(1),
    /** Hanafi — shadow length is twice the object height. */
    HANAFI(2),
}

enum class HighLatitudeRule { MIDDLE_OF_NIGHT, SEVENTH_OF_NIGHT, TWILIGHT_ANGLE }

enum class LocationMode { DEVICE, MANUAL_CITY, MANUAL_COORDINATES, NOT_SET }

data class LocationSnapshot(
    /** Rounded for privacy (≈1 km) before storage. */
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val timezoneId: String,
    val mode: LocationMode,
    val capturedAt: Long,
)

data class PrayerCalculationPreferences(
    val method: CalculationMethod = CalculationMethod.MUSLIM_WORLD_LEAGUE,
    val asrSchool: AsrSchool = AsrSchool.STANDARD,
    val highLatitudeRule: HighLatitudeRule = HighLatitudeRule.MIDDLE_OF_NIGHT,
    val adjustments: Map<PrayerName, Int> = emptyMap(),
)

data class PrayerTime(val name: PrayerName, val time: ZonedDateTime)

data class PrayerDaySchedule(
    val date: LocalDate,
    val zone: ZoneId,
    val times: List<PrayerTime>,
    val provider: String,
    val method: CalculationMethod,
    val asrSchool: AsrSchool,
    val locationLabel: String,
    val computedAt: Long,
    val hasManualAdjustments: Boolean,
) {
    fun time(name: PrayerName): ZonedDateTime = times.first { it.name == name }.time
}

/**
 * The ongoing period: the latest entry (prayer or sunrise) that has started, and when it ends
 * (the following entry). E.g. between Dhuhr and Asr → DHUHR, start = Dhuhr, end = Asr.
 */
data class CurrentPrayer(
    val name: PrayerName,
    val start: ZonedDateTime,
    val end: ZonedDateTime,
    /** Set between sunrise and Dhuhr (then [name] is SUNRISE): which forenoon period is shown instead. */
    val forenoon: Forenoon? = null,
) {
    /**
     * True in the two forbidden (makruh) stretches, where the screen shows what comes next and when
     * it starts ([end]) instead of an ongoing prayer: Ishraq after sunrise, Dhuhr after Dahwa-e-Kubra.
     */
    val upcoming: Boolean get() = forenoon == Forenoon.BEFORE_ISHRAQ || forenoon == Forenoon.ZAWAL

    /** 0..1 elapsed fraction of the period. */
    fun progress(now: java.time.Instant): Float {
        val total = java.time.Duration.between(start.toInstant(), end.toInstant()).seconds.coerceAtLeast(1)
        val done = java.time.Duration.between(start.toInstant(), now).seconds.coerceIn(0, total)
        return done.toFloat() / total
    }
    fun remaining(now: java.time.Instant): java.time.Duration =
        java.time.Duration.between(now, end.toInstant()).let { if (it.isNegative) java.time.Duration.ZERO else it }
}

/**
 * Hanafi periods between sunrise and Dhuhr, shown instead of "Sunrise" (which is not a prayer):
 *  - BEFORE_ISHRAQ: sunrise → Ishraq (makruh; shows "Next · Ishraq")
 *  - ISHRAQ:        Ishraq → Chasht
 *  - CHASHT:        Chasht (Duha) → Dahwa-e-Kubra
 *  - ZAWAL:         Dahwa-e-Kubra → Dhuhr (makruh; shows "Next · Dhuhr")
 */
enum class Forenoon { BEFORE_ISHRAQ, ISHRAQ, CHASHT, ZAWAL }

/** The forenoon boundaries of one day, see [Forenoon]. */
data class ForenoonTimes(val ishraq: ZonedDateTime, val chasht: ZonedDateTime, val dahwaKubra: ZonedDateTime)

/** The next upcoming entry (prayer or sunrise) relative to [now]. */
data class NextPrayer(val prayer: PrayerTime, val previous: PrayerTime?)
