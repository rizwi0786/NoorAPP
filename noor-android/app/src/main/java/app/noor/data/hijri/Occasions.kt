package app.noor.data.hijri

import app.noor.domain.hijri.HijriCalendar
import java.time.LocalDate

/** Days of the Hijri year that are agreed upon across the schools. */
enum class Occasion(val month: Int, val day: Int) {
    NEW_YEAR(1, 1), ASHURA(1, 10), RAMADAN(9, 1), EID_FITR(10, 1), ARAFAH(12, 9), EID_ADHA(12, 10)
}

data class UpcomingOccasion(val occasion: Occasion, val daysAway: Int)

object Occasions {
    /**
     * The next occasion on or after [today] in the chosen Hijri calendar. The real day depends on
     * the moon sighting, so the count is the calendar's estimate.
     */
    fun next(today: LocalDate, calendar: HijriCalendar, offsetDays: Int): UpcomingOccasion? {
        for (i in 0..SEARCH_DAYS) {
            val h = HijriDates.resolve(today.plusDays(i.toLong()), calendar, offsetDays)
            Occasion.entries.firstOrNull { it.month == h.month && it.day == h.day }?.let { return UpcomingOccasion(it, i) }
        }
        return null
    }

    private const val SEARCH_DAYS = 360
}
