package app.noor.domain.model

enum class WallpaperDestination {
    LOCK, HOME, BOTH;

    /** The independent destinations this action touches. BOTH is a one-time action over LOCK and HOME. */
    val targets: Set<WallpaperDestination>
        get() = when (this) {
            LOCK -> setOf(LOCK)
            HOME -> setOf(HOME)
            BOTH -> setOf(LOCK, HOME)
        }
}

enum class WallpaperCategory { PHOTOS, GEOMETRIC, ARCHES, NIGHT, MINIMAL, AMOLED, GARDEN }

/** Pattern families drawn by the on-device renderer. */
enum class PatternKind {
    STAR_8, STAR_6_HEX, GIRIH_10, ARABESQUE_LATTICE, MASHRABIYA, ARCH_COLONNADE,
    MIHRAB, CRESCENT_SKY, DOME_SILHOUETTE, LANTERNS, MINIMAL_RING, GRADIENT_VEIL,
    /** Classical interlaced star patterns (Hankin construction on polygon grids), Cairo style. */
    CAIRO_STAR_8, ROSETTE_12, MEDALLION_12, HEXAGRAM_WEAVE,
    /** Ten-fold girih (decagons + bow-ties, 54° lines), as in the Topkapi-scroll / Persian tradition. */
    DECAGON_GIRIH,
    /** Regional crafts: Moroccan zellige, Persian girih tile, Samarkand tilework, Hyderabad jali, Ardabil woodwork. */
    ZELLIGE_STAR, PERSIAN_TILE, SAMARKAND_TILE, JALI_SCREEN, ARDABIL_WOOD,
    /** A user-chosen photo (not part of the generated catalogue). */
    PHOTO,
}

/**
 * A NOOR wallpaper. All bundled wallpapers are original, procedurally drawn artwork
 * (no third-party images), so licence = "NOOR original artwork".
 */
data class Wallpaper(
    val id: String,
    val title: String,
    val category: WallpaperCategory,
    val pattern: PatternKind,
    val paletteIndex: Int,
    val seed: Int,
    val isAmoled: Boolean,
    val licenseName: String = "NOOR original artwork",
    val attribution: String = "Designed for NOOR — generated on device",
    val reviewStatus: ReviewStatus = ReviewStatus.VERIFIED,
)

/** WITH_REMINDER: a new wallpaper each time the reminder changes (whatever triggered it). */
enum class WallpaperRotationMode { MANUAL, ON_UNLOCK, INTERVAL, WITH_REMINDER }

data class DestinationPreference(
    val destination: WallpaperDestination, // LOCK or HOME only
    val selectedWallpaperId: String?,
    val rotationEnabled: Boolean,
    val rotationMode: WallpaperRotationMode,
    val favouritesOnly: Boolean,
    val lastAppliedAt: Long?,
    val lastRotatedAt: Long?,
)

sealed interface WallpaperApplyResult {
    data class Success(val applied: Set<WallpaperDestination>) : WallpaperApplyResult
    /** Applied some destinations; others need the system picker. */
    data class Partial(val applied: Set<WallpaperDestination>, val unsupported: Set<WallpaperDestination>) : WallpaperApplyResult
    data class NeedsSystemPicker(val reason: NoorError) : WallpaperApplyResult
    data class Failed(val error: NoorError) : WallpaperApplyResult
}
