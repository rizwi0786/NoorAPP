package app.noor.domain.hijri

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** Which Hijri calendar the user follows. There is no single universal one (see Clock Studio note). */
enum class HijriCalendar(val apiId: String?) {
    /** Saudi official civil calendar (built into the JDK). Offline. Default. */
    UMM_AL_QURA(null),
    /** Saudi High Judicial Council announced dates (includes sighting corrections). Online sync. */
    SAUDI_ANNOUNCED("HJCoSA"),
    /** Unified Hijri Calendar (Diyanet, Türkiye): one date worldwide. Online sync. */
    UNIFIED("DIYANET"),
    /** Tabular / arithmetical calendar, no sighting. Offline. */
    MATHEMATICAL(null);

    val needsSync: Boolean get() = apiId != null
}

data class HijriDay(val day: Int, val month: Int, val year: Int)

object HijriCalc {

    /** JDK Umm al-Qura (valid ~1882–2174 CE); null outside its range. */
    fun ummAlQura(date: LocalDate): HijriDay? = runCatching {
        val h = HijrahDate.from(date)
        HijriDay(h.get(ChronoField.DAY_OF_MONTH), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.YEAR))
    }.getOrNull()

    private val LEAP_YEARS = setOf(2, 5, 7, 10, 13, 16, 18, 21, 24, 26, 29)
    private const val CIVIL_EPOCH_JDN = 1948440L // 16 July 622 CE (Julian), civil epoch

    /** Tabular Islamic calendar (30-year cycle, leap years 2,5,7,10,13,16,18,21,24,26,29). */
    fun tabular(date: LocalDate): HijriDay {
        var days = julianDayNumber(date) - CIVIL_EPOCH_JDN
        val cycles = Math.floorDiv(days, 10631L)
        days -= cycles * 10631L
        var yearInCycle = 0
        while (true) {
            val len = if ((yearInCycle + 1) in LEAP_YEARS) 355 else 354
            if (days < len) break
            days -= len; yearInCycle++
        }
        val leap = (yearInCycle + 1) in LEAP_YEARS
        var month = 0
        while (true) {
            val len = if (month == 11 && leap) 30 else if (month % 2 == 0) 30 else 29
            if (days < len) break
            days -= len; month++
        }
        return HijriDay(days.toInt() + 1, month + 1, (cycles * 30 + yearInCycle + 1).toInt())
    }

    private fun julianDayNumber(d: LocalDate): Long {
        val a = (14 - d.monthValue) / 12
        val y = d.year + 4800 - a
        val m = d.monthValue + 12 * a - 3
        return d.dayOfMonth + (153 * m + 2) / 5 + 365L * y + y / 4 - y / 100 + y / 400 - 32045
    }
}
