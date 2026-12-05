package app.noor.domain.places

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Nearby mosques, dargahs and mazars.
 *
 * Provider-neutral on purpose: today the data comes from OpenStreetMap ([NearbyPlacesSource]
 * implementation "osm"); a Google Places source can be added later behind the same interface and
 * fill [NearbyPlace.photoUrl], rating, etc. without touching the ranking or the UI.
 */

enum class PlaceKind {
    MOSQUE,

    /** Dargah, mazar, maqbara or shrine. */
    SHRINE,
}

data class NearbyPlace(
    /** Stable, provider-scoped id, e.g. "osm:node/123" or (later) "google:ChIJ…". */
    val id: String,
    /** Display names by language code ("" = default/local name). */
    val names: Map<String, String>,
    val kind: PlaceKind,
    val latitude: Double,
    val longitude: Double,
    /** Street / area / city if known. */
    val address: String?,
    /** Score > 0 = well known (has an encyclopedia entry, heritage listing, tourist attraction…). */
    val fame: Int,
    /** Thumbnail URL. OpenStreetMap has none; a Google Places source will fill it. */
    val photoUrl: String? = null,
    /** Provider photo reference (Google: "places/…/photos/…"), resolved to an image by the app. */
    val photoRef: String? = null,
    /** Who took the photo; must be shown with it (Google policy). */
    val photoAuthor: String? = null,
    val rating: Double? = null,
    val ratingCount: Int? = null,
    val openNow: Boolean? = null,
) {
    /** Google place id when the place comes from Google (for exact directions). */
    val googlePlaceId: String? get() = id.removePrefix("google:").takeIf { id.startsWith("google:") }

    fun name(lang: String): String? = names[lang] ?: names[""] ?: names["en"]
}

data class RankedPlace(val place: NearbyPlace, val distanceMeters: Double)

data class NearbyResult(
    /** The closest mosques, nearest first. */
    val nearest: List<RankedPlace>,
    /** Famous mosques and dargahs / mazars in the wider area, best known first. */
    val notable: List<RankedPlace>,
    val attribution: String,
) {
    /** Which provider the shown data came from: "google" or "osm" (drives the credit line). */
    val provider: String get() = if (usesGoogle) "google" else "osm"

    /** Whose data is on screen; both credits are shown when the lists mix providers (e.g. a Google failure fell back to OpenStreetMap). */
    val usesGoogle: Boolean get() = (nearest + notable).any { it.place.id.startsWith("google:") }
    val usesOsm: Boolean get() = (nearest + notable).any { !it.place.id.startsWith("google:") }
}

/** A provider of places around a point. Throws on network / provider errors. */
interface NearbyPlacesSource {
    /** e.g. "osm"; part of [NearbyPlace.id]. */
    val id: String

    /** Text that must be shown with the data, e.g. "© OpenStreetMap contributors". */
    val attribution: String

    /** Mosques around the point; widens the search until it has at least [minCount] (or gives up). */
    suspend fun mosques(latitude: Double, longitude: Double, minCount: Int): List<NearbyPlace>

    /** Famous mosques and dargahs / mazars within [radiusMeters]. */
    suspend fun notable(latitude: Double, longitude: Double, radiusMeters: Int): List<NearbyPlace>
}

object NearbyRanking {
    const val NEAREST_COUNT = 10
    const val NOTABLE_COUNT = 10
    const val NOTABLE_RADIUS_METERS = 25_000

    fun rank(
        mosques: List<NearbyPlace>,
        notable: List<NearbyPlace>,
        latitude: Double,
        longitude: Double,
        attribution: String,
    ): NearbyResult {
        fun ranked(p: NearbyPlace) = RankedPlace(p, distanceMeters(latitude, longitude, p.latitude, p.longitude))
        val nearest = mosques.asSequence()
            .filter { it.kind == PlaceKind.MOSQUE }
            .distinctBy { it.id }
            .map(::ranked)
            .sortedBy { it.distanceMeters }
            .take(NEAREST_COUNT)
            .toList()
        val shown = nearest.map { it.place.id }.toSet()
        // Famous places first, then other dargahs / mazars; nearer first within the same fame.
        val famous = (notable + mosques).asSequence()
            .distinctBy { it.id }
            .filter { it.id !in shown && (it.fame > 0 || it.kind == PlaceKind.SHRINE) }
            .map(::ranked)
            .filter { it.distanceMeters <= NOTABLE_RADIUS_METERS }
            .sortedWith(compareByDescending<RankedPlace> { it.place.fame }.thenBy { it.distanceMeters })
            .take(NOTABLE_COUNT)
            .toList()
        return NearbyResult(nearest, famous, attribution)
    }

    /** Great-circle distance in metres. */
    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** Initial bearing from point 1 to point 2, degrees clockwise from north. */
    fun bearing(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dl = Math.toRadians(lng2 - lng1)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }
}

/** Turns OpenStreetMap tags into a [NearbyPlace]. Pure, so it is unit-tested. */
object OsmPlaces {
    /** True for names like "Dargah …", "Mazar Sharif", "درگاہ", "Peer … Dargaha". */
    fun looksLikeShrine(name: String?): Boolean = name != null && shrineWords.containsMatchIn(name)

    private val shrineWords = Regex(
        "dargah|durgah|darga|dargaha|mazar|mazaar|darbar|maqbara|maqbarah|shrine|ziyarat|tomb|" +
            "درگاہ|درگاه|مزار|دربار|مقبرہ|مقبرة|ضريح|زیارت",
        RegexOption.IGNORE_CASE,
    )
    private val shrineTypes = setOf("dargah", "shrine", "mausoleum", "tomb", "mazar", "ziyarat", "maqbara")

    fun isMuslim(tags: Map<String, String>): Boolean = tags["religion"] == "muslim"

    fun kind(tags: Map<String, String>): PlaceKind {
        val name = tags["name"].orEmpty() + " " + tags["name:en"].orEmpty()
        val shrine = tags["place_of_worship"]?.lowercase() in shrineTypes ||
            tags["historic"] in setOf("tomb", "shrine") ||
            tags["building"] in setOf("shrine", "mausoleum", "tomb") ||
            shrineWords.containsMatchIn(name)
        return if (shrine) PlaceKind.SHRINE else PlaceKind.MOSQUE
    }

    fun fame(tags: Map<String, String>): Int {
        var f = 0
        if (tags.containsKey("wikidata") || tags.keys.any { it == "wikipedia" || it.startsWith("wikipedia:") }) f += 2
        if (tags.containsKey("heritage") || tags.containsKey("heritage:operator") || tags["historic"] != null) f += 1
        if (tags["tourism"] == "attraction") f += 1
        return f
    }

    fun names(tags: Map<String, String>): Map<String, String> = buildMap {
        tags["name"]?.takeIf { it.isNotBlank() }?.let { put("", it) }
        for (lang in listOf("en", "ar", "ur")) tags["name:$lang"]?.takeIf { it.isNotBlank() }?.let { put(lang, it) }
    }

    fun address(tags: Map<String, String>): String? {
        val street = listOfNotNull(tags["addr:housenumber"], tags["addr:street"]).joinToString(" ").ifBlank { null }
        val area = tags["addr:suburb"] ?: tags["addr:neighbourhood"] ?: tags["addr:quarter"]
        val city = tags["addr:city"] ?: tags["addr:town"] ?: tags["addr:village"]
        return listOfNotNull(street, area, city).distinct().joinToString(", ").ifBlank { null }
    }

    fun place(type: String, id: Long, lat: Double, lng: Double, tags: Map<String, String>): NearbyPlace = NearbyPlace(
        id = "osm:$type/$id",
        names = names(tags),
        kind = kind(tags),
        latitude = lat,
        longitude = lng,
        address = address(tags),
        fame = fame(tags),
    )
}
