package app.noor.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ApplicationProvider
import app.noor.R
import app.noor.data.hijri.Occasion
import app.noor.data.hijri.UpcomingOccasion
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentType
import app.noor.domain.model.CurrentPrayer
import app.noor.domain.model.HadithMeta
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import app.noor.domain.model.ReligiousContent
import app.noor.domain.model.ReviewStatus
import app.noor.domain.model.Translation
import app.noor.domain.names.AsmaUlHusna
import app.noor.domain.prayer.TrackerDay
import app.noor.ui.theme.QuoteFontPrefs
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Builds each widget the way the home screen gets it (Glance to RemoteViews to real views) and
 * checks what cannot be seen in the pictures alone: that it builds at all, that the live countdown
 * is there, and that each tap zone lies over the part of the picture it belongs to, in left-to-right
 * and right-to-left layouts. Also writes app/build/nightclock-shots/widgets_live.png with the zones
 * outlined.
 */
@OptIn(ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetGlanceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val density get() = context.resources.displayMetrics.density

    private class Host(val kind: WidgetKind, val data: WidgetData, val tasbih: TasbihState) : GlanceAppWidget() {
        override val sizeMode: SizeMode = SizeMode.Exact
        override suspend fun provideGlance(context: Context, id: GlanceId) {
            val fonts = WidgetArt.Fonts(context)
            provideContent { WidgetContent(context, kind, data, tasbih, fonts) }
        }
    }

    /** A real hadith from the content asset (never made-up text). */
    private fun hadith(): ReligiousContent {
        val a = JSONObject(File("src/main/assets/content/noor_content.json").readText()).getJSONArray("items")
        val o = (0 until a.length()).map { a.getJSONObject(it) }.first { it.getString("id") == "HAD-0045" }
        return ReligiousContent(
            id = "HAD-0045", type = ContentType.HADITH, categoryId = o.getString("category"), referenceKey = o.getString("ref"),
            arabicText = o.getString("ar"),
            translations = listOf(Translation(ContentLanguage.ENGLISH, o.getString("en"), "hadeethenc-en"), Translation(ContentLanguage.URDU, o.getString("ur"), "hadeethenc-ur")),
            reviewStatus = ReviewStatus.PENDING_REVIEW, reviewedBy = null,
            hadith = HadithMeta(o.getString("externalId"), null, null, o.getString("attributionEn"), null, o.optString("gradeEn"), null, null, null, null, null, null),
            contentHash = "x",
        )
    }

    /** Mid-afternoon: Fajr and Dhuhr ticked, Asr under way, Maghrib and Isha still to come. */
    private fun data(lang: String): WidgetData {
        val now = ZonedDateTime.now()
        val times = listOf(
            PrayerTime(PrayerName.FAJR, now.minusHours(9)), PrayerTime(PrayerName.DHUHR, now.minusHours(3)), PrayerTime(PrayerName.ASR, now.minusMinutes(30)),
            PrayerTime(PrayerName.MAGHRIB, now.plusMinutes(72)), PrayerTime(PrayerName.ISHA, now.plusHours(3)),
        )
        val ctx = context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(Locale(lang)) })
        return WidgetData(
            uiLang = lang, ctx = ctx, numerals = ClockNumerals.LATIN, is24 = false, now = now, radius = 24f,
            content = hadith(), favourite = false, translation = if (lang == "ur") ContentLanguage.URDU else ContentLanguage.ENGLISH, showArabic = false,
            reference = "Narrated by At-Tirmidhi · HadeethEnc.com", fonts = QuoteFontPrefs(),
            current = CurrentPrayer(PrayerName.ASR, times[2].time, times[3].time), after = times[3],
            tracker = TrackerDay(now.toLocalDate(), times, setOf(PrayerName.FAJR, PrayerName.DHUHR), 12),
            hijri = "25 Jumada al-Akhirah 1448 AH", hijriDay = "25", hijriMonth = "Jumada al-Akhirah", hijriYear = "1448 AH", moonDay = 25,
            gregorianShort = "Sat, 5 Dec", occasion = UpcomingOccasion(Occasion.RAMADAN, 74), name = AsmaUlHusna.all[46],
        )
    }

    private class Built(val bitmap: Bitmap, val root: View, val taps: List<Rect>)

    private fun build(kind: WidgetKind, data: WidgetData, wDp: Int, hDp: Int): Built = runBlocking {
        val views = withTimeout(60_000) { Host(kind, data, TasbihState(0, 21, 153, "")).compose(context, size = DpSize(wDp.dp, hDp.dp)) }
        val w = (wDp * density).toInt()
        val h = (hDp * density).toInt()
        val root = views.apply(context, FrameLayout(context))
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val taps = mutableListOf<Rect>()
        fun walk(v: View, x: Int, y: Int) {
            val left = x + v.left
            val top = y + v.top
            if (v.hasOnClickListeners()) taps += Rect(left, top, left + v.width, top + v.height)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), left, top)
        }
        walk(root, 0, 0)
        Built(bitmap, root, taps)
    }

    /** The smallest tap target under a point given in dp: the one a finger there would hit. */
    private fun Built.at(xDp: Float, yDp: Float): Rect? =
        taps.filter { it.contains((xDp * density).toInt(), (yDp * density).toInt()) }.minByOrNull { it.width().toLong() * it.height() }

    private fun Built.isWhole(r: Rect?) = r != null && r.width() >= bitmap.width - 2 && r.height() >= bitmap.height - 2

    /**
     * The live countdown is there, shows the whole time on one line inside the widget, and sits where
     * the picture leaves room for it ([kind] drawn at the same size says where that is).
     */
    private fun Built.assertCountdown(kind: WidgetKind, data: WidgetData, wDp: Int, hDp: Int) {
        val at = data.draw(kind, wDp.toFloat(), hDp.toFloat(), 1f, WidgetArt.Fonts(context), TasbihState()).chrono
        assertNotNull("$kind has room for a countdown", at)
        val chrono = root.findViewById<Chronometer>(R.id.countdown)
        assertNotNull("$kind countdown", chrono)
        val text = chrono.text.toString()
        assertTrue(text, Regex("[0-9]+:[0-9][0-9]").containsMatchIn(text))
        val layout = chrono.layout
        assertEquals("$kind: $text on one line", 1, layout.lineCount)
        assertEquals(0, chrono.scrollX)
        // Where it is inside the widget (nothing is attached to a window here, so add up the parents).
        val box = IntArray(2)
        var v: View = chrono
        while (v !== root) {
            box[0] += v.left
            box[1] += v.top
            v = v.parent as View
        }
        val left = box[0] + layout.getLineLeft(0)
        val right = box[0] + layout.getLineRight(0)
        assertTrue("$kind: $text from $left to $right of ${bitmap.width}", left >= 0f && right <= bitmap.width && right - left > 20 * density)
        assertEquals("$kind top", at!!.y * density, box[1].toFloat(), 2f * density)
        // And it is drawn in the same place the still picture puts it: start, centre or end.
        val mid = (left + right) / 2f / density
        when (at.gravity) {
            android.view.Gravity.CENTER_HORIZONTAL -> assertEquals("$kind centred", wDp / 2f, mid, 2f)
            android.view.Gravity.LEFT -> assertEquals("$kind left", at.left, left / density, 1.5f)
            else -> assertEquals("$kind right", wDp - at.right, right / density, 1.5f)
        }
    }

    @Test fun everyWidgetBuilds_withItsCountdownAndTapZonesInPlace() {
        val en = data("en")
        val sheet = mutableListOf<Triple<Int, Int, Built>>()

        // Reminder: save and "another one" at the top end; everywhere else opens the reminder.
        val reminder = build(WidgetKind.REMINDER, en, 340, 250).also { sheet += Triple(12, 12, it) }
        assertEquals(3, reminder.taps.size)
        val next = reminder.at(340f - 22f, 24f)
        val heart = reminder.at(340f - 58f, 24f)
        assertTrue(!reminder.isWhole(next) && !reminder.isWhole(heart) && next != heart)
        assertTrue(reminder.isWhole(reminder.at(170f, 150f)))

        // The same in Urdu: the picture is mirrored, so the two buttons are at the left.
        val urdu = build(WidgetKind.REMINDER, data("ur"), 340, 250).also { sheet += Triple(364, 12, it) }
        assertTrue(!urdu.isWhole(urdu.at(22f, 24f)) && !urdu.isWhole(urdu.at(58f, 24f)))
        assertTrue(urdu.isWhole(urdu.at(340f - 22f, 24f)))

        // Tracker: the three prayers whose time has come can be ticked; Maghrib and Isha cannot yet.
        val tracker = build(WidgetKind.TRACKER, en, 340, 160).also { sheet += Triple(12, 274, it) }
        assertEquals(4, tracker.taps.size)
        val col = (340f - 28f) / 5f
        for (i in 0..2) assertTrue("prayer $i", !tracker.isWhole(tracker.at(14f + col * (i + 0.5f), 100f)))
        for (i in 3..4) assertTrue("prayer $i", tracker.isWhole(tracker.at(14f + col * (i + 0.5f), 100f)))
        val trackerUr = build(WidgetKind.TRACKER, data("ur"), 340, 160).also { sheet += Triple(364, 274, it) }
        assertTrue(!trackerUr.isWhole(trackerUr.at(340f - 14f - col * 0.5f, 100f)))
        assertTrue(trackerUr.isWhole(trackerUr.at(14f + col * 0.5f, 100f)))

        // Current prayer and the overview carry a live countdown.
        val prayer = build(WidgetKind.PRAYER, en, 160, 160).also { sheet += Triple(12, 446, it) }
        assertEquals(1, prayer.taps.size)
        prayer.assertCountdown(WidgetKind.PRAYER, en, 160, 160)
        assertTrue(prayer.root.findViewById<Chronometer>(R.id.countdown).text.contains("left"))
        val overview = build(WidgetKind.OVERVIEW, en, 340, 160).also { sheet += Triple(364, 446, it) }
        assertEquals(3, overview.taps.size)
        overview.assertCountdown(WidgetKind.OVERVIEW, en, 340, 160)

        // Tasbih: the whole face counts, with a reset corner; the rest have no countdown.
        val tasbih = build(WidgetKind.TASBIH, en, 160, 160).also { sheet += Triple(184, 446, it) }
        assertEquals(2, tasbih.taps.size)
        assertTrue(!tasbih.isWhole(tasbih.at(160f - 20f, 20f)))
        assertNull(tasbih.root.findViewById<Chronometer>(R.id.countdown))
        for ((i, kind) in listOf(WidgetKind.NAME, WidgetKind.HIJRI, WidgetKind.REMINDER_PLAIN, WidgetKind.QIBLA).withIndex()) {
            val w = if (kind == WidgetKind.REMINDER_PLAIN) 340 else 160
            val built = build(kind, en, w, 160).also { sheet += Triple(12 + i * 172, 618, it) }
            assertEquals(kind.name, if (kind == WidgetKind.REMINDER_PLAIN) 3 else 1, built.taps.size)
        }
        val wide = build(WidgetKind.PRAYER, en, 340, 74).also { sheet += Triple(12, 790, it) }
        wide.assertCountdown(WidgetKind.PRAYER, en, 340, 74)
        // Right-to-left, and the longest night: Isha until Fajr, more than ten hours to go.
        val ur = data("ur")
        val night = ur.copy(current = CurrentPrayer(PrayerName.ISHA, ur.now.minusMinutes(5), ur.now.plusHours(11).plusMinutes(59)))
        build(WidgetKind.PRAYER, night, 340, 74).also { sheet += Triple(364, 790, it) }.assertCountdown(WidgetKind.PRAYER, night, 340, 74)
        build(WidgetKind.PRAYER, night, 160, 160).also { sheet += Triple(12, 876, it) }.assertCountdown(WidgetKind.PRAYER, night, 160, 160)
        build(WidgetKind.OVERVIEW, night, 280, 160).also { sheet += Triple(184, 876, it) }.assertCountdown(WidgetKind.OVERVIEW, night, 280, 160)
        build(WidgetKind.OVERVIEW, night.copy(uiLang = "en", ctx = en.ctx), 280, 160).assertCountdown(WidgetKind.OVERVIEW, en, 280, 160)

        // For the eye: every widget as built, with its tap zones outlined.
        val out = Bitmap.createBitmap((716 * density).toInt(), (1048 * density).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFF3A4A5A.toInt())
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = density; color = 0xFFFF5A7A.toInt() }
        for ((x, y, b) in sheet) {
            c.save()
            c.translate(x * density, y * density)
            c.drawBitmap(b.bitmap, 0f, 0f, null)
            b.taps.filterNot { b.isWhole(it) }.forEach { c.drawRect(it, line) }
            c.restore()
        }
        File("build/nightclock-shots").mkdirs()
        File("build/nightclock-shots/widgets_live.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
