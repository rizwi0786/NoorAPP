package app.noor.platform.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentType
import app.noor.domain.model.HadithMeta
import app.noor.domain.model.PatternKind
import app.noor.domain.model.ReligiousContent
import app.noor.domain.model.ReviewStatus
import app.noor.domain.model.Translation
import app.noor.domain.names.AsmaUlHusna
import app.noor.platform.nightclock.sampleNightClock
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Lock-screen wallpaper with the reminder card, with and without the Name medallion. -Pnoor.shots=true */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class LockCrownShots {
    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private fun item(id: String): ReligiousContent {
        val a = JSONObject(File("src/main/assets/content/noor_content.json").readText()).getJSONArray("items")
        val o = (0 until a.length()).map { a.getJSONObject(it) }.first { it.getString("id") == id }
        return ReligiousContent(
            id = id, type = ContentType.HADITH, categoryId = o.getString("category"), referenceKey = o.getString("ref"),
            arabicText = o.getString("ar"),
            translations = listOf(Translation(ContentLanguage.ENGLISH, o.getString("en"), "hadeethenc-en"), Translation(ContentLanguage.URDU, o.getString("ur"), "hadeethenc-ur")),
            reviewStatus = ReviewStatus.PENDING_REVIEW, reviewedBy = null,
            hadith = HadithMeta(o.getString("externalId"), null, null, o.getString("attributionEn"), null, o.optString("gradeEn"), null, null, null, null, null, null),
            contentHash = "x",
        )
    }

    private fun lock(wp: app.noor.domain.model.Wallpaper, crown: Boolean, lang: String = "en", clock: app.noor.domain.model.ClockPosition = app.noor.domain.model.ClockPosition.UPPER_THIRD): Bitmap {
        val w = 1080; val h = 2400
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        PatternRenderer.draw(c, w.toFloat(), h.toFloat(), wp)
        val n = AsmaUlHusna.all[46]
        val overlay = ReminderOverlayRenderer.Overlay(
            content = item("HAD-0045"), translationLanguage = if (lang == "ur") ContentLanguage.URDU else ContentLanguage.ENGLISH, showArabic = true,
            referenceLabel = "Narrated by At-Tirmidhi · Authentic · HadeethEnc.com",
            hijri = ReminderOverlayRenderer.HijriHeader("25", "Jumada al-Akhirah", "1448 AH", rtl = false),
            prayer = sampleNightClock().prayer,
            crown = if (crown) ReminderOverlayRenderer.Crown(n.arabic, n.meaning(lang), rtl = lang != "en") else null,
            clock = clock,
        )
        ReminderOverlayRenderer(ApplicationProvider.getApplicationContext()).draw(c, w.toFloat(), h.toFloat(), overlay, bmp.copy(Bitmap.Config.ARGB_8888, false), wp)
        return bmp
    }

    private fun sheet(name: String, shots: List<Bitmap>) {
        val sw = 432; val sh = 960; val gap = 12
        val out = Bitmap.createBitmap(shots.size * (sw + gap) + gap, sh + gap * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(0xFF2A2A2A.toInt())
        shots.forEachIndexed { i, b -> val x = gap + i * (sw + gap).toFloat(); c.drawBitmap(b, null, RectF(x, gap.toFloat(), x + sw, gap + sh.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG)) }
        File("build/nightclock-shots").mkdirs()
        File("build/nightclock-shots/$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The three places the phone's clock can be said to sit, each with a stand-in clock drawn where the preview puts it. */
    @Test fun clockPositions() {
        val star = WallpaperCatalog.all.first { it.pattern == PatternKind.ZELLIGE_STAR }
        val shots = listOf(app.noor.domain.model.ClockPosition.TOP to 0.09f, app.noor.domain.model.ClockPosition.UPPER_THIRD to 0.15f, app.noor.domain.model.ClockPosition.CENTER to 0.30f).map { (p, top) ->
            lock(star, true, clock = p).also { b ->
                val c = Canvas(b)
                val date = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 44f; textAlign = Paint.Align.CENTER }
                val time = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 216f; textAlign = Paint.Align.CENTER }
                c.drawText("Wednesday, 16 December", 540f, 2400f * top + 50f, date)
                c.drawText("11:35", 540f, 2400f * top + 280f, time)
            }
        }
        sheet("lock_clock_positions", shots)
    }

    @Test fun crown() {
        val star = WallpaperCatalog.all.first { it.pattern == PatternKind.ZELLIGE_STAR }
        val girih = WallpaperCatalog.all.first { it.pattern == PatternKind.GIRIH_10 }
        val ring = WallpaperCatalog.all.first { it.pattern == PatternKind.MINIMAL_RING }
        val arch = WallpaperCatalog.all.first { it.pattern == PatternKind.MIHRAB }
        sheet("lock_crown", listOf(lock(star, false), lock(star, true), lock(girih, true, "ur"), lock(ring, true), lock(arch, true), lock(WallpaperCatalog.all.first { it.pattern == PatternKind.ARCH_COLONNADE }, true, "ur")))
    }
}
