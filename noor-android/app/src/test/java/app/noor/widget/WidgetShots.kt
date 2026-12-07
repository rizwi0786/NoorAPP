package app.noor.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import app.noor.domain.dhikr.Tasbih
import app.noor.domain.names.AsmaUlHusna
import app.noor.platform.wallpaper.SkyIcon
import app.noor.ui.theme.QuoteFont
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders every home-screen widget off-device to app/build/nightclock-shots, for design review, and
 * the pictures the phone's widget list shows (app/build/widget-previews). Reminder text comes from
 * the content asset, never made up. Skipped unless run with -Pnoor.shots=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class WidgetShots {
    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private val fonts by lazy { WidgetArt.Fonts(ApplicationProvider.getApplicationContext()) }
    private val en = WidgetStyle()
    private val ur = WidgetStyle(rtlText = true, mirror = true)
    private val scale = 3f

    private fun item(id: String): JSONObject {
        val a = JSONObject(File("src/main/assets/content/noor_content.json").readText()).getJSONArray("items")
        return (0 until a.length()).map { a.getJSONObject(it) }.first { it.getString("id") == id }
    }

    private fun reminder(id: String, urdu: Boolean = false, favourite: Boolean = false): ReminderModel {
        val o = item(id)
        val quran = o.getString("type") == "QURAN"
        return ReminderModel(
            topic = if (urdu) "اللہ پر بھروسہ" else "Trust in Allah",
            arabic = o.getString("ar"), arabicFont = if (quran) QuoteFont.AMIRI_QURAN else QuoteFont.AMIRI,
            translation = o.getString(if (urdu) "ur" else "en"), translationFont = if (urdu) QuoteFont.NASTALIQ else QuoteFont.MANROPE, translationRtl = urdu,
            reference = if (quran) "Qur'an · ${o.getString("surahEn")} ${o.getString("ref")}" else o.getString("attributionEn") + " · HadeethEnc.com",
            favourite = favourite, tapToRead = "Tap to read today’s reminder",
        )
    }

    // The countdown is drawn in, as in the gallery; on the home screen a live Chronometer sits there.
    private val prayer = PrayerModel("NOW", "Isha", SkyIcon.MOON, "6:58 PM – 5:21 AM", 0.62f, "Then Fajr · 5:21 AM", countdown = "1:12:30 left", until = "Until 5:21 AM")
    private val prayerUr = PrayerModel("ابھی جاری", "عشاء", SkyIcon.MOON, "6:58 – 5:21", 0.62f, "پھر فجر · 5:21", countdown = "1:12:30 باقی", until = "5:21 تک")
    private fun cells(names: List<String> = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")) = listOf(
        PrayerCell(names[0], "5:21", CellState.PRAYED, false),
        PrayerCell(names[1], "12:05", CellState.PRAYED, false),
        PrayerCell(names[2], "3:12", CellState.OPEN, false),
        PrayerCell(names[3], "5:26", CellState.OPEN, true),
        PrayerCell(names[4], "6:58", CellState.LATER, false),
    )
    private val tracker = TrackerModel("2 of 5 prayed", "12-day streak", true, cells(), now = "Maghrib", until = "Until 6:58 PM")
    private val trackerUr = TrackerModel("5 میں سے 2 ادا", "12 دن کا تسلسل", true, cells(listOf("فجر", "ظہر", "عصر", "مغرب", "عشاء")), now = "مغرب", until = "6:58 تک")
    private val hijri = HijriModel("Sat, 5 Dec", "25", "Jumada al-Akhirah", "1448 AH", 25, "Ramadan in 74 days")
    private val name = AsmaUlHusna.all[46].let { NameModel(it.arabic, it.english, "47 / 99") }
    private val tasbih = Tasbih.cycle[0].let { TasbihModel(it.arabic, it.transliteration, 21, it.target, "Today 153") }
    private val qibla = QiblaModel(266.6f, "QIBLA", "267°", "West", "3,812 km", "New Delhi", "N")
    private val qiblaUr = QiblaModel(266.6f, "قبلہ", "267°", "مغرب", "3,812 کلومیٹر", "نئی دہلی", "شمال")

    /** The Qibla widget at its sizes, from places where the Kaaba lies west, north-east and south-east, and before a place is set. */
    @Test fun qibla() = sheet(
        "widgets_qibla", 2 * 352 + 12, 2 * 172 + 98 + 12, 0xFF3A4A5A.toInt(),
        listOf(
            Triple(12, 12, WidgetArt.qibla(qibla, 160f, 160f, scale, fonts, en)),
            Triple(184, 12, WidgetArt.qibla(qiblaUr, 160f, 160f, scale, fonts, ur)),
            Triple(364, 12, WidgetArt.qibla(qibla, 340f, 160f, scale, fonts, en)),
            Triple(12, 184, WidgetArt.qibla(qibla.copy(bearing = 58.5f, angle = "59°", direction = "North-east", distance = "10,306 km", place = "New York"), 160f, 160f, scale, fonts, en)),
            Triple(184, 184, WidgetArt.qibla(qibla.copy(bearing = 118.9f, angle = "119°", direction = "South-east", distance = "4,793 km", place = "London"), 110f, 110f, scale, fonts, en)),
            Triple(364, 184, WidgetArt.qibla(qiblaUr, 340f, 160f, scale, fonts, ur)),
            Triple(12, 356, WidgetArt.qibla(qibla, 340f, 74f, scale, fonts, en)),
            Triple(364, 356, WidgetArt.qibla(qibla.copy(setup = "Set your location to see the Qibla"), 160f, 74f, scale, fonts, en)),
            Triple(536, 356, WidgetArt.qibla(qibla.copy(bearing = 2f, angle = "2°", direction = "North"), 160f, 74f, scale, fonts, en)),
        ),
    )

    private fun overview(id: String) = item(id).let {
        OverviewModel(prayer, it.getString("en"), QuoteFont.MANROPE, false, "Qur'an · ${it.getString("surahEn")} ${it.getString("ref")}", "Tap to read today’s reminder", cells(), "2/5", "25 Jumada al-Akhirah 1448 AH", streak = "12")
    }

    /** Widgets laid out on a sheet over a wallpaper-like ground; each entry is (x, y) in dp and the picture. */
    private fun sheet(name: String, wDp: Int, hDp: Int, ground: Int, items: List<Triple<Int, Int, WidgetArt.Result>>) {
        val out = Bitmap.createBitmap((wDp * scale).toInt(), (hDp * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(ground)
        items.forEach { (x, y, r) -> c.drawBitmap(r.bitmap, x * scale, y * scale, Paint(Paint.FILTER_BITMAP_FLAG)) }
        File("build/nightclock-shots").mkdirs()
        File("build/nightclock-shots/$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun small() = sheet(
        "widgets_small", 4 * 172 + 12, 2 * 172 + 12, 0xFF3A4A5A.toInt(),
        listOf(
            Triple(12, 12, WidgetArt.prayer(prayer, 160f, 160f, scale, fonts, en)),
            Triple(184, 12, WidgetArt.hijri(hijri, 160f, 160f, scale, fonts, en)),
            Triple(356, 12, WidgetArt.name(name, 160f, 160f, scale, fonts, en)),
            Triple(528, 12, WidgetArt.tasbih(tasbih, 160f, 160f, scale, fonts, en)),
            Triple(12, 184, WidgetArt.tracker(tracker, 160f, 160f, scale, fonts, en)),
            Triple(184, 184, WidgetArt.prayer(prayerUr, 160f, 160f, scale, fonts, ur)),
            Triple(356, 184, WidgetArt.name(AsmaUlHusna.all[5].let { NameModel(it.arabic, it.urdu, "6 / 99") }, 160f, 160f, scale, fonts, ur)),
            Triple(528, 184, WidgetArt.tasbih(Tasbih.cycle[2].let { TasbihModel(it.arabic, it.transliteration, 34, it.target, "آج 264") }, 160f, 160f, scale, fonts, ur)),
        ),
    )

    @Test fun wide() = sheet(
        "widgets_wide", 2 * 352 + 12, 3 * 172 + 12, 0xFF3A4A5A.toInt(),
        listOf(
            Triple(12, 12, WidgetArt.tracker(tracker, 340f, 160f, scale, fonts, en)),
            Triple(364, 12, WidgetArt.reminder(reminder("QUR-002-186"), 340f, 160f, scale, fonts, en, transparent = false)),
            Triple(12, 184, WidgetArt.overview(overview("QUR-002-186"), 340f, 160f, scale, fonts, en)),
            Triple(364, 184, WidgetArt.reminder(reminder("HAD-0045", favourite = true), 340f, 160f, scale, fonts, en, transparent = false)),
            Triple(12, 356, WidgetArt.tracker(trackerUr, 340f, 160f, scale, fonts, ur)),
            Triple(364, 356, WidgetArt.reminder(reminder("QUR-002-186"), 340f, 160f, scale, fonts, en, transparent = true)),
        ),
    )

    @Test fun tall() = sheet(
        "widgets_tall", 2 * 352 + 12, 344 + 172 + 12, 0xFF3A4A5A.toInt(),
        listOf(
            Triple(12, 12, WidgetArt.reminder(reminder("QUR-002-186", favourite = true), 340f, 332f, scale, fonts, en, transparent = false)),
            Triple(364, 12, WidgetArt.reminder(reminder("HAD-0045", urdu = true), 340f, 332f, scale, fonts, ur, transparent = false)),
            Triple(12, 356, WidgetArt.prayer(prayer, 340f, 74f, scale, fonts, en)),
            Triple(364, 356, WidgetArt.tasbih(tasbih, 340f, 74f, scale, fonts, en)),
            Triple(12, 442, WidgetArt.prayer(prayer.copy(setup = "Set your location to see prayer times"), 160f, 74f, scale, fonts, en)),
            Triple(184, 442, WidgetArt.hijri(hijri, 160f, 74f, scale, fonts, en)),
            Triple(364, 442, WidgetArt.overview(overview("QUR-002-186"), 340f, 74f, scale, fonts, en)),
        ),
    )

    /** The prayer tracker at the sizes it can take, with and without a streak, and right-to-left. */
    @Test fun tracker() {
        val fresh = TrackerModel("2 of 5 prayed", "Start your streak today", false, cells(), now = "Maghrib", until = "Until 6:58 PM")
        // Mid-morning, in a forbidden stretch: the header names what comes next and when it starts.
        val waiting = tracker.copy(cells = cells().mapIndexed { i, c -> c.copy(state = if (i == 0) CellState.PRAYED else CellState.LATER, current = false) }, title = "1 of 5 prayed", now = "Dhuhr", until = "Starts 12:05 PM")
        sheet(
            "widgets_tracker", 2 * 352 + 12, 12 + 172 + 202 + 144 + 132 + 122 + 122, 0xFF3A4A5A.toInt(),
            listOf(
                Triple(12, 12, WidgetArt.tracker(tracker, 340f, 160f, scale, fonts, en)),
                Triple(364, 12, WidgetArt.tracker(fresh, 340f, 160f, scale, fonts, en)),
                Triple(12, 184, WidgetArt.tracker(tracker.copy(streak = "128-day streak"), 340f, 190f, scale, fonts, en)),
                Triple(364, 184, WidgetArt.tracker(trackerUr, 340f, 190f, scale, fonts, ur)),
                Triple(12, 386, WidgetArt.tracker(tracker, 340f, 132f, scale, fonts, en)),
                Triple(364, 386, WidgetArt.tracker(waiting, 340f, 132f, scale, fonts, en)),
                Triple(12, 530, WidgetArt.tracker(tracker, 340f, 110f, scale, fonts, en)),
                Triple(364, 530, WidgetArt.tracker(fresh, 250f, 120f, scale, fonts, en)),
                Triple(12, 662, WidgetArt.tracker(tracker, 160f, 160f, scale, fonts, en)),
                Triple(184, 662, WidgetArt.tracker(fresh, 160f, 160f, scale, fonts, en)),
                Triple(364, 662, WidgetArt.tracker(trackerUr, 250f, 110f, scale, fonts, ur)),
                Triple(364, 784, WidgetArt.tracker(tracker, 110f, 110f, scale, fonts, en)),
                Triple(486, 784, WidgetArt.tracker(trackerUr, 160f, 110f, scale, fonts, ur)),
            ),
        )
    }

    /** Right-to-left layouts, and the short and narrow sizes a widget can be resized to. */
    @Test fun edges() = sheet(
        "widgets_edges", 2 * 352 + 12, 3 * 172 + 12, 0xFF3A4A5A.toInt(),
        listOf(
            Triple(12, 12, WidgetArt.overview(overview("QUR-002-186").copy(prayer = prayerUr, hijri = "25 جمادی الثانی 1448ھ"), 340f, 160f, scale, fonts, ur)),
            Triple(364, 12, WidgetArt.prayer(prayerUr, 340f, 74f, scale, fonts, ur)),
            Triple(364, 98, WidgetArt.tasbih(tasbih, 340f, 60f, scale, fonts, ur)),
            Triple(12, 184, WidgetArt.reminder(reminder("HAD-0045"), 340f, 250f, scale, fonts, en, transparent = false)),
            Triple(364, 184, WidgetArt.prayer(prayer, 160f, 60f, scale, fonts, en)),
            Triple(536, 184, WidgetArt.hijri(hijri.copy(occasion = "Eid al-Fitr · tomorrow"), 160f, 160f, scale, fonts, en)),
            Triple(364, 256, WidgetArt.tasbih(tasbih, 160f, 60f, scale, fonts, en)),
            Triple(364, 328, WidgetArt.tracker(TrackerModel("All five prayed", "13-day streak", true, cells().map { it.copy(state = CellState.PRAYED) }, now = "Isha", until = "Until 5:21 AM"), 340f, 110f, scale, fonts, en)),
            Triple(12, 446, WidgetArt.tracker(tracker.copy(setup = "Set up prayer times"), 160f, 74f, scale, fonts, en)),
            Triple(184, 446, WidgetArt.reminder(reminder("QUR-002-186").copy(empty = "Reminders appear here once reviewed content is available on this device."), 160f, 74f, scale, fonts, en, transparent = false)),
        ),
    )

    /**
     * The pictures the phone's widget list shows (res/drawable-nodpi/widget_preview_*.webp). Written
     * to build/widget-previews; copy them over when a design changes.
     */
    @Test fun previews() {
        val dir = File("build/widget-previews").apply { mkdirs() }
        fun save(name: String, r: WidgetArt.Result, onWallpaper: Boolean = false) {
            val out = if (!onWallpaper) r.bitmap else Bitmap.createBitmap(r.bitmap.width, r.bitmap.height, Bitmap.Config.ARGB_8888).also {
                // Plain text has no card: show it on a patch of wallpaper, or a light list would hide it.
                val c = Canvas(it)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.LinearGradient(0f, 0f, it.width.toFloat(), it.height.toFloat(), 0xFF2B3A48.toInt(), 0xFF465A6C.toInt(), android.graphics.Shader.TileMode.CLAMP)
                }
                c.drawRoundRect(android.graphics.RectF(0f, 0f, it.width.toFloat(), it.height.toFloat()), 24f * scale, 24f * scale, p)
                c.drawBitmap(r.bitmap, 0f, 0f, null)
            }
            @Suppress("DEPRECATION")
            val format = if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
            File(dir, "widget_preview_$name.webp").outputStream().use { check(out.compress(format, 92, it)) }
            File(dir, "widget_preview_$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        save("reminder", WidgetArt.reminder(reminder("QUR-002-186", favourite = true), 340f, 250f, scale, fonts, en, transparent = false))
        save("reminder_plain", WidgetArt.reminder(reminder("QUR-002-186"), 340f, 160f, scale, fonts, en, transparent = true), onWallpaper = true)
        save("prayer", WidgetArt.prayer(prayer, 160f, 160f, scale, fonts, en))
        save("tracker", WidgetArt.tracker(tracker, 340f, 160f, scale, fonts, en))
        save("hijri", WidgetArt.hijri(hijri, 160f, 160f, scale, fonts, en))
        save("overview", WidgetArt.overview(overview("QUR-094-006"), 340f, 160f, scale, fonts, en))
        save("name", WidgetArt.name(name, 160f, 160f, scale, fonts, en))
        save("qibla", WidgetArt.qibla(qibla, 160f, 160f, scale, fonts, en))
        save("tasbih", WidgetArt.tasbih(tasbih, 160f, 160f, scale, fonts, en))
    }
}
