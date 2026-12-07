package app.noor.data.hijri

import android.content.Context
import app.noor.domain.hijri.HijriCalc
import app.noor.domain.hijri.HijriCalendar
import app.noor.domain.hijri.HijriDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves the Hijri date for the user's chosen calendar.
 *
 *  - Umm al-Qura and Mathematical are computed on device.
 *  - Saudi-announced and Unified (Diyanet) are synced month-by-month from the AlAdhan calendar API
 *    and cached on disk, so they keep working offline. Only the month/year is sent — never location.
 *    Until a month has been synced, Umm al-Qura is shown (the UI says so).
 *  - The user's ±2-day moon-sighting adjustment is applied on top of every calendar.
 */
object HijriDates {
    private val cache = ConcurrentHashMap<HijriCalendar, MutableMap<String, HijriDay>>()
    private val _lastSync = MutableStateFlow<Map<HijriCalendar, Long>>(emptyMap())
    val lastSync: StateFlow<Map<HijriCalendar, Long>> = _lastSync.asStateFlow()
    @Volatile private var dir: File? = null
    private val json = Json { ignoreUnknownKeys = true }

    /** Loads cached tables (small files). Call once from Application.onCreate. */
    fun init(context: Context) {
        val d = File(context.filesDir, "hijri").apply { mkdirs() }
        dir = d
        HijriCalendar.entries.filter { it.needsSync }.forEach { cal ->
            val f = File(d, "${cal.name}.tsv")
            if (!f.exists()) return@forEach
            val map = ConcurrentHashMap<String, HijriDay>()
            f.readLines().forEach { line ->
                val p = line.split('\t')
                if (p.size == 4) runCatching { map[p[0]] = HijriDay(p[1].toInt(), p[2].toInt(), p[3].toInt()) }
            }
            cache[cal] = map
            _lastSync.value = _lastSync.value + (cal to f.lastModified())
        }
    }

    /** True when the online calendar has data for [date] (otherwise Umm al-Qura is used as fallback). */
    fun isAvailable(calendar: HijriCalendar, date: LocalDate): Boolean =
        !calendar.needsSync || cache[calendar]?.containsKey(date.toString()) == true

    fun resolve(date: LocalDate, calendar: HijriCalendar, offsetDays: Int): HijriDay {
        val d = date.plusDays(offsetDays.toLong())
        return when (calendar) {
            HijriCalendar.MATHEMATICAL -> HijriCalc.tabular(d)
            HijriCalendar.UMM_AL_QURA -> HijriCalc.ummAlQura(d) ?: HijriCalc.tabular(d)
            else -> cache[calendar]?.get(d.toString()) ?: HijriCalc.ummAlQura(d) ?: HijriCalc.tabular(d)
        }
    }

    /** Every day of the Hijri month that [date] is in, first to last (29 or 30 of them), by the same calendar and shift. */
    fun monthDays(date: LocalDate, calendar: HijriCalendar, offsetDays: Int): List<LocalDate> {
        val h = resolve(date, calendar, offsetDays)
        val first = date.minusDays((h.day - 1).toLong())
        return (0L until 30L).map { first.plusDays(it) }.filter { resolve(it, calendar, offsetDays).month == h.month }
    }

    /** Downloads the current and next month for [calendar]. Returns true on success. */
    suspend fun sync(calendar: HijriCalendar, today: LocalDate = LocalDate.now()): Boolean = withContext(Dispatchers.IO) {
        val method = calendar.apiId ?: return@withContext true
        val d = dir ?: return@withContext false
        val map = cache.getOrPut(calendar) { ConcurrentHashMap() }
        var ok = false
        for (m in listOf(today.minusMonths(1), today, today.plusMonths(1))) {
            val body = fetch("https://api.aladhan.com/v1/gToHCalendar/${m.monthValue}/${m.year}?calendarMethod=$method") ?: continue
            runCatching {
                val days = json.parseToJsonElement(body).jsonObject["data"]!!.jsonArray
                val fmt = DateTimeFormatter.ofPattern("dd-MM-yyyy")
                days.forEach { el ->
                    val o = el.jsonObject
                    val g = LocalDate.parse((o["gregorian"] as JsonObject)["date"]!!.jsonPrimitive.content, fmt)
                    val h = o["hijri"] as JsonObject
                    map[g.toString()] = HijriDay(
                        h["day"]!!.jsonPrimitive.content.toInt(),
                        (h["month"] as JsonObject)["number"]!!.jsonPrimitive.int,
                        h["year"]!!.jsonPrimitive.content.toInt(),
                    )
                }
                ok = true
            }
        }
        if (ok) {
            // Keep roughly a year of history; write atomically.
            val cutoff = today.minusDays(400).toString()
            map.keys.filter { it < cutoff }.forEach { map.remove(it) }
            val tmp = File(d, "${calendar.name}.tsv.tmp")
            tmp.writeText(map.entries.sortedBy { it.key }.joinToString("\n") { (k, v) -> "$k\t${v.day}\t${v.month}\t${v.year}" })
            tmp.renameTo(File(d, "${calendar.name}.tsv"))
            _lastSync.value = _lastSync.value + (calendar to System.currentTimeMillis())
        }
        ok
    }

    private fun fetch(url: String): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }.getOrNull()

    // ---- formatting -------------------------------------------------------------------------

    private val monthsEn = listOf("Muharram", "Safar", "Rabi‘ al-Awwal", "Rabi‘ al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Sha‘ban", "Ramadan", "Shawwal", "Dhu al-Qa‘dah", "Dhu al-Hijjah")
    private val monthsAr = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
    private val monthsUr = listOf("محرم", "صفر", "ربیع الاول", "ربیع الثانی", "جمادی الاولیٰ", "جمادی الثانی",
        "رجب", "شعبان", "رمضان", "شوال", "ذوالقعدہ", "ذوالحجہ")

    fun monthName(month: Int, lang: String): String {
        val list = when (lang) { "ar" -> monthsAr; "ur" -> monthsUr; else -> monthsEn }
        return list[(month - 1).coerceIn(0, 11)]
    }

    fun yearSuffix(lang: String): String = if (lang == "en") " AH" else " هـ"
}
