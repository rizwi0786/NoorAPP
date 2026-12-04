package app.noor.platform.wallpaper

import app.noor.domain.model.PatternKind
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperCategory

/** Colour palette for procedurally drawn artwork (ARGB ints). */
data class ArtPalette(
    val key: String,
    val skyTop: Int,
    val skyBottom: Int,
    val line: Int,
    val accent: Int,
    val glow: Int,
    val isAmoled: Boolean = false,
)

/**
 * The NOOR wallpaper catalogue: 120 original designs, generated deterministically on device
 * from (pattern, palette, seed). No third-party imagery → no licensing exposure, zero download,
 * and crisp output at any device resolution.
 */
object WallpaperCatalog {

    val palettes: List<ArtPalette> = listOf(
        ArtPalette("emerald_night", 0xFF04201A.toInt(), 0xFF0A3B30.toInt(), 0x66D9B65C, 0xFFD9B65C.toInt(), 0x3340C79A),
        ArtPalette("midnight_gold", 0xFF070B1A.toInt(), 0xFF141B3A.toInt(), 0x59E3C27A, 0xFFE8C77E.toInt(), 0x334F6BD8),
        ArtPalette("desert_dawn", 0xFF3B1F2B.toInt(), 0xFFC9825B.toInt(), 0x55FFE3C2, 0xFFFFE0B0.toInt(), 0x44FFB27A),
        ArtPalette("ivory_sand", 0xFFF6EFE2.toInt(), 0xFFE7D7BD.toInt(), 0x552E5B4E, 0xFF1F6B57.toInt(), 0x22B08A3E),
        ArtPalette("sapphire", 0xFF061A33.toInt(), 0xFF0F3D6E.toInt(), 0x5598C8FF, 0xFFBFE0FF.toInt(), 0x334AA3FF),
        ArtPalette("rose_madinah", 0xFF2A1220.toInt(), 0xFF5C2A43.toInt(), 0x55F3C6D3, 0xFFF7D9B0.toInt(), 0x33FF8FB1),
        ArtPalette("amoled_gold", 0xFF000000.toInt(), 0xFF000000.toInt(), 0x66C9A24E, 0xFFD8B25E.toInt(), 0x22C9A24E, isAmoled = true),
        ArtPalette("amoled_emerald", 0xFF000000.toInt(), 0xFF000000.toInt(), 0x6631B58A, 0xFF4FD1A5.toInt(), 0x2231B58A, isAmoled = true),
        ArtPalette("teal_mist", 0xFF0D2B2E.toInt(), 0xFF2F6B6A.toInt(), 0x55CDEDE6, 0xFFF1E3B8.toInt(), 0x3367D3C2),
        ArtPalette("plum_dusk", 0xFF160F2E.toInt(), 0xFF3D2466.toInt(), 0x55C8B6FF, 0xFFF0D59A.toInt(), 0x33A07CFF),
        ArtPalette("olive_garden", 0xFF1B2412.toInt(), 0xFF3E5A2A.toInt(), 0x55E6E1B0, 0xFFF3E3A1.toInt(), 0x339BC46B),
        ArtPalette("amoled_silver", 0xFF000000.toInt(), 0xFF000000.toInt(), 0x55B9C2CF, 0xFFE3E8EF.toInt(), 0x22B9C2CF, isAmoled = true),
    )

    private fun categoryFor(pattern: PatternKind, palette: ArtPalette): WallpaperCategory = when {
        palette.isAmoled -> WallpaperCategory.AMOLED
        pattern in setOf(PatternKind.ARCH_COLONNADE, PatternKind.MIHRAB, PatternKind.MASHRABIYA) -> WallpaperCategory.ARCHES
        pattern in setOf(PatternKind.CRESCENT_SKY, PatternKind.DOME_SILHOUETTE, PatternKind.LANTERNS) -> WallpaperCategory.NIGHT
        pattern in setOf(PatternKind.MINIMAL_RING, PatternKind.GRADIENT_VEIL) -> WallpaperCategory.MINIMAL
        pattern == PatternKind.ARABESQUE_LATTICE -> WallpaperCategory.GARDEN
        else -> WallpaperCategory.GEOMETRIC
    }

    /** The first 12 patterns (WP-001…WP-120). Fixed list: ids must stay stable across releases. */
    private val classic = listOf(
        PatternKind.STAR_8, PatternKind.STAR_6_HEX, PatternKind.GIRIH_10, PatternKind.ARABESQUE_LATTICE,
        PatternKind.MASHRABIYA, PatternKind.ARCH_COLONNADE, PatternKind.MIHRAB, PatternKind.CRESCENT_SKY,
        PatternKind.DOME_SILHOUETTE, PatternKind.LANTERNS, PatternKind.MINIMAL_RING, PatternKind.GRADIENT_VEIL,
    )

    /** Interlaced star patterns added later (WP-121…). New patterns are appended, never inserted. */
    private val starPatterns = listOf(PatternKind.CAIRO_STAR_8, PatternKind.ROSETTE_12, PatternKind.MEDALLION_12, PatternKind.HEXAGRAM_WEAVE)

    /** Ten-fold girih (WP-161…WP-170). */
    private val tenFold = listOf(PatternKind.DECAGON_GIRIH)

    /** Regional crafts (WP-171…WP-220). */
    private val regional = listOf(PatternKind.ZELLIGE_STAR, PatternKind.PERSIAN_TILE, PatternKind.SAMARKAND_TILE, PatternKind.JALI_SCREEN, PatternKind.ARDABIL_WOOD)

    /** 12 patterns × 10 palette pairings = 120 wallpapers, then 4 star patterns × 10 = 40 more. */
    val all: List<Wallpaper> = buildList {
        var n = 0
        for ((patterns, rounds) in listOf(classic to 10, starPatterns to 10, tenFold to 10, regional to 10)) for (round in 0 until rounds) {
            for ((pi, pattern) in patterns.withIndex()) {
                val paletteIndex = (pi * 5 + round * 7) % palettes.size
                val palette = palettes[paletteIndex]
                n++
                add(
                    Wallpaper(
                        id = "WP-%03d".format(n),
                        title = "${palette.key}/${pattern.name}",
                        category = categoryFor(pattern, palette),
                        pattern = pattern,
                        paletteIndex = paletteIndex,
                        seed = n * 7919,
                        isAmoled = palette.isAmoled,
                    ),
                )
            }
        }
    }

    private val byId = all.associateBy { it.id }
    fun byId(id: String): Wallpaper? = byId[id] ?: PhotoWallpapers.byId(id)
    fun palette(w: Wallpaper): ArtPalette = palettes[w.paletteIndex % palettes.size]
}
