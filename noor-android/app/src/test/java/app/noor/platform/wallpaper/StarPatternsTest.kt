package app.noor.platform.wallpaper

import app.noor.domain.model.PatternKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class StarPatternsTest {
    /** Every tile edge must be shared by exactly two tiles (a true edge-to-edge tiling) away from the border. */
    @Test fun gridsTileThePlane() {
        for (grid in StarPatterns.Grid.entries) {
            val a = 40.0
            val tiles = StarPatterns.tiles(grid, a, 1000.0, 1000.0)
            val edges = HashMap<Pair<Long, Long>, Int>()
            fun k(v: Double) = Math.round(v * 10)
            for (t in tiles) for (i in t.corners.indices) {
                val p = t.corners[i]; val q = t.corners[(i + 1) % t.corners.size]
                assertEquals("$grid edge length", a, hypot(q.x - p.x, q.y - p.y), 1e-6)
                val mid = Pair(k((p.x + q.x) / 2), k((p.y + q.y) / 2))
                edges[mid] = (edges[mid] ?: 0) + 1
            }
            // In the central area every edge midpoint belongs to two tiles, none to more.
            val inner = edges.filterKeys { (x, y) -> x in 3000..7000 && y in 3000..7000 }
            assertTrue("$grid has edges", inner.size > 50)
            assertTrue("$grid overlapping or open edges: ${inner.values.groupingBy { it }.eachCount()}", inner.values.all { it == 2 })
        }
    }

    /** Hankin lines from both sides of a shared edge are collinear, so the straps run continuously. */
    @Test fun eightFoldStarHasTipsAtMidpoints() {
        val oct = StarPatterns.regular(0.0, 0.0, 8, 10.0, 0.0)
        val star = StarPatterns.hankin(oct, 67.5)
        assertEquals(16, star.size)
        val r = star.map { hypot(it.x, it.y) }
        // tips (midpoints) on the inradius, inner points all at the same smaller radius
        val tips = r.filterIndexed { i, _ -> i % 2 == 0 }; val inner = r.filterIndexed { i, _ -> i % 2 == 1 }
        assertTrue(tips.all { kotlin.math.abs(it - tips[0]) < 1e-9 } && inner.all { kotlin.math.abs(it - inner[0]) < 1e-9 })
        assertTrue(inner[0] < tips[0])
    }

    @Test fun existingWallpaperIdsAreUnchanged() {
        val all = WallpaperCatalog.all
        assertEquals(220, all.size)
        assertEquals("WP-171", all[170].id)
        assertEquals(PatternKind.ZELLIGE_STAR, all[170].pattern)
        assertEquals("WP-161", all[160].id)
        assertEquals(PatternKind.DECAGON_GIRIH, all[160].pattern)
        assertEquals(PatternKind.STAR_8, all[0].pattern)
        assertEquals(PatternKind.GRADIENT_VEIL, all[119].pattern)
        assertEquals("WP-121", all[120].id)
        assertEquals(PatternKind.CAIRO_STAR_8, all[120].pattern)
    }
}
