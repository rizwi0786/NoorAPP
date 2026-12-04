package app.noor.platform.wallpaper

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import app.noor.domain.model.PatternKind
import app.noor.domain.model.Wallpaper
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Draws NOOR's original Islamic-geometry artwork onto any [Canvas] (thumbnail, preview or
 * full-resolution wallpaper). Pure function of (wallpaper, size) — deterministic per seed.
 *
 * Composition rule: the upper ~40% (where the system clock sits) is kept calm via a
 * density mask, per 04 §1 "avoid placing text over visually busy wallpaper areas".
 */
object PatternRenderer {

    fun draw(canvas: Canvas, width: Float, height: Float, wallpaper: Wallpaper) {
        if (wallpaper.pattern == PatternKind.PHOTO) {
            PhotoWallpapers.draw(canvas, width, height, wallpaper); return
        }
        val p = WallpaperCatalog.palette(wallpaper)
        val u = min(width, height) / 1080f // design unit
        val rnd = Random(wallpaper.seed)

        drawSky(canvas, width, height, p)

        when (wallpaper.pattern) {
            PatternKind.STAR_8 -> masked(canvas, width, height, 0.18f) { star8Tiling(it, width, height, u, p) }
            PatternKind.STAR_6_HEX -> masked(canvas, width, height, 0.2f) { hexStarTiling(it, width, height, u, p) }
            PatternKind.GIRIH_10 -> masked(canvas, width, height, 0.2f) { girihRosettes(it, width, height, u, p) }
            PatternKind.ARABESQUE_LATTICE -> masked(canvas, width, height, 0.15f) { circleLattice(it, width, height, u, p) }
            PatternKind.MASHRABIYA -> mashrabiya(canvas, width, height, u, p)
            PatternKind.ARCH_COLONNADE -> colonnade(canvas, width, height, u, p, rnd)
            PatternKind.MIHRAB -> mihrab(canvas, width, height, u, p)
            PatternKind.CRESCENT_SKY -> crescentSky(canvas, width, height, u, p, rnd)
            PatternKind.DOME_SILHOUETTE -> domes(canvas, width, height, u, p, rnd)
            PatternKind.LANTERNS -> lanterns(canvas, width, height, u, p, rnd)
            PatternKind.MINIMAL_RING -> rings(canvas, width, height, u, p)
            PatternKind.GRADIENT_VEIL -> veil(canvas, width, height, u, p, rnd)
            PatternKind.CAIRO_STAR_8, PatternKind.ROSETTE_12, PatternKind.MEDALLION_12, PatternKind.HEXAGRAM_WEAVE, PatternKind.DECAGON_GIRIH,
            PatternKind.ZELLIGE_STAR, PatternKind.PERSIAN_TILE, PatternKind.SAMARKAND_TILE, PatternKind.JALI_SCREEN, PatternKind.ARDABIL_WOOD ->
                masked(canvas, width, height, 0.5f) {
                    StarPatterns.draw(it, width, height, u, p, starSpec(wallpaper.pattern), finish(wallpaper), seed = wallpaper.seed)
                }
            PatternKind.PHOTO -> Unit
        }
        vignette(canvas, width, height, p)
    }

    /** Material for a star-pattern wallpaper: regional kinds have their own craft, the others alternate wood / stucco. */
    internal fun finish(w: Wallpaper): StarPatterns.Finish = when (w.pattern) {
        PatternKind.ZELLIGE_STAR -> StarPatterns.Finish.ZELLIGE
        PatternKind.PERSIAN_TILE -> StarPatterns.Finish.PERSIAN_TILE
        PatternKind.SAMARKAND_TILE -> StarPatterns.Finish.SAMARKAND_TILE
        PatternKind.JALI_SCREEN -> StarPatterns.Finish.JALI
        PatternKind.ARDABIL_WOOD -> StarPatterns.Finish.WOOD
        else -> if ((w.seed / 7919) % 2 == 1) StarPatterns.Finish.WOOD else StarPatterns.Finish.STUCCO
    }

    internal fun starSpec(kind: PatternKind): StarPatterns.Spec = when (kind) {
        PatternKind.ROSETTE_12 -> StarPatterns.Spec(StarPatterns.Grid.DODECA_TRI, 72.0, 0.44f)
        PatternKind.MEDALLION_12 -> StarPatterns.Spec(StarPatterns.Grid.DODECA_HEX_SQUARE, 60.0, 0.52f)
        PatternKind.HEXAGRAM_WEAVE -> StarPatterns.Spec(StarPatterns.Grid.HEX, 60.0, 0.21f)
        PatternKind.DECAGON_GIRIH -> StarPatterns.Spec(StarPatterns.Grid.DECAGON_BOWTIE, 54.0, 0.34f)
        PatternKind.ZELLIGE_STAR -> StarPatterns.Spec(StarPatterns.Grid.OCT_SQUARE, 67.5, 0.24f)
        PatternKind.PERSIAN_TILE -> StarPatterns.Spec(StarPatterns.Grid.DECAGON_BOWTIE, 54.0, 0.28f)
        PatternKind.SAMARKAND_TILE -> StarPatterns.Spec(StarPatterns.Grid.DODECA_HEX_SQUARE, 60.0, 0.42f)
        PatternKind.JALI_SCREEN -> StarPatterns.Spec(StarPatterns.Grid.HEX, 60.0, 0.17f)
        PatternKind.ARDABIL_WOOD -> StarPatterns.Spec(StarPatterns.Grid.HEX, 74.0, 0.22f)
        else -> StarPatterns.Spec(StarPatterns.Grid.OCT_SQUARE, 70.0, 0.32f)
    }

    // --- shared ------------------------------------------------------------------------

    private fun stroke(color: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = w; this.color = color; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }

    private fun withAlpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun drawSky(c: Canvas, w: Float, h: Float, p: ArtPalette) {
        c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, 0f, h, p.skyTop, p.skyBottom, Shader.TileMode.CLAMP) })
        if (!p.isAmoled) {
            c.drawRect(0f, 0f, w, h, Paint().apply {
                shader = RadialGradient(w * 0.5f, h * 0.42f, max(w, h) * 0.6f, p.glow, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            })
        }
    }

    private fun vignette(c: Canvas, w: Float, h: Float, p: ArtPalette) {
        val light = Color.luminance(p.skyTop) > 0.5f
        val edge = if (light) 0x22000000 else 0x88000000.toInt()
        c.drawRect(0f, 0f, w, h, Paint().apply {
            shader = RadialGradient(w / 2, h / 2, max(w, h) * 0.75f, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, edge), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        })
    }

    /** Draws [block] into a layer and fades it toward the top so the clock area stays calm. */
    private inline fun masked(c: Canvas, w: Float, h: Float, topAlpha: Float, block: (Canvas) -> Unit) {
        val layer = c.saveLayer(0f, 0f, w, h, null)
        block(c)
        val mask = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(withAlpha(Color.BLACK, (255 * topAlpha).toInt()), withAlpha(Color.BLACK, (255 * topAlpha).toInt()), Color.BLACK),
                floatArrayOf(0f, 0.32f, 0.85f), Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, w, h, mask)
        c.restoreToCount(layer)
    }

    private fun starPath(cx: Float, cy: Float, points: Int, outer: Float, inner: Float, rotation: Double = -PI / 2): Path {
        val path = Path()
        val n = points * 2
        for (k in 0 until n) {
            val r = if (k % 2 == 0) outer else inner
            val a = rotation + k * PI / points
            val x = cx + (r * cos(a)).toFloat()
            val y = cy + (r * sin(a)).toFloat()
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun polygon(cx: Float, cy: Float, sides: Int, r: Float, rotation: Double = 0.0): Path {
        val path = Path()
        for (k in 0 until sides) {
            val a = rotation + k * 2 * PI / sides
            val x = cx + (r * cos(a)).toFloat(); val y = cy + (r * sin(a)).toFloat()
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    /** Rub el Hizb style eight-pointed star made of two overlapping squares. */
    private fun rubElHizb(c: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        c.drawPath(polygon(cx, cy, 4, r, PI / 4), paint)
        c.drawPath(polygon(cx, cy, 4, r, 0.0), paint)
    }

    private fun pointedArch(left: Float, right: Float, springY: Float, apexY: Float, bottomY: Float): Path {
        val cx = (left + right) / 2
        val rise = springY - apexY
        return Path().apply {
            moveTo(left, bottomY)
            lineTo(left, springY)
            cubicTo(left, springY - rise * 0.62f, cx - (cx - left) * 0.42f, apexY + rise * 0.16f, cx, apexY)
            cubicTo(cx + (right - cx) * 0.42f, apexY + rise * 0.16f, right, springY - rise * 0.62f, right, springY)
            lineTo(right, bottomY)
            close()
        }
    }

    private fun starField(c: Canvas, w: Float, h: Float, u: Float, rnd: Random, count: Int, maxY: Float, color: Int) {
        val paint = fill(color)
        repeat(count) {
            val x = rnd.nextFloat() * w
            val y = rnd.nextFloat() * maxY
            val r = (0.8f + rnd.nextFloat() * 2.4f) * u
            paint.color = withAlpha(color, 60 + rnd.nextInt(170))
            c.drawCircle(x, y, r, paint)
        }
    }

    private fun crescent(c: Canvas, cx: Float, cy: Float, r: Float, color: Int, glow: Int) {
        c.drawCircle(cx, cy, r * 3.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, r * 3.2f, withAlpha(glow, 110), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        })
        val outer = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        val inner = Path().apply { addCircle(cx + r * 0.42f, cy - r * 0.18f, r * 0.86f, Path.Direction.CW) }
        outer.op(inner, Path.Op.DIFFERENCE)
        c.drawPath(outer, fill(color))
    }

    // --- patterns ----------------------------------------------------------------------

    private fun star8Tiling(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette) {
        val cell = 180f * u
        val line = stroke(p.line, 2.2f * u)
        val accent = stroke(withAlpha(p.accent, 150), 2.6f * u)
        var y = -cell
        var row = 0
        while (y < h + cell) {
            var x = -cell
            while (x < w + cell) {
                rubElHizb(c, x, y, cell * 0.42f, if ((row) % 3 == 0) accent else line)
                c.drawPath(polygon(x, y, 8, cell * 0.2f, PI / 8), line)
                // small diamond at the cell corner joins neighbours into a continuous lattice
                c.drawPath(polygon(x + cell / 2, y + cell / 2, 4, cell * 0.2f, 0.0), line)
                x += cell
            }
            y += cell; row++
        }
    }

    private fun hexStarTiling(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette) {
        val s = 110f * u
        val rowH = sqrt(3f) * s
        val line = stroke(p.line, 2f * u)
        val accent = stroke(withAlpha(p.accent, 170), 2.4f * u)
        var col = 0
        var x = -s
        while (x < w + s) {
            var y = if (col % 2 == 0) -rowH else -rowH / 2
            while (y < h + rowH) {
                c.drawPath(polygon(x, y, 6, s, 0.0), line)
                c.drawPath(starPath(x, y, 6, s * 0.72f, s * 0.42f, -PI / 2), accent)
                y += rowH
            }
            x += 1.5f * s; col++
        }
    }

    private fun girihRosettes(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette) {
        val gap = 270f * u
        val line = stroke(p.line, 2f * u)
        val accent = stroke(withAlpha(p.accent, 190), 2.6f * u)
        var row = 0
        var y = -gap / 2
        while (y < h + gap) {
            var x = if (row % 2 == 0) 0f else gap / 2
            while (x < w + gap) {
                val r = gap * 0.46f
                c.drawPath(starPath(x, y, 10, r, r * 0.62f), accent)
                c.drawPath(polygon(x, y, 10, r * 0.42f, PI / 10), line)
                for (k in 0 until 10) {
                    val a = -PI / 2 + k * PI / 5
                    c.drawLine(
                        x + (r * 0.42f * cos(a)).toFloat(), y + (r * 0.42f * sin(a)).toFloat(),
                        x + (r * cos(a)).toFloat(), y + (r * sin(a)).toFloat(), line,
                    )
                }
                x += gap
            }
            y += gap * 0.866f; row++
        }
    }

    private fun circleLattice(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette) {
        val r = 120f * u
        val line = stroke(p.line, 1.8f * u)
        val dot = fill(withAlpha(p.accent, 200))
        val rowH = r * sqrt(3f) / 2f
        var row = 0
        var y = -r
        while (y < h + r) {
            var x = if (row % 2 == 0) 0f else r / 2f
            while (x < w + r) {
                c.drawCircle(x, y, r, line)
                c.drawCircle(x, y, 3.2f * u, dot)
                x += r
            }
            y += rowH; row++
        }
    }

    private fun mashrabiya(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette) {
        val cell = 64f * u
        val layer = c.saveLayer(0f, 0f, w, h, null)
        c.drawRect(0f, 0f, w, h, fill(withAlpha(p.skyTop, 235)))
        val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        var y = 0f
        while (y < h + cell) {
            var x = 0f
            while (x < w + cell) {
                c.drawPath(starPath(x, y, 4, cell * 0.42f, cell * 0.17f, -PI / 2), hole)
                x += cell
            }
            y += cell
        }
        // Arch window opening.
        val arch = pointedArch(w * 0.2f, w * 0.8f, h * 0.5f, h * 0.3f, h * 0.9f)
        c.drawPath(arch, hole)
        c.restoreToCount(layer)
        c.drawPath(arch, stroke(p.accent, 4f * u))
        c.drawPath(pointedArch(w * 0.17f, w * 0.83f, h * 0.5f, h * 0.27f, h * 0.9f), stroke(withAlpha(p.accent, 120), 2f * u))
        rubElHizb(c, w / 2, h * 0.64f, 60f * u, stroke(withAlpha(p.accent, 200), 3f * u))
    }

    private fun colonnade(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette, rnd: Random) {
        starField(c, w, h, u, rnd, 70, h * 0.45f, p.accent)
        val base = h * 0.94f
        val n = 3
        val colW = w * 0.06f
        val span = (w - colW * (n + 1)) / n
        val wall = fill(withAlpha(darken(p.skyBottom, 0.55f), 245))
        val wallPath = Path().apply { addRect(0f, h * 0.52f, w, h, Path.Direction.CW) }
        val openings = Path()
        for (i in 0 until n) {
            val left = colW + i * (span + colW)
            openings.addPath(pointedArch(left, left + span, h * 0.7f, h * 0.56f, base))
        }
        wallPath.op(openings, Path.Op.DIFFERENCE)
        c.drawPath(wallPath, wall)
        val trim = stroke(withAlpha(p.accent, 200), 3f * u)
        for (i in 0 until n) {
            val left = colW + i * (span + colW)
            c.drawPath(pointedArch(left, left + span, h * 0.7f, h * 0.56f, base), trim)
            rubElHizb(c, left + span / 2, h * 0.63f, 16f * u, stroke(withAlpha(p.accent, 160), 2f * u))
        }
        c.drawLine(0f, base, w, base, stroke(withAlpha(p.accent, 120), 2f * u))
        // Frieze band
        val band = stroke(withAlpha(p.line, 200), 1.6f * u)
        var x = 0f
        while (x < w) { c.drawPath(polygon(x, h * 0.535f, 4, 12f * u), band); x += 34f * u }
    }

    private fun mihrab(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette) {
        val arch = pointedArch(w * 0.16f, w * 0.84f, h * 0.5f, h * 0.24f, h * 0.92f)
        c.save()
        c.clipPath(arch)
        c.drawRect(0f, 0f, w, h, Paint().apply {
            shader = LinearGradient(0f, h * 0.24f, 0f, h * 0.92f, withAlpha(p.glow, 60), withAlpha(p.accent, 40), Shader.TileMode.CLAMP)
        })
        masked(c, w, h, 0.25f) { star8Tiling(it, w, h, u * 0.7f, p) }
        c.restore()
        c.drawPath(arch, stroke(p.accent, 5f * u))
        c.drawPath(pointedArch(w * 0.12f, w * 0.88f, h * 0.5f, h * 0.205f, h * 0.92f), stroke(withAlpha(p.accent, 140), 2.4f * u))
        // Lantern hanging from the apex
        val ly = h * 0.42f
        c.drawLine(w / 2, h * 0.245f, w / 2, ly - 40f * u, stroke(withAlpha(p.accent, 180), 2f * u))
        lantern(c, w / 2, ly, 34f * u, p)
        c.drawLine(w * 0.1f, h * 0.92f, w * 0.9f, h * 0.92f, stroke(withAlpha(p.accent, 160), 3f * u))
    }

    private fun lantern(c: Canvas, cx: Float, cy: Float, s: Float, p: ArtPalette) {
        c.drawCircle(cx, cy, s * 3.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, s * 3.5f, withAlpha(p.accent, 120), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        })
        val body = Path().apply {
            moveTo(cx - s * 0.5f, cy - s * 1.2f)
            lineTo(cx + s * 0.5f, cy - s * 1.2f)
            lineTo(cx + s, cy - s * 0.2f)
            lineTo(cx + s * 0.7f, cy + s * 1.1f)
            lineTo(cx - s * 0.7f, cy + s * 1.1f)
            lineTo(cx - s, cy - s * 0.2f)
            close()
        }
        c.drawPath(body, fill(withAlpha(p.accent, 70)))
        c.drawPath(body, stroke(p.accent, s * 0.09f))
        c.drawLine(cx, cy - s * 1.2f, cx, cy + s * 1.1f, stroke(withAlpha(p.accent, 160), s * 0.06f))
        val cap = Path().apply { moveTo(cx - s * 0.6f, cy - s * 1.2f); lineTo(cx, cy - s * 1.9f); lineTo(cx + s * 0.6f, cy - s * 1.2f); close() }
        c.drawPath(cap, fill(p.accent))
        c.drawCircle(cx, cy + s * 1.35f, s * 0.18f, fill(p.accent))
    }

    private fun crescentSky(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette, rnd: Random) {
        starField(c, w, h, u, rnd, 160, h * 0.85f, p.accent)
        crescent(c, w * 0.72f, h * 0.2f, 70f * u, p.accent, p.glow)
        val dune = Path().apply {
            moveTo(0f, h * 0.86f)
            cubicTo(w * 0.3f, h * 0.8f, w * 0.55f, h * 0.9f, w, h * 0.82f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        c.drawPath(dune, fill(withAlpha(darken(p.skyBottom, 0.5f), 230)))
        val dune2 = Path().apply {
            moveTo(0f, h * 0.92f)
            cubicTo(w * 0.35f, h * 0.88f, w * 0.7f, h * 0.96f, w, h * 0.9f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        c.drawPath(dune2, fill(withAlpha(darken(p.skyBottom, 0.3f), 240)))
    }

    private fun domes(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette, rnd: Random) {
        starField(c, w, h, u, rnd, 110, h * 0.6f, p.accent)
        crescent(c, w * 0.22f, h * 0.17f, 46f * u, p.accent, p.glow)
        val ground = h * 0.86f
        val sil = Path()
        fun dome(cx: Float, baseY: Float, r: Float) {
            sil.addRect(cx - r, baseY, cx + r, ground, Path.Direction.CW)
            val d = Path().apply {
                moveTo(cx - r, baseY)
                cubicTo(cx - r * 1.15f, baseY - r * 0.9f, cx - r * 0.2f, baseY - r * 1.2f, cx, baseY - r * 1.75f)
                cubicTo(cx + r * 0.2f, baseY - r * 1.2f, cx + r * 1.15f, baseY - r * 0.9f, cx + r, baseY)
                close()
            }
            sil.addPath(d)
            sil.addRect(cx - r * 0.03f, baseY - r * 2.05f, cx + r * 0.03f, baseY - r * 1.7f, Path.Direction.CW)
        }
        fun minaret(cx: Float, topY: Float, wd: Float) {
            sil.addRect(cx - wd / 2, topY, cx + wd / 2, ground, Path.Direction.CW)
            sil.addRect(cx - wd * 0.8f, topY + (ground - topY) * 0.25f, cx + wd * 0.8f, topY + (ground - topY) * 0.25f + wd * 0.35f, Path.Direction.CW)
            sil.addPath(Path().apply { moveTo(cx - wd / 2, topY); lineTo(cx, topY - wd * 2.2f); lineTo(cx + wd / 2, topY); close() })
        }
        dome(w * 0.5f, h * 0.7f, w * 0.17f)
        dome(w * 0.25f, h * 0.76f, w * 0.08f)
        dome(w * 0.75f, h * 0.76f, w * 0.08f)
        minaret(w * 0.09f, h * 0.5f, w * 0.035f)
        minaret(w * 0.91f, h * 0.5f, w * 0.035f)
        sil.addRect(0f, ground, w, h, Path.Direction.CW)
        sil.addRect(w * 0.12f, h * 0.79f, w * 0.88f, ground, Path.Direction.CW)
        c.drawPath(sil, fill(darken(p.skyTop, 0.35f)))
        // Gold finial crescents
        c.drawCircle(w * 0.5f, h * 0.7f - w * 0.17f * 2.1f, 6f * u, fill(p.accent))
        val windowPaint = fill(withAlpha(p.accent, 150))
        for (i in 0 until 5) {
            val x = w * (0.34f + i * 0.08f)
            c.drawPath(pointedArch(x - 10f * u, x + 10f * u, h * 0.82f, h * 0.8f, h * 0.85f), windowPaint)
        }
    }

    private fun lanterns(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette, rnd: Random) {
        starField(c, w, h, u, rnd, 60, h, p.accent)
        val xs = floatArrayOf(0.11f, 0.26f, 0.74f, 0.89f)
        for (fx in xs) {
            val x = w * fx
            val len = h * (0.12f + rnd.nextFloat() * 0.22f)
            c.drawLine(x, 0f, x, len, stroke(withAlpha(p.accent, 150), 1.6f * u))
            lantern(c, x, len + 40f * u, (26f + rnd.nextFloat() * 14f) * u, p)
        }
        masked(c, w, h, 0f) {
            val layerTop = h * 0.7f
            val line = stroke(withAlpha(p.line, 180), 2f * u)
            var x = 0f
            while (x < w + 120f * u) { rubElHizb(it, x, layerTop + 160f * u, 52f * u, line); x += 120f * u }
        }
    }

    private fun rings(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette) {
        val cx = w / 2; val cy = h * 0.66f
        for (i in 1..14) {
            c.drawCircle(cx, cy, i * 46f * u, stroke(withAlpha(p.line, (200 - i * 12)), 1.4f * u))
        }
        rubElHizb(c, cx, cy, 44f * u, stroke(p.accent, 3f * u))
        c.drawCircle(cx, cy, 10f * u, fill(p.accent))
    }

    private fun veil(c: Canvas, w: Float, h: Float, u: Float, p: ArtPalette, rnd: Random) {
        repeat(4) { i ->
            val cx = w * (0.15f + rnd.nextFloat() * 0.7f)
            val cy = h * (0.35f + rnd.nextFloat() * 0.6f)
            val r = max(w, h) * (0.35f + rnd.nextFloat() * 0.25f)
            val color = if (i % 2 == 0) p.glow else withAlpha(p.accent, 50)
            c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(cx, cy, r, color, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            })
        }
        val big = 420f * u
        c.drawPath(starPath(w * 0.86f, h * 0.88f, 8, big, big * 0.62f), stroke(withAlpha(p.accent, 110), 2.4f * u))
        c.drawPath(starPath(w * 0.86f, h * 0.88f, 8, big * 0.7f, big * 0.44f), stroke(withAlpha(p.line, 150), 1.6f * u))
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt(); val g = (Color.green(color) * factor).toInt(); val b = (Color.blue(color) * factor).toInt()
        return Color.argb(255, r, g, b)
    }
}
