package app.noor.platform.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import app.noor.domain.model.PatternKind
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the star-pattern wallpapers to app/build/wallpaper-shots. Skipped unless -Pnoor.shots=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class StarPatternShots {
    @Test fun render() {
        assumeTrue(System.getProperty("noor.shots") == "true")
        val dir = File("build/wallpaper-shots").apply { mkdirs() }
        val kinds = setOf(PatternKind.CAIRO_STAR_8, PatternKind.ROSETTE_12, PatternKind.MEDALLION_12, PatternKind.HEXAGRAM_WEAVE, PatternKind.DECAGON_GIRIH,
            PatternKind.ZELLIGE_STAR, PatternKind.PERSIAN_TILE, PatternKind.SAMARKAND_TILE, PatternKind.JALI_SCREEN, PatternKind.ARDABIL_WOOD)
        val only = System.getProperty("noor.shots.only")?.split(",")?.toSet()
        for (w in WallpaperCatalog.all.filter { it.pattern in kinds }) {
            if (only != null && w.id !in only) continue
            val bmp = Bitmap.createBitmap(540, 1170, Bitmap.Config.ARGB_8888)
            PatternRenderer.draw(Canvas(bmp), 540f, 1170f, w)
            File(dir, "${w.id}_${w.pattern}_${WallpaperCatalog.palette(w).key}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

/** Design exploration: -Dnoor.shots.specs=GRID:angle:scale,… renders each spec with one palette. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class StarSpecShots {
    @Test fun render() {
        val specs = System.getProperty("noor.shots.specs") ?: return
        val dir = File("build/wallpaper-specs").apply { mkdirs() }
        val p = WallpaperCatalog.palettes[(System.getProperty("noor.shots.palette") ?: "0").toInt()]
        for (s in specs.split(",")) {
            val (g, a, sc) = s.split(":")
            val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
            StarPatterns.draw(Canvas(bmp), 400f, 400f, 400f / 1080f, p, StarPatterns.Spec(StarPatterns.Grid.valueOf(g), a.toDouble(), sc.toFloat()), StarPatterns.Finish.WOOD, seed = 1)
            File(dir, "$g-$a.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
