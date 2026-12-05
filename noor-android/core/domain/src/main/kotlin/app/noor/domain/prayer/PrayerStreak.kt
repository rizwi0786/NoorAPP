package app.noor.domain.prayer

import app.noor.domain.model.PrayerDaySchedule
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import java.time.LocalDate
import java.time.ZonedDateTime

/** The day the tracker shows: its five prayer times, which are ticked, and the run of complete days. */
data class TrackerDay(val date: LocalDate, val times: List<PrayerTime>, val prayed: Set<PrayerName>, val streak: Int) {
    val done: Int get() = times.count { it.name in prayed }

    /** A prayer can be ticked once its time has begun. */
    fun started(p: PrayerTime, now: ZonedDateTime): Boolean = !p.time.isAfter(now)
}

/** The prayer tracker's rules: which day is shown, and how a run of complete days is counted. */
object PrayerStreak {
    val FIVE: Set<PrayerName> = PrayerName.entries.filter { it.isPrayer }.toSet()

    fun isComplete(day: Set<PrayerName>?): Boolean = day != null && day.containsAll(FIVE)

    /**
     * Days in a row with all five prayers ticked. A today that is not finished yet does not break
     * the run: it is counted from yesterday until today is complete.
     */
    fun days(log: Map<LocalDate, Set<PrayerName>>, today: LocalDate): Int {
        var d = if (isComplete(log[today])) today else today.minusDays(1)
        var n = 0
        while (isComplete(log[d])) { n++; d = d.minusDays(1) }
        return n
    }

    /**
     * The day the tracker shows. After midnight and before Fajr it is still the previous day, so
     * last night's Isha can be ticked.
     */
    fun trackerDate(now: ZonedDateTime, todayFajr: ZonedDateTime?): LocalDate =
        if (todayFajr != null && now.isBefore(todayFajr)) now.toLocalDate().minusDays(1) else now.toLocalDate()

    /** The tracker's day at [now], from [today]'s times (or [yesterday]'s before Fajr) and the [log]. */
    fun day(now: ZonedDateTime, today: PrayerDaySchedule, yesterday: PrayerDaySchedule?, log: Map<LocalDate, Set<PrayerName>>): TrackerDay {
        val date = trackerDate(now, today.times.firstOrNull { it.name == PrayerName.FAJR }?.time)
        val schedule = if (date == now.toLocalDate()) today else yesterday ?: today
        return TrackerDay(date, schedule.times.filter { it.name.isPrayer }, log[date].orEmpty().intersect(FIVE), days(log, date))
    }
}
