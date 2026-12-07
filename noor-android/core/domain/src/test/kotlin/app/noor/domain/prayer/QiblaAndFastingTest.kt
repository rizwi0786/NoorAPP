package app.noor.domain.prayer

import app.noor.domain.model.AsrSchool
import app.noor.domain.model.CalculationMethod
import app.noor.domain.model.PrayerDaySchedule
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class QiblaAndFastingTest {
    /** Bearings as published for these cities (degrees from true north). */
    @Test fun `distance to the Kaaba`() {
        assertEquals(0.0, Qibla.distanceKm(Qibla.KAABA_LAT, Qibla.KAABA_LNG), 1e-6)
        // One degree of latitude is about 111.2 km anywhere.
        assertEquals(111.2, Qibla.distanceKm(Qibla.KAABA_LAT + 1.0, Qibla.KAABA_LNG), 0.1)
        // Half the way round the globe is the farthest any place can be.
        assertEquals(20015.1, Qibla.distanceKm(-Qibla.KAABA_LAT, Qibla.KAABA_LNG - 180.0), 0.5)
    }

    @Test fun qibla_fromKnownCities() {
        val cities = mapOf(
            "Delhi" to Triple(28.61, 77.21, 266.6), "London" to Triple(51.5074, -0.1278, 119.0), "New York" to Triple(40.7128, -74.006, 58.5),
            "Jakarta" to Triple(-6.2088, 106.8456, 295.2), "Karachi" to Triple(24.86, 67.0, 267.7), "Cairo" to Triple(30.0444, 31.2357, 136.1),
        )
        for ((name, c) in cities) assertEquals(name, c.third, Qibla.bearing(c.first, c.second), 0.15)
    }

    @Test fun turn_isTheShortWayRound() {
        assertEquals(10.0, Qibla.turn(350.0, 0.0), 1e-9)
        assertEquals(-20.0, Qibla.turn(10.0, 350.0), 1e-9)
        assertEquals(0.0, Qibla.turn(266.6, 266.6), 1e-9)
        assertEquals(-180.0, Qibla.turn(90.0, 270.0), 1e-9)
    }

    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2027, 2, 20)
    private fun schedule(date: LocalDate, shift: Long = 0) = PrayerDaySchedule(
        date = date, zone = zone,
        times = listOf(PrayerName.FAJR to 5, PrayerName.SUNRISE to 7, PrayerName.DHUHR to 12, PrayerName.ASR to 16, PrayerName.MAGHRIB to 18, PrayerName.ISHA to 19)
            .map { (name, hour) -> PrayerTime(name, date.atTime(hour, 30).atZone(zone).plusMinutes(shift)) },
        provider = "test", method = CalculationMethod.KARACHI, asrSchool = AsrSchool.HANAFI,
        locationLabel = "Test", computedAt = 0L, hasManualAdjustments = false,
    )

    @Test fun fast_beforeFajr_waitsForSuhoorToEnd() {
        val t = Fasting.times(day.atTime(4, 0).atZone(zone), schedule(day), schedule(day.plusDays(1)))!!
        assertEquals(false, t.fasting)
        assertEquals(day.atTime(5, 30).atZone(zone), t.next)
        assertEquals(day.atTime(18, 30).atZone(zone), t.iftar)
    }

    @Test fun fast_duringTheDay_countsToIftar() {
        val t = Fasting.times(day.atTime(13, 0).atZone(zone), schedule(day), schedule(day.plusDays(1)))!!
        assertEquals(true, t.fasting)
        assertEquals(day.atTime(18, 30).atZone(zone), t.next)
        // Fajr itself already belongs to the fast.
        assertEquals(true, Fasting.times(day.atTime(5, 30).atZone(zone), schedule(day), null)!!.fasting)
    }

    @Test fun fast_afterMaghrib_isTomorrows() {
        val next = day.plusDays(1)
        val t = Fasting.times(day.atTime(18, 30).atZone(zone), schedule(day), schedule(next, shift = -1))!!
        assertEquals(false, t.fasting)
        assertEquals(next.atTime(5, 29).atZone(zone), t.suhoorEnds)
        assertEquals(next.atTime(18, 29).atZone(zone), t.iftar)
        // Without tomorrow's times, a day after today's stands in.
        assertEquals(next.atTime(5, 30).atZone(zone), Fasting.times(day.atTime(22, 0).atZone(zone), schedule(day), null)!!.suhoorEnds)
    }
}
