package app.noor.widget

import app.noor.R
import app.noor.data.hijri.Occasion
import app.noor.domain.dhikr.Tasbih
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentType
import app.noor.domain.model.PrayerName
import app.noor.platform.wallpaper.SkyIcon
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.contentCategoryLabel
import app.noor.ui.util.iconName
import app.noor.ui.util.label
import app.noor.ui.util.stateRes
import app.noor.ui.util.titleRes
import java.time.Duration

/** The nine widgets. */
internal enum class WidgetKind { REMINDER, REMINDER_PLAIN, PRAYER, TRACKER, HIJRI, OVERVIEW, NAME, TASBIH, QIBLA }

// ---- From the loaded data to what each picture shows ------------------------------------------------

/** An Arabic or Urdu widget is laid out right-to-left, whatever the phone's own language is. */
internal val WidgetData.style: WidgetStyle get() = WidgetStyle(rtlText = rtl, mirror = rtl, radius = radius)

internal fun WidgetData.reminderModel(): ReminderModel {
    val tap = ctx.getString(R.string.widget_tap_to_read)
    val c = content
        ?: return ReminderModel(null, null, fonts.quran, null, fonts.english, false, "", false, tap, empty = ctx.getString(R.string.home_reminder_empty))
    val tr = translationText
    val urdu = translation == ContentLanguage.URDU
    return ReminderModel(
        topic = contentCategoryLabel(c.categoryId)?.let { ctx.getString(it) },
        arabic = c.arabicForDisplay.takeIf { showArabic || tr == null },
        arabicFont = if (c.type == ContentType.QURAN) fonts.quran else fonts.hadith,
        translation = tr,
        translationFont = if (urdu) fonts.urdu else fonts.english,
        translationRtl = urdu,
        reference = reference.orEmpty(),
        favourite = favourite,
        tapToRead = tap,
    )
}

private fun skyIcon(p: PrayerName): SkyIcon = when (p) {
    PrayerName.FAJR -> SkyIcon.DAWN
    PrayerName.SUNRISE -> SkyIcon.SUNRISE
    PrayerName.DHUHR -> SkyIcon.SUN
    PrayerName.ASR -> SkyIcon.AFTERNOON
    PrayerName.MAGHRIB -> SkyIcon.SUNSET
    PrayerName.ISHA -> SkyIcon.MOON
}

/** [still] draws the countdown into the picture (previews); otherwise a live one is laid over it. */
internal fun WidgetData.prayerModel(still: Boolean = false): PrayerModel {
    val cur = current
        ?: return PrayerModel("", "", SkyIcon.SUN, "", 0f, null, setup = ctx.getString(R.string.home_prayer_setup))
    val label = ctx.getString(cur.stateRes())
    return PrayerModel(
        label = if (rtl) label else label.uppercase(),
        name = ctx.getString(cur.titleRes()),
        icon = skyIcon(cur.iconName),
        // Right-to-left, the range starts on the right whichever letters its times use (a leading right-to-left mark).
        range = if (cur.upcoming) ctx.getString(R.string.prayer_starts, time(cur.end)) else (if (rtl) "\u200F" else "") + time(cur.start) + " – " + time(cur.end),
        progress = cur.progress(now.toInstant()),
        then = after?.let { ctx.getString(R.string.widget_then, ctx.getString(it.name.label()), time(it.time)) },
        // In Ramadan mode the line under the countdown is the fast's: iftar, or the end of suhoor.
        until = fastLine?.invoke(this) ?: until(),
        countdown = if (still) {
            ctx.getString(if (cur.upcoming) R.string.prayer_in else R.string.lock_left, digits(TimeFmt.countdown(Duration.between(now, cur.end), "en")))
        } else null,
    )
}

/** "Until 5:21 PM": when the ongoing prayer's time ends ("Starts 12:05 PM" while waiting for the next one). */
internal fun WidgetData.until(): String? = current?.let { ctx.getString(if (it.upcoming) R.string.prayer_starts else R.string.widget_until, time(it.end)) }

internal fun WidgetData.cells(): List<PrayerCell> {
    val t = tracker ?: return emptyList()
    return t.times.map { p ->
        val state = when {
            p.name in t.prayed -> CellState.PRAYED
            t.started(p, now) -> CellState.OPEN
            else -> CellState.LATER
        }
        PrayerCell(ctx.getString(p.name.label()), clock(p.time), state, isCurrent(p))
    }
}

internal fun WidgetData.trackerModel(): TrackerModel {
    val t = tracker ?: return TrackerModel("", "", false, emptyList(), setup = ctx.getString(R.string.home_prayer_setup))
    return TrackerModel(
        title = if (t.done >= t.times.size) ctx.getString(R.string.widget_tracker_done) else digits(ctx.getString(R.string.widget_tracker_title, t.done)),
        streak = if (t.streak > 0) digits(ctx.getString(R.string.widget_streak, t.streak)) else ctx.getString(R.string.widget_streak_start),
        streakActive = t.streak > 0,
        cells = cells(),
        now = current?.let { ctx.getString(it.titleRes()) },
        until = until(),
    )
}

internal fun Occasion.label(): Int = when (this) {
    Occasion.NEW_YEAR -> R.string.occasion_new_year
    Occasion.ASHURA -> R.string.occasion_ashura
    Occasion.RAMADAN -> R.string.occasion_ramadan
    Occasion.EID_FITR -> R.string.occasion_eid_fitr
    Occasion.ARAFAH -> R.string.occasion_arafah
    Occasion.EID_ADHA -> R.string.occasion_eid_adha
}

/** "Ramadan in 74 days". Arabic changes the noun with the number, so each form has its own string. */
internal fun WidgetData.occasionText(): String? {
    val o = occasion ?: return null
    val name = ctx.getString(o.occasion.label())
    val n = o.daysAway
    return when {
        n == 0 -> ctx.getString(R.string.occasion_today, name)
        n == 1 -> ctx.getString(R.string.occasion_tomorrow, name)
        n == 2 -> digits(ctx.getString(R.string.occasion_in_two, name))
        n % 100 in 3..10 -> digits(ctx.getString(R.string.occasion_in_few, name, n))
        n % 100 in 11..99 -> digits(ctx.getString(R.string.occasion_in_many, name, n))
        else -> digits(ctx.getString(R.string.occasion_in_hundred, name, n))
    }
}

internal fun WidgetData.hijriModel() = HijriModel(gregorianShort, hijriDay, hijriMonth, hijriYear, moonDay, occasionText())

internal fun WidgetData.nameModel() = NameModel(name.arabic, name.meaning(uiLang), digits("${name.number} / 99"))

private val directions = intArrayOf(
    R.string.qibla_dir_n, R.string.qibla_dir_ne, R.string.qibla_dir_e, R.string.qibla_dir_se,
    R.string.qibla_dir_s, R.string.qibla_dir_sw, R.string.qibla_dir_w, R.string.qibla_dir_nw,
)

/** The Qibla from the saved place: its angle from north, the nearest of eight directions, and the distance. */
internal fun WidgetData.qiblaModel(): QiblaModel {
    val title = ctx.getString(R.string.qibla_title).let { if (rtl) it else it.uppercase() }
    val q = qibla ?: return QiblaModel(0f, title, "", "", "", null, "", setup = ctx.getString(R.string.widget_qibla_setup))
    return QiblaModel(
        bearing = q.bearing.toFloat(),
        title = title,
        angle = digits("${Math.round(q.bearing) % 360}°"),
        direction = ctx.getString(directions[((q.bearing + 22.5) / 45.0).toInt() % 8]),
        distance = ctx.getString(R.string.qibla_km, digits(String.format(java.util.Locale.US, "%,d", q.distanceKm))),
        place = q.place.takeIf { it.isNotBlank() },
        north = ctx.getString(R.string.qibla_n),
    )
}

internal fun WidgetData.tasbihModel(s: TasbihState): TasbihModel {
    val dhikr = Tasbih.cycle[s.phrase.coerceIn(0, Tasbih.cycle.lastIndex)]
    return TasbihModel(
        arabic = dhikr.arabic,
        transliteration = dhikr.transliteration,
        count = s.count,
        target = dhikr.target,
        today = digits(ctx.getString(R.string.widget_tasbih_today, s.today)),
        countText = digits(s.count.toString()),
        targetText = digits(dhikr.target.toString()),
    )
}

internal fun WidgetData.overviewModel(still: Boolean = false): OverviewModel {
    val c = content
    val tr = translationText
    val urdu = translation == ContentLanguage.URDU
    return OverviewModel(
        prayer = prayerModel(still),
        text = tr ?: c?.arabicForDisplay,
        textFont = when {
            tr == null -> if (c?.type == ContentType.QURAN) fonts.quran else fonts.hadith
            urdu -> fonts.urdu
            else -> fonts.english
        },
        textRtl = tr == null || urdu,
        reference = reference,
        tapToRead = ctx.getString(if (c == null) R.string.home_reminder_empty else R.string.widget_tap_to_read),
        cells = cells(),
        tally = tracker?.let { digits("${it.done}/${it.times.size}") }.orEmpty(),
        hijri = hijri,
        streak = tracker?.streak?.takeIf { it > 0 }?.let { digits(it.toString()) },
    )
}

/** Draws [kind] at [w] × [h] dp. */
internal fun WidgetData.draw(
    kind: WidgetKind,
    w: Float,
    h: Float,
    scale: Float,
    fonts: WidgetArt.Fonts,
    tasbih: TasbihState,
    still: Boolean = false,
): WidgetArt.Result = when (kind) {
    WidgetKind.REMINDER -> WidgetArt.reminder(reminderModel(), w, h, scale, fonts, style, transparent = false)
    WidgetKind.REMINDER_PLAIN -> WidgetArt.reminder(reminderModel(), w, h, scale, fonts, style, transparent = true)
    WidgetKind.PRAYER -> WidgetArt.prayer(prayerModel(still), w, h, scale, fonts, style)
    WidgetKind.TRACKER -> WidgetArt.tracker(trackerModel(), w, h, scale, fonts, style)
    WidgetKind.HIJRI -> WidgetArt.hijri(hijriModel(), w, h, scale, fonts, style)
    WidgetKind.OVERVIEW -> WidgetArt.overview(overviewModel(still), w, h, scale, fonts, style)
    WidgetKind.NAME -> WidgetArt.name(nameModel(), w, h, scale, fonts, style)
    WidgetKind.TASBIH -> WidgetArt.tasbih(tasbihModel(tasbih), w, h, scale, fonts, style)
    WidgetKind.QIBLA -> WidgetArt.qibla(qiblaModel(), w, h, scale, fonts, style)
}

/** What a screen reader says for the whole widget. */
internal fun WidgetData.describe(kind: WidgetKind, tasbih: TasbihState): String = when (kind) {
    WidgetKind.REMINDER, WidgetKind.REMINDER_PLAIN ->
        content?.let { listOfNotNull(translationText ?: it.arabicForDisplay, reference).joinToString(". ") } ?: ctx.getString(R.string.home_reminder_empty)
    WidgetKind.PRAYER -> prayerModel().let { it.setup ?: listOfNotNull(it.label, it.name, it.until ?: it.range, it.then).joinToString(", ") }
    WidgetKind.TRACKER -> trackerModel().let { it.setup ?: listOfNotNull(it.streak, it.title, listOfNotNull(it.now, it.until).joinToString(" ").ifEmpty { null }).joinToString(". ") }
    WidgetKind.HIJRI -> listOfNotNull(hijri, gregorianShort, occasionText()).joinToString(", ")
    WidgetKind.OVERVIEW -> listOfNotNull(prayerModel().let { it.setup ?: "${it.label} ${it.name}" }, reference, hijri).joinToString(", ")
    WidgetKind.NAME -> listOfNotNull(name.arabic, name.meaning(uiLang)).joinToString(", ")
    WidgetKind.QIBLA -> qiblaModel().let { it.setup ?: listOfNotNull(ctx.getString(R.string.qibla_title), it.angle, it.direction, it.distance).joinToString(", ") }
    WidgetKind.TASBIH -> tasbihModel(tasbih).let { "${it.transliteration}, ${it.countText} / ${it.targetText}. ${it.today}" }
}
