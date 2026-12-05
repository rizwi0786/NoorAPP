package app.noor.domain.prayer

import app.noor.domain.dhikr.Tasbih
import app.noor.domain.model.PrayerName
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class PrayerStreakTest {
    private val today = LocalDate.of(2026, 12, 6)
    private val all = PrayerStreak.FIVE
    private fun log(vararg days: Pair<Int, Set<PrayerName>>) = days.associate { today.minusDays(it.first.toLong()) to it.second }

    @Test fun nothingTicked_isZero() = assertEquals(0, PrayerStreak.days(emptyMap(), today))

    @Test fun anUnfinishedToday_keepsYesterdaysRun() =
        assertEquals(2, PrayerStreak.days(log(0 to setOf(PrayerName.FAJR), 1 to all, 2 to all), today))

    @Test fun aCompleteToday_counts() = assertEquals(3, PrayerStreak.days(log(0 to all, 1 to all, 2 to all), today))

    @Test fun aMissedDay_endsTheRun() =
        assertEquals(1, PrayerStreak.days(log(1 to all, 2 to (all - PrayerName.ASR), 3 to all), today))

    @Test fun sunrise_isNotNeeded() = assertEquals(1, PrayerStreak.days(log(0 to all), today))

    @Test fun beforeFajr_theTrackerStillShowsYesterday() {
        val zone = ZoneId.of("Asia/Kolkata")
        val fajr = ZonedDateTime.of(2026, 12, 6, 5, 30, 0, 0, zone)
        assertEquals(today.minusDays(1), PrayerStreak.trackerDate(fajr.minusHours(4), fajr))
        assertEquals(today, PrayerStreak.trackerDate(fajr.plusMinutes(1), fajr))
        assertEquals(today, PrayerStreak.trackerDate(fajr.minusHours(4), null))
    }

    private fun schedule(date: LocalDate, zone: ZoneId) = app.noor.domain.model.PrayerDaySchedule(
        date = date, zone = zone,
        times = listOf(PrayerName.FAJR to 5, PrayerName.SUNRISE to 7, PrayerName.DHUHR to 12, PrayerName.ASR to 15, PrayerName.MAGHRIB to 17, PrayerName.ISHA to 19)
            .map { (name, hour) -> app.noor.domain.model.PrayerTime(name, date.atTime(hour, 30).atZone(zone)) },
        provider = "test", method = app.noor.domain.model.CalculationMethod.KARACHI, asrSchool = app.noor.domain.model.AsrSchool.HANAFI,
        locationLabel = "Test", computedAt = 0L, hasManualAdjustments = false,
    )

    @Test fun theTrackersDay_afterMidnight_isLastNightsListAndOnlyStartedPrayersCanBeTicked() {
        val zone = ZoneId.of("Asia/Kolkata")
        val yesterday = today.minusDays(1)
        val ticked = mapOf(yesterday to setOf(PrayerName.FAJR, PrayerName.SUNRISE), today.minusDays(2) to all)

        // 2 a.m.: still yesterday's five, all of them started; the streak runs up to the day before.
        val night = PrayerStreak.day(today.atTime(2, 0).atZone(zone), schedule(today, zone), schedule(yesterday, zone), ticked)
        assertEquals(yesterday, night.date)
        assertEquals(5, night.times.size)
        assertEquals(setOf(PrayerName.FAJR), night.prayed)
        assertEquals(1, night.done)
        assertEquals(1, night.streak)
        assertEquals(true, night.times.all { night.started(it, today.atTime(2, 0).atZone(zone)) })

        // 1 p.m.: today's list; Fajr and Dhuhr have started, Asr has not.
        val noon = today.atTime(13, 0).atZone(zone)
        val day = PrayerStreak.day(noon, schedule(today, zone), schedule(yesterday, zone), ticked)
        assertEquals(today, day.date)
        assertEquals(listOf(true, true, false, false, false), day.times.map { day.started(it, noon) })
        assertEquals(0, day.streak)
    }

    @Test fun tasbih_movesToTheNextPhraseAtItsTarget() {
        assertEquals(0 to 1, Tasbih.next(0, 0))
        assertEquals(1 to 0, Tasbih.next(0, 32))
        assertEquals(2 to 33, Tasbih.next(2, 32))
        assertEquals(0 to 0, Tasbih.next(2, 33))
    }
}
