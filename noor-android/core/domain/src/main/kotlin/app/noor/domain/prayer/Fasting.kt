package app.noor.domain.prayer

import app.noor.domain.model.PrayerDaySchedule
import app.noor.domain.model.PrayerName
import java.time.ZonedDateTime

/**
 * The two times a fast turns on: suhoor ends when Fajr begins, and the fast is opened (iftar) when
 * Maghrib begins.
 *
 * @param fasting true between the two, while the day's fast is under way.
 * @param next the one that comes next: iftar while fasting, otherwise the end of suhoor.
 */
data class FastTimes(val suhoorEnds: ZonedDateTime, val iftar: ZonedDateTime, val fasting: Boolean) {
    val next: ZonedDateTime get() = if (fasting) iftar else suhoorEnds
}

object Fasting {
    /**
     * The fast that [now] belongs to. Before Fajr and during the day it is today's. After Maghrib it
     * is tomorrow's: suhoor ends at tomorrow's Fajr (taken from [tomorrow], or a day after today's
     * when that is not known yet).
     */
    fun times(now: ZonedDateTime, today: PrayerDaySchedule, tomorrow: PrayerDaySchedule?): FastTimes? {
        fun PrayerDaySchedule.at(name: PrayerName) = times.firstOrNull { it.name == name }?.time
        val fajr = today.at(PrayerName.FAJR) ?: return null
        val maghrib = today.at(PrayerName.MAGHRIB) ?: return null
        return when {
            now.isBefore(fajr) -> FastTimes(fajr, maghrib, fasting = false)
            now.isBefore(maghrib) -> FastTimes(fajr, maghrib, fasting = true)
            else -> FastTimes(
                suhoorEnds = tomorrow?.at(PrayerName.FAJR) ?: fajr.plusDays(1),
                iftar = tomorrow?.at(PrayerName.MAGHRIB) ?: maghrib.plusDays(1),
                fasting = false,
            )
        }
    }
}
