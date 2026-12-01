package app.noor.domain.prayer

import app.noor.domain.model.AsrSchool
import app.noor.domain.model.CalculationMethod
import app.noor.domain.model.HighLatitudeRule
import app.noor.domain.model.CurrentPrayer
import app.noor.domain.model.Forenoon
import app.noor.domain.model.ForenoonTimes
import app.noor.domain.model.NextPrayer
import app.noor.domain.model.PrayerCalculationPreferences
import app.noor.domain.model.PrayerDaySchedule
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/**
 * On-device astronomical prayer-time calculation (offline, no coordinates leave the device).
 *
 * Uses the widely published solar-position formulas (as in the PrayTimes.org reference
 * algorithm): solar declination and equation of time, hour angle for a given sun altitude,
 * and the shadow-ratio definition of Asr. Results are *calculated* times and may differ
 * from a local mosque or authority; users can apply per-prayer minute offsets.
 */
object PrayerTimeCalculator {

    const val PROVIDER_ID = "noor-local-astronomical-v1"
    private const val SUNRISE_ANGLE = 0.833

    /** Returns null when the sun does not rise/set on this date at this latitude (polar day/night). */
    fun calculate(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zone: ZoneId,
        prefs: PrayerCalculationPreferences,
        locationLabel: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): PrayerDaySchedule? {
        val raw = computeSolarHours(date, latitude, longitude, prefs.method, prefs.asrSchool, prefs.highLatitudeRule)
            ?: return null
        val utcMidnight = date.atStartOfDay(ZoneOffset.UTC).toInstant()
        val times = PrayerName.entries.map { name ->
            // Local-solar hours -> UTC hours.
            val utcHours = raw.getValue(name) - longitude / 15.0
            val minutes = (utcHours * 60.0).roundToLong() + (prefs.adjustments[name] ?: 0)
            PrayerTime(name, ZonedDateTime.ofInstant(utcMidnight.plusSeconds(minutes * 60), zone))
        }
        return PrayerDaySchedule(
            date = date,
            zone = zone,
            times = times,
            provider = PROVIDER_ID,
            method = prefs.method,
            asrSchool = prefs.asrSchool,
            locationLabel = locationLabel,
            computedAt = nowMillis,
            hasManualAdjustments = prefs.adjustments.values.any { it != 0 },
        )
    }

    /**
     * The ongoing period at [now]. Between sunrise and Dhuhr it is one of the Hanafi [Forenoon] periods.
     * Before today's Fajr it is still last night's Isha; [yesterday] gives its exact start
     * (otherwise today's Isha − 1 day is used, which differs by about a minute).
     */
    fun currentPrayer(today: PrayerDaySchedule, tomorrow: PrayerDaySchedule?, now: Instant, yesterday: PrayerDaySchedule? = null): CurrentPrayer? {
        val all = (yesterday?.times.orEmpty() + today.times + tomorrow?.times.orEmpty()).sortedBy { it.time.toInstant() }
        if (all.isEmpty()) return null
        val idx = all.indexOfLast { !it.time.toInstant().isAfter(now) }
        if (idx < 0) {
            val isha = today.times.firstOrNull { it.name == PrayerName.ISHA } ?: return null
            return CurrentPrayer(PrayerName.ISHA, isha.time.minusDays(1), all.first().time)
        }
        val started = all[idx]
        val end = all.getOrNull(idx + 1)?.time
            ?: today.times.firstOrNull { it.name == PrayerName.FAJR }?.time?.plusDays(if (started.time.toLocalDate() == today.date) 1 else 2)
            ?: return null
        if (started.name == PrayerName.SUNRISE) {
            val day = listOfNotNull(yesterday, today, tomorrow).firstOrNull { d -> d.times.any { it.name == PrayerName.SUNRISE && it.time == started.time } }
            val f = day?.let { forenoon(it) }
            if (f != null) {
                return when {
                    now.isBefore(f.ishraq.toInstant()) -> CurrentPrayer(started.name, started.time, f.ishraq, Forenoon.BEFORE_ISHRAQ)
                    now.isBefore(f.chasht.toInstant()) -> CurrentPrayer(started.name, f.ishraq, f.chasht, Forenoon.ISHRAQ)
                    now.isBefore(f.dahwaKubra.toInstant()) -> CurrentPrayer(started.name, f.chasht, f.dahwaKubra, Forenoon.CHASHT)
                    else -> CurrentPrayer(started.name, f.dahwaKubra, end, Forenoon.ZAWAL)
                }
            }
        }
        return CurrentPrayer(started.name, started.time, end)
    }

    /** Ishraq starts this long after sunrise (common Hanafi timetables). */
    const val ISHRAQ_AFTER_SUNRISE_MINUTES = 20L

    /**
     * Hanafi forenoon times. The shari day (nahar shar'i) runs from Fajr (subh sadiq) to sunset
     * (Maghrib): Chasht (the preferred Duha time) starts once a quarter of it has passed, and
     * Dahwa-e-Kubra, its midpoint, begins the makruh time that lasts until zawal / Dhuhr.
     */
    fun forenoon(day: PrayerDaySchedule): ForenoonTimes? {
        fun t(n: PrayerName) = day.times.firstOrNull { it.name == n }?.time
        val fajr = t(PrayerName.FAJR) ?: return null
        val sunrise = t(PrayerName.SUNRISE) ?: return null
        val dhuhr = t(PrayerName.DHUHR) ?: return null
        val maghrib = t(PrayerName.MAGHRIB) ?: return null
        val nahar = java.time.Duration.between(fajr, maghrib)
        if (nahar.isNegative || !sunrise.isBefore(dhuhr)) return null
        val dahwa = fajr.plus(nahar.dividedBy(2)).let { if (it.isAfter(dhuhr)) dhuhr else it }
        val ishraq = sunrise.plusMinutes(ISHRAQ_AFTER_SUNRISE_MINUTES).let { if (it.isAfter(dahwa)) dahwa else it }
        val chasht = fajr.plus(nahar.dividedBy(4)).let { if (it.isBefore(ishraq)) ishraq else if (it.isAfter(dahwa)) dahwa else it }
        return ForenoonTimes(ishraq, chasht, dahwa)
    }

    /** Next entry after [now] using today's and tomorrow's schedules. */
    fun nextPrayer(today: PrayerDaySchedule, tomorrow: PrayerDaySchedule?, now: Instant, includeSunrise: Boolean = false): NextPrayer? {
        val all = (today.times + (tomorrow?.times ?: emptyList()))
            .filter { includeSunrise || it.name.isPrayer }
            .sortedBy { it.time.toInstant() }
        val idx = all.indexOfFirst { it.time.toInstant().isAfter(now) }
        if (idx < 0) return null
        return NextPrayer(all[idx], all.getOrNull(idx - 1))
    }

    internal fun computeSolarHours(
        date: LocalDate,
        lat: Double,
        lng: Double,
        method: CalculationMethod,
        school: AsrSchool,
        highLat: HighLatitudeRule,
    ): Map<PrayerName, Double>? {
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - lng / (15.0 * 24.0)

        // Two refinement passes using the previous estimate as the day portion.
        var fajr = 5.0; var sunrise = 6.0; var dhuhr = 12.0; var asr = 13.0
        var sunset = 18.0; var maghrib = 18.0; var isha = 18.0
        repeat(2) {
            fajr = sunAngleTime(jd, lat, method.fajrAngle, fajr / 24, ccw = true)
            sunrise = sunAngleTime(jd, lat, SUNRISE_ANGLE, sunrise / 24, ccw = true)
            dhuhr = midDay(jd, dhuhr / 24)
            asr = asrTime(jd, lat, school.shadowFactor, asr / 24)
            sunset = sunAngleTime(jd, lat, SUNRISE_ANGLE, sunset / 24, ccw = false)
            maghrib = method.maghribAngle?.let { sunAngleTime(jd, lat, it, maghrib / 24, ccw = false) } ?: sunset
            isha = method.ishaAngle?.let { sunAngleTime(jd, lat, it, isha / 24, ccw = false) } ?: isha
        }
        if (sunrise.isNaN() || sunset.isNaN() || dhuhr.isNaN()) return null

        if (method.ishaMinutes != null) isha = maghrib + method.ishaMinutes / 60.0

        // High-latitude adjustment for Fajr/Isha (and angle-based Maghrib).
        val night = (sunrise + 24.0) - sunset
        fun portion(angle: Double) = night * when (highLat) {
            HighLatitudeRule.MIDDLE_OF_NIGHT -> 0.5
            HighLatitudeRule.SEVENTH_OF_NIGHT -> 1.0 / 7.0
            HighLatitudeRule.TWILIGHT_ANGLE -> angle / 60.0
        }
        val fajrPortion = portion(method.fajrAngle)
        if (fajr.isNaN() || (sunrise - fajr) > fajrPortion) fajr = sunrise - fajrPortion
        if (method.ishaAngle != null) {
            val ishaPortion = portion(method.ishaAngle)
            if (isha.isNaN() || (isha - sunset) > ishaPortion) isha = sunset + ishaPortion
        }
        if (method.maghribAngle != null) {
            val p = portion(method.maghribAngle)
            if (maghrib.isNaN() || (maghrib - sunset) > p) maghrib = sunset + p
        }
        if (asr.isNaN()) return null

        return mapOf(
            PrayerName.FAJR to fajr,
            PrayerName.SUNRISE to sunrise,
            PrayerName.DHUHR to dhuhr,
            PrayerName.ASR to asr,
            PrayerName.MAGHRIB to maghrib,
            PrayerName.ISHA to isha,
        )
    }

    /** Sunrise, solar noon and sunset (upper limb with standard refraction). Null in polar day/night. */
    data class SunTimes(val sunrise: ZonedDateTime, val solarNoon: ZonedDateTime, val sunset: ZonedDateTime)

    fun sunTimes(date: LocalDate, latitude: Double, longitude: Double, zone: ZoneId): SunTimes? {
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - longitude / (15.0 * 24.0)
        var rise = 6.0; var noon = 12.0; var set = 18.0
        repeat(2) {
            rise = sunAngleTime(jd, latitude, SUNRISE_ANGLE, rise / 24, ccw = true)
            noon = midDay(jd, noon / 24)
            set = sunAngleTime(jd, latitude, SUNRISE_ANGLE, set / 24, ccw = false)
        }
        if (rise.isNaN() || set.isNaN()) return null
        val utcMidnight = date.atStartOfDay(ZoneOffset.UTC).toInstant()
        fun at(h: Double) = ZonedDateTime.ofInstant(utcMidnight.plusSeconds(((h - longitude / 15.0) * 60.0).roundToLong() * 60), zone)
        return SunTimes(at(rise), at(noon), at(set))
    }

    // --- Astronomy -----------------------------------------------------------------------

    private data class SunPosition(val declination: Double, val equation: Double)

    private fun sunPosition(jd: Double): SunPosition {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = darcsin(dsin(e) * dsin(l))
        return SunPosition(decl, eqt)
    }

    private fun midDay(jd: Double, t: Double): Double = fixHour(12.0 - sunPosition(jd + t).equation)

    private fun sunAngleTime(jd: Double, lat: Double, angle: Double, t: Double, ccw: Boolean): Double {
        val decl = sunPosition(jd + t).declination
        val noon = midDay(jd, t)
        val cosH = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))
        if (cosH < -1.0 || cosH > 1.0) return Double.NaN
        val h = darccos(cosH) / 15.0
        return noon + if (ccw) -h else h
    }

    private fun asrTime(jd: Double, lat: Double, factor: Int, t: Double): Double {
        val decl = sunPosition(jd + t).declination
        val angle = -darccot(factor + dtan(abs(lat - decl)))
        return sunAngleTime(jd, lat, angle, t, ccw = false)
    }

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year; var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun dsin(d: Double) = sin(Math.toRadians(d))
    private fun dcos(d: Double) = cos(Math.toRadians(d))
    private fun dtan(d: Double) = tan(Math.toRadians(d))
    private fun darcsin(x: Double) = Math.toDegrees(asin(x))
    private fun darccos(x: Double) = Math.toDegrees(acos(x))
    private fun darctan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun darccot(x: Double) = Math.toDegrees(atan(1.0 / x))
    private fun fixAngle(a: Double) = fix(a, 360.0)
    private fun fixHour(a: Double) = fix(a, 24.0)
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }
}
