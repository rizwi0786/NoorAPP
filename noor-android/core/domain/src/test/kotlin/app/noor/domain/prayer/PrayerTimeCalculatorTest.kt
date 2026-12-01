package app.noor.domain.prayer

import app.noor.domain.model.AsrSchool
import app.noor.domain.model.CalculationMethod
import app.noor.domain.model.PrayerCalculationPreferences
import app.noor.domain.model.PrayerName
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class PrayerTimeCalculatorTest {

    private val makkahZone = ZoneId.of("Asia/Riyadh")

    private fun makkah(prefs: PrayerCalculationPreferences = PrayerCalculationPreferences(method = CalculationMethod.UMM_AL_QURA)) =
        PrayerTimeCalculator.calculate(LocalDate.of(2024, 6, 21), 21.4225, 39.8262, makkahZone, prefs, "Makkah")!!

    private fun assertNear(actual: ZonedDateTime, expected: String, toleranceMin: Long = 2) {
        val exp = actual.toLocalDate().atTime(LocalTime.parse(expected)).atZone(actual.zone)
        val diff = Duration.between(exp, actual).abs().toMinutes()
        assertThat(diff).isAtMost(toleranceMin)
    }

    @Test
    fun makkah_ummAlQura_matchesPublishedTimetable() {
        // Published Umm al-Qura timetable for Makkah, 21 June 2024.
        val s = makkah()
        assertNear(s.time(PrayerName.FAJR), "04:11")
        assertNear(s.time(PrayerName.SUNRISE), "05:39")
        assertNear(s.time(PrayerName.DHUHR), "12:23")
        assertNear(s.time(PrayerName.ASR), "15:42")
        assertNear(s.time(PrayerName.MAGHRIB), "19:06")
        assertNear(s.time(PrayerName.ISHA), "20:36")
    }

    @Test
    fun timesAreStrictlyOrdered() {
        val s = makkah()
        val instants = PrayerName.entries.map { s.time(it).toInstant() }
        assertThat(instants).isInStrictOrder()
    }

    @Test
    fun hanafiAsrIsLaterThanStandard() {
        val std = makkah(PrayerCalculationPreferences(method = CalculationMethod.UMM_AL_QURA, asrSchool = AsrSchool.STANDARD))
        val han = makkah(PrayerCalculationPreferences(method = CalculationMethod.UMM_AL_QURA, asrSchool = AsrSchool.HANAFI))
        assertThat(han.time(PrayerName.ASR)).isGreaterThan(std.time(PrayerName.ASR))
        assertThat(han.time(PrayerName.DHUHR)).isEqualTo(std.time(PrayerName.DHUHR))
    }

    @Test
    fun manualOffsetsAreApplied() {
        val base = makkah()
        val adjusted = makkah(
            PrayerCalculationPreferences(
                method = CalculationMethod.UMM_AL_QURA,
                adjustments = mapOf(PrayerName.FAJR to 3, PrayerName.ISHA to -5),
            ),
        )
        assertThat(Duration.between(base.time(PrayerName.FAJR), adjusted.time(PrayerName.FAJR)).toMinutes()).isEqualTo(3)
        assertThat(Duration.between(base.time(PrayerName.ISHA), adjusted.time(PrayerName.ISHA)).toMinutes()).isEqualTo(-5)
        assertThat(adjusted.hasManualAdjustments).isTrue()
    }

    @Test
    fun scheduleIsOnRequestedLocalDate_forZonesFarFromUtc() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val s = PrayerTimeCalculator.calculate(LocalDate.of(2024, 1, 10), 35.6762, 139.6503, tokyo, PrayerCalculationPreferences(), "Tokyo")!!
        PrayerName.entries.forEach { assertThat(s.time(it).toLocalDate()).isEqualTo(LocalDate.of(2024, 1, 10)) }
        val la = ZoneId.of("America/Los_Angeles")
        val s2 = PrayerTimeCalculator.calculate(LocalDate.of(2024, 7, 10), 34.0522, -118.2437, la, PrayerCalculationPreferences(method = CalculationMethod.ISNA), "LA")!!
        PrayerName.entries.forEach { assertThat(s2.time(it).toLocalDate()).isEqualTo(LocalDate.of(2024, 7, 10)) }
    }

    @Test
    fun highLatitudeSummer_stillProducesOrderedSchedule() {
        val oslo = ZoneId.of("Europe/Oslo")
        val s = PrayerTimeCalculator.calculate(LocalDate.of(2024, 6, 21), 59.9139, 10.7522, oslo, PrayerCalculationPreferences(), "Oslo")!!
        assertThat(PrayerName.entries.map { s.time(it).toInstant() }).isInOrder()
    }

    @Test
    fun polarNight_returnsNull() {
        val s = PrayerTimeCalculator.calculate(LocalDate.of(2024, 12, 21), 78.2232, 15.6267, ZoneId.of("Arctic/Longyearbyen"), PrayerCalculationPreferences(), "Svalbard")
        assertThat(s).isNull()
    }

    @Test
    fun nextPrayer_skipsSunriseByDefault_andRollsToTomorrow() {
        val today = makkah()
        val tomorrow = PrayerTimeCalculator.calculate(LocalDate.of(2024, 6, 22), 21.4225, 39.8262, makkahZone, PrayerCalculationPreferences(method = CalculationMethod.UMM_AL_QURA), "Makkah")!!
        val afterFajr = today.time(PrayerName.FAJR).plusMinutes(5).toInstant()
        assertThat(PrayerTimeCalculator.nextPrayer(today, tomorrow, afterFajr)!!.prayer.name).isEqualTo(PrayerName.DHUHR)
        val afterIsha = today.time(PrayerName.ISHA).plusMinutes(5).toInstant()
        val next = PrayerTimeCalculator.nextPrayer(today, tomorrow, afterIsha)!!
        assertThat(next.prayer.name).isEqualTo(PrayerName.FAJR)
        assertThat(next.prayer.time.toLocalDate()).isEqualTo(LocalDate.of(2024, 6, 22))
    }

    @Test
    fun sunTimes_matchSunriseAndMaghrib() {
        val sun = PrayerTimeCalculator.sunTimes(LocalDate.of(2024, 6, 21), 21.4225, 39.8262, makkahZone)!!
        assertNear(sun.sunrise, "05:39")
        assertNear(sun.sunset, "19:06")
        assertThat(sun.solarNoon).isGreaterThan(sun.sunrise)
        assertThat(sun.sunset).isGreaterThan(sun.solarNoon)
        assertThat(PrayerTimeCalculator.sunTimes(LocalDate.of(2024, 12, 21), 78.2232, 15.6267, ZoneId.of("Arctic/Longyearbyen"))).isNull()
    }

    @Test
    fun currentPrayer_isTheOngoingPeriod_withItsEnd() {
        val today = makkah()
        val tomorrow = PrayerTimeCalculator.calculate(LocalDate.of(2024, 6, 22), 21.4225, 39.8262, makkahZone, PrayerCalculationPreferences(method = CalculationMethod.UMM_AL_QURA), "Makkah")!!
        val midAfternoon = today.time(PrayerName.DHUHR).plusMinutes(30).toInstant()
        val c = PrayerTimeCalculator.currentPrayer(today, tomorrow, midAfternoon)!!
        assertThat(c.name).isEqualTo(PrayerName.DHUHR)
        assertThat(c.start).isEqualTo(today.time(PrayerName.DHUHR))
        assertThat(c.end).isEqualTo(today.time(PrayerName.ASR))
        assertThat(c.remaining(midAfternoon)).isEqualTo(Duration.between(midAfternoon, today.time(PrayerName.ASR).toInstant()))
        assertThat(c.progress(midAfternoon)).isIn(com.google.common.collect.Range.open(0f, 1f))

        val beforeFajr = today.time(PrayerName.FAJR).minusMinutes(20).toInstant()
        val night = PrayerTimeCalculator.currentPrayer(today, tomorrow, beforeFajr)!!
        assertThat(night.name).isEqualTo(PrayerName.ISHA)
        assertThat(night.end).isEqualTo(today.time(PrayerName.FAJR))

        val lateNight = today.time(PrayerName.ISHA).plusMinutes(5).toInstant()
        val isha = PrayerTimeCalculator.currentPrayer(today, tomorrow, lateNight)!!
        assertThat(isha.name).isEqualTo(PrayerName.ISHA)
        assertThat(isha.end).isEqualTo(tomorrow.time(PrayerName.FAJR))
        // Without tomorrow, Isha still ends at (approximately) the next Fajr.
        assertThat(PrayerTimeCalculator.currentPrayer(today, null, lateNight)!!.end.toLocalDate()).isEqualTo(LocalDate.of(2024, 6, 22))
    }

    @Test
    fun forenoon_showsIshraqAndChasht_neverSunrise() {
        val today = makkah()
        val tomorrow = PrayerTimeCalculator.calculate(LocalDate.of(2024, 6, 22), 21.4225, 39.8262, makkahZone, PrayerCalculationPreferences(method = CalculationMethod.UMM_AL_QURA), "Makkah")!!
        val f = PrayerTimeCalculator.forenoon(today)!!
        val sunrise = today.time(PrayerName.SUNRISE)
        val fajr = today.time(PrayerName.FAJR)
        val maghrib = today.time(PrayerName.MAGHRIB)
        assertThat(f.ishraq).isEqualTo(sunrise.plusMinutes(20))
        assertThat(f.chasht).isEqualTo(fajr.plus(Duration.between(fajr, maghrib).dividedBy(4)))
        assertThat(f.dahwaKubra).isEqualTo(fajr.plus(Duration.between(fajr, maghrib).dividedBy(2)))
        assertThat(f.dahwaKubra).isLessThan(today.time(PrayerName.DHUHR))

        fun at(t: java.time.ZonedDateTime) = PrayerTimeCalculator.currentPrayer(today, tomorrow, t.toInstant())!!
        at(sunrise.plusMinutes(5)).let {
            assertThat(it.forenoon).isEqualTo(app.noor.domain.model.Forenoon.BEFORE_ISHRAQ)
            assertThat(it.upcoming).isTrue()
            assertThat(it.end).isEqualTo(f.ishraq)
        }
        at(f.ishraq.plusMinutes(1)).let {
            assertThat(it.forenoon).isEqualTo(app.noor.domain.model.Forenoon.ISHRAQ)
            assertThat(it.start).isEqualTo(f.ishraq); assertThat(it.end).isEqualTo(f.chasht)
        }
        at(f.chasht.plusMinutes(1)).let {
            assertThat(it.forenoon).isEqualTo(app.noor.domain.model.Forenoon.CHASHT)
            assertThat(it.end).isEqualTo(f.dahwaKubra)
        }
        at(f.dahwaKubra.plusMinutes(1)).let {
            assertThat(it.forenoon).isEqualTo(app.noor.domain.model.Forenoon.ZAWAL)
            assertThat(it.upcoming).isTrue()
            assertThat(it.end).isEqualTo(today.time(PrayerName.DHUHR))
        }
        assertThat(at(today.time(PrayerName.DHUHR).plusMinutes(1)).forenoon).isNull()
    }
}
