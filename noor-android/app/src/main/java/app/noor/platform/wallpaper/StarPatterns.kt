package app.noor.platform.wallpaper

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Classical Islamic star patterns as found on Mamluk-era Cairo woodwork, marble and stucco,
 * built the traditional way rather than by overlaying shapes:
 *
 *  1. a tiling of regular polygons (octagons + squares, dodecagons + triangles, …);
 *  2. Hankin's "polygons in contact" method: from the midpoint of every edge two lines leave at a
 *     fixed contact angle and stop where they meet their neighbours — this yields the stars;
 *  3. the lines are drawn as interlaced straps (alternately over / under at each crossing), with
 *     the star fields inlaid in contrasting material.
 *
 * Original drawings generated on device from geometry; no photographs or third-party artwork.
 */
internal object StarPatterns {

    enum class Grid { OCT_SQUARE, DODECA_TRI, DODECA_HEX_SQUARE, HEX, DECAGON_BOWTIE }

    data class Spec(
        val grid: Grid,
        /** Contact angle in degrees (between the edge and the outgoing line). */
        val contact: Double,
        /** Size of the repeat relative to the 1080-unit design width. */
        val scale: Float,
    )

    data class Pt(val x: Double, val y: Double)

    /** One tile of the polygon grid. */
    class Tile(val kind: Int, val corners: List<Pt>)

    /** A strap crossing at edge midpoint [m]: the strap towards [over] passes over the one towards [under]. */
    class Crossing(val m: Pt, val over: Pt, val under: Pt)

    /** What the construction draws inside one tile. */
    class Motif(
        /** Inlaid regions bounded by straps (stars, kites), with a material class. */
        val fills: List<Pair<Int, List<Pt>>>,
        /** Regions touching tile corners; merged with neighbouring tiles' pieces at the same corners. */
        val cornerPieces: List<Pair<List<Pt>, List<Pt>>>,
        /** Closed strap outlines. */
        val rings: List<List<Pt>>,
        val crossings: List<Crossing>,
    )

    /** Motif of a regular / convex tile: Hankin star, corner kites, crossings at every edge midpoint. */
    fun convexMotif(t: Tile, contactDeg: Double): Motif {
        val s = hankin(t.corners, contactDeg); val n = t.corners.size
        val pieces = List(n) { i -> listOf(t.corners[(i + 1) % n]) to listOf(s[2 * i], t.corners[(i + 1) % n], s[(2 * i + 2) % (2 * n)], s[2 * i + 1]) }
        val crossings = List(n) { i -> Crossing(s[2 * i], s[2 * i + 1], s[(2 * i - 1 + 2 * n) % (2 * n)]) }
        return Motif(listOf(t.kind to s), pieces, listOf(s), crossings)
    }

    /**
     * The girih "bow-tie" (concave hexagon, angles 72-72-216-72-72-216) at contact angle 54°:
     * a small kite at each end; lines meet every edge at its midpoint, continuing the decagons' lines.
     */
    fun bowtieMotif(t: Tile, contactDeg: Double): Motif {
        val c0 = t.corners; val n = 6
        fun cross(i: Int): Double {
            val a = c0[(i + n - 1) % n]; val b = c0[i]; val c = c0[(i + 1) % n]
            return (a.x - b.x) * (c.y - b.y) - (a.y - b.y) * (c.x - b.x)
        }
        // rotate so that the two reflex corners sit at indices 1 and 4
        val signs = List(n) { cross(it) > 0 }
        val reflexSign = signs.groupingBy { it }.eachCount().minByOrNull { it.value }!!.key
        val first = (0 until n).first { signs[it] == reflexSign }
        val v = List(n) { c0[(first - 1 + it + n) % n] }
        fun mid(i: Int) = Pt((v[i % n].x + v[(i + 1) % n].x) / 2, (v[i % n].y + v[(i + 1) % n].y) / 2)
        val m = List(n) { mid(it) }
        val cx = v.sumOf { it.x } / n; val cy = v.sumOf { it.y } / n
        val th = contactDeg * PI / 180
        fun ray(from: Pt, toward: Pt): Pt {
            val dx = toward.x - from.x; val dy = toward.y - from.y; val l = hypot(dx, dy)
            val ux = dx / l; val uy = dy / l; val c = cos(th); val sn = sin(th)
            val r1 = Pt(ux * c - uy * sn, ux * sn + uy * c); val r2 = Pt(ux * c + uy * sn, -ux * sn + uy * c)
            val tx = cx - from.x; val ty = cy - from.y
            return if (r1.x * tx + r1.y * ty >= r2.x * tx + r2.y * ty) r1 else r2
        }
        fun meet(a: Pt, ra: Pt, b: Pt, rb: Pt): Pt {
            val det = ra.x * (-rb.y) - ra.y * (-rb.x)
            val tt = ((b.x - a.x) * (-rb.y) - (b.y - a.y) * (-rb.x)) / det
            return Pt(a.x + tt * ra.x, a.y + tt * ra.y)
        }
        val xl = meet(m[0], ray(m[0], v[1]), m[4], ray(m[4], v[4]))
        val xr = meet(m[1], ray(m[1], v[1]), m[3], ray(m[3], v[4]))
        val left = listOf(m[5], m[0], xl, m[4]); val right = listOf(m[2], m[3], xr, m[1])
        val pieces = listOf(
            listOf(v[0]) to listOf(m[5], v[0], m[0]),
            listOf(v[5]) to listOf(m[4], v[5], m[5]),
            listOf(v[2]) to listOf(m[1], v[2], m[2]),
            listOf(v[3]) to listOf(m[2], v[3], m[3]),
            listOf(v[1], v[4]) to listOf(m[0], v[1], m[1], xr, m[3], v[4], m[4], xl),
        )
        // ends of the two straps at each midpoint; the one heading to the next corner goes over
        val ends = listOf(m[5] to xl, xr to m[2], m[1] to m[3], m[2] to xr, xl to m[5], m[4] to m[0])
        val crossings = List(n) { i ->
            val fwd = v[(i + 1) % n]; val (a, b) = ends[i]
            fun score(p: Pt) = (p.x - m[i].x) * (fwd.x - m[i].x) + (p.y - m[i].y) * (fwd.y - m[i].y)
            if (score(a) >= score(b)) Crossing(m[i], a, b) else Crossing(m[i], b, a)
        }
        return Motif(listOf(1 to left, 1 to right), pieces, listOf(left, right), crossings)
    }

    fun motif(t: Tile, contactDeg: Double): Motif {
        val n = t.corners.size
        val convex = (0 until n).map { i ->
            val a = t.corners[(i + n - 1) % n]; val b = t.corners[i]; val c = t.corners[(i + 1) % n]
            (a.x - b.x) * (c.y - b.y) - (a.y - b.y) * (c.x - b.x) > 0
        }.distinct().size == 1
        return if (convex) convexMotif(t, contactDeg) else bowtieMotif(t, contactDeg)
    }

    // ── geometry (pure, unit-tested) ─────────────────────────────────────────────────────────

    /** Regular polygon: [n] sides of length [a], one edge's outward normal at [normal] radians. */
    fun regular(cx: Double, cy: Double, n: Int, a: Double, normal: Double): List<Pt> {
        val r = a / (2 * sin(PI / n))
        return List(n) { k ->
            val ang = normal - PI / n + 2 * PI * k / n
            Pt(cx + r * cos(ang), cy + r * sin(ang))
        }
    }

    /** All tiles of [grid] (edge length [a]) whose centre lies within the padded rectangle. */
    fun tiles(grid: Grid, a: Double, w: Double, h: Double): List<Tile> {
        val s3 = sqrt(3.0)
        // (lattice v1, v2) and the tiles of one cell: (kind, dx, dy, sides, normal)
        data class Proto(val kind: Int, val dx: Double, val dy: Double, val n: Int, val normal: Double, val shape: List<Pt>? = null)
        val v1: Pt; val v2: Pt; val cell: List<Proto>
        when (grid) {
            Grid.OCT_SQUARE -> {
                val l = a * (1 + sqrt(2.0))
                v1 = Pt(l, 0.0); v2 = Pt(0.0, l)
                cell = listOf(Proto(0, 0.0, 0.0, 8, 0.0), Proto(1, l / 2, l / 2, 4, PI / 4))
            }
            Grid.DODECA_TRI -> {
                val d = a * (2 + s3)
                v1 = Pt(d, 0.0); v2 = Pt(d / 2, d * s3 / 2)
                val c1 = Pt((v1.x + v2.x) / 3, (v1.y + v2.y) / 3)
                cell = listOf(
                    Proto(0, 0.0, 0.0, 12, 0.0),
                    Proto(1, c1.x, c1.y, 3, 7 * PI / 6),
                    Proto(1, 2 * c1.x, 2 * c1.y, 3, PI / 6),
                )
            }
            Grid.DODECA_HEX_SQUARE -> {
                val d = a * (3 + s3)
                v1 = Pt(d, 0.0); v2 = Pt(d / 2, d * s3 / 2)
                val c1 = Pt((v1.x + v2.x) / 3, (v1.y + v2.y) / 3)
                cell = listOf(
                    Proto(0, 0.0, 0.0, 12, 0.0),
                    Proto(2, v1.x / 2, v1.y / 2, 4, 0.0),
                    Proto(2, v2.x / 2, v2.y / 2, 4, PI / 3),
                    Proto(2, (v1.x + v2.x) / 2, (v1.y + v2.y) / 2, 4, 2 * PI / 3),
                    Proto(1, c1.x, c1.y, 6, 7 * PI / 6),
                    Proto(1, 2 * c1.x, 2 * c1.y, 6, PI / 6),
                )
            }
            Grid.HEX -> {
                val d = a * s3
                v1 = Pt(d, 0.0); v2 = Pt(d / 2, d * s3 / 2)
                cell = listOf(Proto(0, 0.0, 0.0, 6, 0.0))
            }
            Grid.DECAGON_BOWTIE -> {
                // Decagons touching on a centred-rectangular lattice (neighbours at ±36°, ±144°);
                // each gap between four decagons is a concave hexagon (the girih "bow-tie").
                val r = a / (2 * kotlin.math.tan(PI / 10))
                val d = 2 * r
                val c36 = cos(PI / 5); val s36 = sin(PI / 5)
                v1 = Pt(2 * d * c36, 0.0); v2 = Pt(d * c36, d * s36)
                val g = Pt(0.0, d * s36)
                val top = Pt(0.0, 2 * d * s36)
                val dec0 = regular(0.0, 0.0, 10, a, 0.0)
                val decT = regular(top.x, top.y, 10, a, 0.0)
                // the three corners of each decagon that face the gap
                val near = (dec0 + decT).filter { hypot(it.x - g.x, it.y - g.y) < a * 1.9 }
                val bow = near.sortedBy { kotlin.math.atan2(it.y - g.y, it.x - g.x) }.map { Pt(it.x - g.x, it.y - g.y) }
                cell = listOf(Proto(0, 0.0, 0.0, 10, 0.0), Proto(1, g.x, g.y, 6, 0.0, bow))
            }
        }
        val step = min(hypot(v1.x, v1.y), abs(v2.y))
        val pad = 2.5 * hypot(v1.x, v2.y)
        val nj = ceil((h + 2 * pad) / abs(v2.y)).toInt() + 2
        val out = ArrayList<Tile>()
        for (j in -2..nj) {
            val oy = -pad + j * v2.y
            // shift i so that rows of a skewed lattice still start left of the screen
            val shift = (j * v2.x / v1.x).toInt()
            val ni = ceil((w + 2 * pad) / v1.x).toInt() + 2
            for (i in -2 - shift..ni - shift) {
                val ox = -pad + i * v1.x + j * v2.x
                for (p in cell) {
                    val cx = ox + p.dx; val cy = oy + p.dy
                    if (cx < -pad || cx > w + pad || cy < -pad || cy > h + pad) continue
                    out += Tile(p.kind, p.shape?.map { Pt(cx + it.x, cy + it.y) } ?: regular(cx, cy, p.n, a, p.normal))
                }
            }
        }
        check(step > 0)
        return out
    }

    /** Hankin's method inside one tile; returns m0, p1, m1, p2, … (closed). */
    fun hankin(corners: List<Pt>, contactDeg: Double): List<Pt> {
        val n = corners.size
        val cx = corners.sumOf { it.x } / n; val cy = corners.sumOf { it.y } / n
        val th = contactDeg * PI / 180
        fun mid(i: Int): Pt { val a = corners[i % n]; val b = corners[(i + 1) % n]; return Pt((a.x + b.x) / 2, (a.y + b.y) / 2) }
        /** Ray from [m] towards corner [v], turned by the contact angle into the tile. */
        fun ray(m: Pt, v: Pt): Pt {
            val dx = v.x - m.x; val dy = v.y - m.y; val len = hypot(dx, dy)
            val ux = dx / len; val uy = dy / len
            val c = cos(th); val s = sin(th)
            val r1 = Pt(ux * c - uy * s, ux * s + uy * c)
            val r2 = Pt(ux * c + uy * s, -ux * s + uy * c)
            val tx = cx - m.x; val ty = cy - m.y
            return if (r1.x * tx + r1.y * ty >= r2.x * tx + r2.y * ty) r1 else r2
        }
        val out = ArrayList<Pt>(2 * n)
        for (i in 0 until n) {
            val m = mid(i); val v = corners[(i + 1) % n]; val m2 = mid(i + 1)
            val ra = ray(m, v); val rb = ray(m2, v)
            // m + t·ra = m2 + s·rb
            val det = ra.x * (-rb.y) - ra.y * (-rb.x)
            val t = ((m2.x - m.x) * (-rb.y) - (m2.y - m.y) * (-rb.x)) / det
            out += m
            out += Pt(m.x + t * ra.x, m.y + t * ra.y)
        }
        return out
    }

    // ── drawing ──────────────────────────────────────────────────────────────────────────────

    /** Material treatments, after the crafts of different regions. */
    enum class Finish {
        /** Mamluk / Safavid woodwork: light inlaid stars in dark wood, raised woven straps. */
        WOOD,
        /** Carved stucco or stone: one material, relief only. */
        STUCCO,
        /** Moroccan zellige: cut glazed pieces in several colours, set in pale grout. */
        ZELLIGE,
        /** Persian glazed tile: cobalt / turquoise / white pieces, ochre or white woven bands. */
        PERSIAN_TILE,
        /** Central Asian (Samarkand, Bukhara) tilework: turquoise ground, cobalt and white stars. */
        SAMARKAND_TILE,
        /** Indian jali: a pierced stone screen, light shining through the stars. */
        JALI,
    }

    /** Everything the renderer needs to know about one finish (colours are opaque ARGB). */
    private class Look(
        val ground: Int,
        val star: Int, val small: Int, val mid: Int,
        /** Corner regions alternate between these (zellige uses several glazes). */
        val cornerA: Int, val cornerB: Int,
        val strap: Int, val strapEdge: Int, val strapWidth: Float,
        val weave: Boolean, val shine: Boolean, val shadow: Boolean,
        val moulding: Boolean, val bevelHi: Int, val bevelLo: Int,
        val gloss: Boolean, val jitter: Float, val grain: Boolean,
        /** Stars are openings showing light (jali). */
        val holes: Boolean = false,
    )

    private fun rgb(hex: Long) = hex.toInt() or 0xFF000000.toInt()

    private fun look(p: ArtPalette, finish: Finish, variant: Int): Look {
        val light = Color.luminance(p.skyTop) > 0.5f
        val amoled = p.isAmoled
        // On AMOLED themes everything sits on true black and glazes are dimmed.
        fun dim(col: Int) = if (amoled) mix(col, Color.BLACK, 0.45f) else col
        return when (finish) {
            Finish.WOOD, Finish.STUCCO -> {
                val inlay = finish == Finish.WOOD
                val ground = when {
                    amoled -> Color.BLACK
                    light -> mix(p.skyBottom, Color.WHITE, 0.1f)
                    else -> mix(p.skyBottom, Color.BLACK, 0.45f)
                }
                val star = when {
                    !inlay -> ground
                    amoled -> mix(p.accent, Color.BLACK, 0.8f)
                    light -> mix(p.accent, Color.WHITE, 0.7f)
                    else -> mix(p.accent, ground, 0.42f)
                }
                val gold = p.accent or 0xFF000000.toInt()
                val small = if (inlay) mix(star, ground, 0.3f) else ground
                Look(
                    ground, star, small, small, ground, ground,
                    gold, mix(gold, Color.BLACK, if (light) 0.5f else 0.65f), 1f,
                    weave = true, shine = true, shadow = !amoled, moulding = true,
                    bevelHi = if (amoled) withAlpha(Color.WHITE, 26) else withAlpha(Color.WHITE, if (light) 110 else 46),
                    bevelLo = if (amoled) withAlpha(Color.BLACK, 120) else withAlpha(Color.BLACK, if (light) 46 else 120),
                    gloss = false, jitter = if (amoled) 0f else 0.1f, grain = !amoled && !light,
                )
            }
            Finish.ZELLIGE -> {
                // grout, star, small star, corner A, corner B (traditional Fez glazes)
                val schemes = listOf(
                    listOf(0xF2ECDD, 0x1E7A50, 0x1B3F7A, 0xD3A23A, 0x242424),
                    listOf(0xF2ECDD, 0x1B3F7A, 0xB33A2E, 0x2E8C83, 0xF7F2E8),
                    listOf(0x1C1C1C, 0xEDE5D0, 0x1E7A50, 0xC88A2A, 0x2C4F8F),
                    listOf(0xF2ECDD, 0x5E2A3A, 0x2E8C83, 0xE3C77A, 0x1B3F7A),
                )
                val s = schemes[variant % schemes.size].map { rgb(it.toLong()) }
                val grout = if (amoled) Color.BLACK else s[0]
                Look(
                    grout, dim(s[1]), dim(s[2]), dim(mix(s[1], s[2], 0.5f)), dim(s[3]), dim(s[4]),
                    grout, grout, 0.55f,
                    weave = false, shine = false, shadow = false, moulding = false,
                    bevelHi = withAlpha(Color.WHITE, 70), bevelLo = withAlpha(Color.BLACK, 70),
                    gloss = true, jitter = 0.07f, grain = false,
                )
            }
            Finish.PERSIAN_TILE -> {
                // ground, star, small, band
                val schemes = listOf(
                    listOf(0x17357F, 0x2FA4B0, 0xF3EFE4, 0xD9A441),
                    listOf(0x0F5E6B, 0xF3EFE4, 0x1B3A8C, 0xF2D27A),
                    listOf(0xF1ECDF, 0x1B3A8C, 0x2FA4B0, 0x1B3A8C),
                )
                val s = schemes[variant % schemes.size].map { rgb(it.toLong()) }
                val ground = if (amoled) Color.BLACK else s[0]
                Look(
                    ground, dim(s[1]), dim(s[2]), dim(mix(s[1], s[2], 0.5f)), ground, ground,
                    dim(s[3]), rgb(0x1A1A1A), 0.85f,
                    weave = true, shine = true, shadow = false, moulding = false,
                    bevelHi = withAlpha(Color.WHITE, 60), bevelLo = withAlpha(Color.BLACK, 60),
                    gloss = true, jitter = 0.05f, grain = false,
                )
            }
            Finish.SAMARKAND_TILE -> {
                val schemes = listOf(
                    listOf(0x2AA3A8, 0x1B2F7A, 0xF4F0E6, 0xF4F0E6),
                    listOf(0x1B2F7A, 0x2AA3A8, 0xF4F0E6, 0xE7B94A),
                    listOf(0x3B9C9F, 0xF4F0E6, 0x16285E, 0x16285E),
                )
                val s = schemes[variant % schemes.size].map { rgb(it.toLong()) }
                val ground = if (amoled) Color.BLACK else s[0]
                Look(
                    ground, dim(s[1]), dim(s[2]), dim(mix(s[1], s[0], 0.5f)), ground, mix(ground, Color.BLACK, 0.12f),
                    dim(s[3]), mix(s[3], Color.BLACK, 0.55f), 0.7f,
                    weave = false, shine = false, shadow = false, moulding = false,
                    bevelHi = withAlpha(Color.WHITE, 55), bevelLo = withAlpha(Color.BLACK, 55),
                    gloss = true, jitter = 0.06f, grain = false,
                )
            }
            Finish.JALI -> {
                val stones = listOf(0xB8693F, 0xE6DFD2, 0xC9A27A) // red sandstone, white marble, buff sandstone
                val stone = rgb(stones[variant % stones.size].toLong()).let { if (amoled) mix(it, Color.BLACK, 0.7f) else it }
                Look(
                    stone, stone, stone, stone, stone, stone,
                    stone, mix(stone, Color.BLACK, 0.35f), 2.6f,
                    weave = false, shine = true, shadow = false, moulding = true,
                    bevelHi = withAlpha(Color.WHITE, 90), bevelLo = withAlpha(Color.BLACK, 110),
                    gloss = false, jitter = 0.05f, grain = !amoled, holes = true,
                )
            }
        }
    }

    /**
     * Draws the pattern with the given [finish]: every region between the straps is a separate
     * piece (inlay, glazed tile or pierced opening), the straps are raised (and woven where the
     * craft weaves them), lit from the top-left.
     */
    fun draw(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette, spec: Spec, finish: Finish, seed: Int) {
        val edge = (spec.scale * 1080f * u / when (spec.grid) {
            Grid.OCT_SQUARE -> (1 + sqrt(2f))
            Grid.DODECA_TRI -> (2 + sqrt(3f))
            Grid.DODECA_HEX_SQUARE -> (3 + sqrt(3f))
            Grid.HEX -> sqrt(3f)
            Grid.DECAGON_BOWTIE -> 1f / kotlin.math.tan((PI / 10).toFloat())
        }).toDouble()
        val tiles = tiles(spec.grid, edge, w.toDouble(), h.toDouble())
        val motifs = tiles.map { motif(it, spec.contact) }
        val rnd = Random(seed)
        val lk = look(p, finish, Math.floorMod(seed / 7919, 12))
        val light = Color.luminance(lk.ground) > 0.5f
        val amoled = p.isAmoled

        val bandW = ((edge * 0.12).toFloat() * lk.strapWidth).coerceIn(3f * u, 26f * u)
        val outlineW = max(1f, bandW * 0.16f)
        val halfStrap = bandW / 2 + outlineW
        val bevel = max(1.5f * u, bandW * 0.32f)

        c.drawColor(lk.ground)

        // 1) panels: one per star / kite, one per corner region (corner pieces of all tiles
        //    meeting at the same corners, merged with a union-find on corner positions)
        class Panel(val path: Path, val color: Int, val hole: Boolean, val left: Float, val top: Float, val right: Float, val bottom: Float)
        val panels = ArrayList<Panel>()
        fun panel(path: Path, base: Int, hole: Boolean) {
            val b = android.graphics.RectF(); path.computeBounds(b, true)
            val j = (rnd.nextFloat() - 0.5f) * (if (amoled && !hole && base == Color.BLACK) 0f else lk.jitter)
            val col = if (j > 0) mix(base, Color.WHITE, j) else mix(base, Color.BLACK, -j)
            panels += Panel(path, col, hole, b.left, b.top, b.right, b.bottom)
        }
        for (mo in motifs) for ((kind, poly) in mo.fills) {
            panel(Path().apply { addPoly(poly) }, when (kind) { 0 -> lk.star; 1 -> lk.small; else -> lk.mid }, lk.holes)
        }
        fun key(v: Pt) = (Math.round(v.x * 4) shl 32) xor (Math.round(v.y * 4) and 0xFFFFFFFFL)
        val parent = HashMap<Long, Long>()
        fun find(k: Long): Long { var x = k; while (parent[x] != null && parent[x] != x) x = parent[x]!!; return x }
        for (mo in motifs) for ((vs, _) in mo.cornerPieces) {
            val ks = vs.map(::key); ks.forEach { parent.putIfAbsent(it, it) }
            for (k in ks.drop(1)) { val a = find(ks[0]); val b = find(k); if (a != b) parent[b] = a }
        }
        val corners = LinkedHashMap<Long, Path>()
        for (mo in motifs) for ((vs, poly) in mo.cornerPieces) corners.getOrPut(find(key(vs[0]))) { Path() }.addPoly(poly)
        // corner regions alternate colour by the parity of their (rounded) position, so zellige
        // corner pieces of one kind get one glaze consistently across the repeat
        for ((k, path) in corners) {
            val b = android.graphics.RectF(); path.computeBounds(b, true)
            val alt = (Math.round((b.centerX() + b.centerY() * 1.7f) / (edge.toFloat() * 0.9f)) and 1) == 1
            panel(path, if (alt) lk.cornerB else lk.cornerA, lk.holes)
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val ring = stroke(0, 0f).apply { strokeJoin = Paint.Join.MITER }
        for (pn in panels) {
            if (pn.hole) {
                // an opening: light from behind the screen (the theme's sky), brighter in the middle
                val cx = (pn.left + pn.right) / 2; val cy = (pn.top + pn.bottom) / 2
                val rad = max(8f, max(pn.right - pn.left, pn.bottom - pn.top) * 0.6f)
                val glow = if (amoled) mix(p.accent, Color.BLACK, 0.6f) else mix(p.glow or 0xFF000000.toInt(), Color.WHITE, 0.55f)
                val back = if (amoled) Color.BLACK else mix(p.skyTop, p.skyBottom, cy / h)
                fillPaint.shader = android.graphics.RadialGradient(cx, cy, rad, glow, back, Shader.TileMode.CLAMP)
                c.drawPath(pn.path, fillPaint)
                fillPaint.shader = null
                // depth of the cut: the stone's inner wall shows as a dark rim
                c.save(); c.clipPath(pn.path)
                ring.shader = null; ring.color = withAlpha(Color.BLACK, 150); ring.strokeWidth = 2 * (halfStrap + bevel * 1.2f)
                c.drawPath(pn.path, ring)
                c.restore()
                continue
            }
            fillPaint.color = pn.color
            c.drawPath(pn.path, fillPaint)
            if (amoled && pn.color == Color.BLACK) continue
            c.save(); c.clipPath(pn.path)
            if (lk.moulding) {
                ring.shader = null
                ring.color = withAlpha(if (light) Color.BLACK else Color.WHITE, if (amoled) 30 else 40)
                ring.strokeWidth = 2 * (halfStrap + bevel * 2.4f); c.drawPath(pn.path, ring)
                ring.color = pn.color
                ring.strokeWidth = 2 * (halfStrap + bevel * 2.4f) - 2 * max(1f, 0.9f * u); c.drawPath(pn.path, ring)
            }
            // bevel: light on the top-left edges, shadow on the bottom-right
            ring.strokeWidth = 2 * (halfStrap + bevel)
            ring.shader = LinearGradient(pn.left, pn.top, pn.right, pn.bottom, lk.bevelHi, lk.bevelLo, Shader.TileMode.CLAMP)
            c.drawPath(pn.path, ring)
            ring.shader = null
            if (lk.gloss) {
                // glaze: a soft specular highlight towards the top-left of each piece
                val gx = pn.left + (pn.right - pn.left) * 0.32f; val gy = pn.top + (pn.bottom - pn.top) * 0.3f
                val gr = max(6f, (pn.right - pn.left + pn.bottom - pn.top) * 0.3f)
                fillPaint.shader = android.graphics.RadialGradient(gx, gy, gr, withAlpha(Color.WHITE, if (amoled) 30 else 70), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                c.drawRect(pn.left, pn.top, pn.right, pn.bottom, fillPaint)
                fillPaint.shader = null
            }
            c.restore()
        }

        // 2) straps
        val straps = Path()
        motifs.forEach { mo -> mo.rings.forEach { straps.addPoly(it) } }
        if (lk.shadow) c.drawPath(straps, stroke(withAlpha(Color.BLACK, if (light) 60 else 140), bandW + outlineW * 4).apply {
            maskFilter = BlurMaskFilter(bandW * 0.5f, BlurMaskFilter.Blur.NORMAL)
        })
        val bandShader = LinearGradient(0f, 0f, w, h, mix(lk.strap, Color.WHITE, 0.1f), mix(lk.strap, Color.BLACK, 0.15f), Shader.TileMode.CLAMP)
        val outlinePaint = stroke(lk.strapEdge, bandW + outlineW * 2)
        val bandPaint = stroke(lk.strap, bandW).apply { shader = bandShader }
        val shinePaint = stroke(withAlpha(mix(lk.strap, Color.WHITE, 0.55f), 130), max(1f, bandW * 0.2f))
        val shadeOffset = bandW * 0.18f
        fun strap(path: Path, cap: Paint.Cap) {
            outlinePaint.strokeCap = cap; bandPaint.strokeCap = cap; shinePaint.strokeCap = cap
            if (lk.strapEdge != lk.strap) c.drawPath(path, outlinePaint)
            c.drawPath(path, bandPaint)
            if (lk.shine) { c.save(); c.translate(-shadeOffset, -shadeOffset); c.drawPath(path, shinePaint); c.restore() }
        }
        strap(straps, Paint.Cap.ROUND)

        // 3) weaving: at each crossing the strap heading to the tile's next corner goes over
        if (lk.weave) {
            val overs = Path(); val gaps = Path()
            val seen = HashSet<Long>()
            for (mo in motifs) for (cr in mo.crossings) {
                val m = cr.m
                if (!seen.add(key(m))) continue
                val q = cr.over; val r = cr.under
                val dx = q.x - m.x; val dy = q.y - m.y; val len = hypot(dx, dy)
                val ex = r.x - m.x; val ey = r.y - m.y; val len2 = hypot(ex, ey)
                if (len < 1e-6 || len2 < 1e-6) continue
                val sinA = abs((dx * ey - dy * ex) / (len * len2)).coerceAtLeast(0.2)
                val cover = halfStrap / sinA
                val reach = min(cover + outlineW * 3, len * 0.48)
                val gap = min(cover + outlineW * 1.5, reach)
                val ux = dx / len; val uy = dy / len
                overs.moveTo((m.x - ux * reach).toFloat(), (m.y - uy * reach).toFloat()); overs.lineTo((m.x + ux * reach).toFloat(), (m.y + uy * reach).toFloat())
                gaps.moveTo((m.x - ux * gap).toFloat(), (m.y - uy * gap).toFloat()); gaps.lineTo((m.x + ux * gap).toFloat(), (m.y + uy * gap).toFloat())
            }
            c.drawPath(gaps, stroke(lk.strapEdge, bandW + outlineW * 6).apply { strokeCap = Paint.Cap.BUTT })
            strap(overs, Paint.Cap.BUTT)
        }

        // 4) gentle overall light, like a photographed surface
        if (!amoled) c.drawRect(0f, 0f, w, h, Paint().apply {
            shader = LinearGradient(0f, 0f, w * 0.6f, h, withAlpha(Color.WHITE, 18), withAlpha(Color.BLACK, 46), Shader.TileMode.CLAMP)
        })
        if (lk.grain) grain(c, w, h, u, seed, if (light) Color.BLACK else Color.WHITE)
    }

    private fun Path.addPoly(pts: List<Pt>) {
        moveTo(pts[0].x.toFloat(), pts[0].y.toFloat())
        for (k in 1 until pts.size) lineTo(pts[k].x.toFloat(), pts[k].y.toFloat())
        close()
    }

    /** Faint wood / stone grain: long, gently wavy strands of slightly varying tone. */
    private fun grain(c: Canvas, w: Float, h: Float, u: Float, seed: Int, tone: Int) {
        val rnd = Random(seed)
        val paint = stroke(tone, 1.2f * u)
        var y = 0f
        while (y < h) {
            paint.color = withAlpha(tone, 4 + rnd.nextInt(9))
            paint.strokeWidth = (0.8f + rnd.nextFloat() * 2.2f) * u
            val path = Path().apply {
                moveTo(-10f, y)
                var x = -10f
                val amp = (2f + rnd.nextFloat() * 6f) * u
                val ph = rnd.nextFloat() * 6.28f
                while (x < w + 10f) { x += 24f * u; lineTo(x, y + amp * sin(x / (90f * u) + ph)) }
            }
            c.drawPath(path, paint)
            y += (3f + rnd.nextFloat() * 5f) * u
        }
    }

    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = width; this.color = color
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }

    private fun withAlpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(sh: Int) = (((a shr sh) and 0xFF) * (1 - t) + ((b shr sh) and 0xFF) * t).toInt().coerceIn(0, 255)
        return Color.argb(255, ch(16), ch(8), ch(0))
    }
}
