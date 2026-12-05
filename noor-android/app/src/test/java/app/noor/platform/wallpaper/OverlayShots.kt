package app.noor.platform.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentType
import app.noor.domain.model.ReligiousContent
import app.noor.domain.model.ReviewStatus
import app.noor.domain.model.Translation
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the lock reminder card over the brightest / busiest wallpapers. Skipped unless -Pnoor.shots=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class OverlayShots {
    @Test fun render() {
        assumeTrue(System.getProperty("noor.shots") == "true")
        val dir = File("build/overlay-shots").apply { mkdirs() }
        val renderer = ReminderOverlayRenderer(ApplicationProvider.getApplicationContext())
        val content = ReligiousContent(
            "q1", ContentType.QURAN, "c", "2:286",
            "لَا يُكَلِّفُ ٱللَّهُ نَفْسًا إِلَّا وُسْعَهَا",
            listOf(Translation(ContentLanguage.ENGLISH, "Allah does not burden a soul beyond that it can bear.", "s")),
            ReviewStatus.entries.first(), null, contentHash = "h",
        )
        val hijri = ReminderOverlayRenderer.HijriHeader("14", "Jumada al-Akhirah", "1448 AH", rtl = false)
        // Rank wallpapers by how bright the card area is, using small renders.
        val ranked = WallpaperCatalog.all.filter { it.pattern != app.noor.domain.model.PatternKind.PHOTO }.map { w ->
            val s = Bitmap.createBitmap(108, 234, Bitmap.Config.ARGB_8888)
            PatternRenderer.draw(Canvas(s), 108f, 234f, w)
            var sum = 0.0
            for (y in 100 until 180) for (x in 10 until 98) { val p = s.getPixel(x, y); sum += Color.red(p) + Color.green(p) + Color.blue(p) }
            w to sum
        }.sortedByDescending { it.second }
        val only = System.getProperty("noor.shots.only")?.split(",")?.toSet()
        val picks = if (only != null) WallpaperCatalog.all.filter { it.id in only } else ranked.take(8).map { it.first }
        for (w in picks) for (glass in listOf(true, false)) {
            val bmp = Bitmap.createBitmap(540, 1170, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            PatternRenderer.draw(c, 540f, 1170f, w)
            val bg = bmp.copy(Bitmap.Config.ARGB_8888, false)
            renderer.draw(c, 540f, 1170f, ReminderOverlayRenderer.Overlay(content, ContentLanguage.ENGLISH, true, "Al-Baqarah 2:286", hijri, glass = glass), bg)
            File(dir, "${w.id}_${if (glass) "glass" else "solid"}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
