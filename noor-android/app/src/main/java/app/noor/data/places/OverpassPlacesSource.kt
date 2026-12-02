package app.noor.data.places

import app.noor.domain.places.NearbyPlace
import app.noor.domain.places.NearbyPlacesSource
import app.noor.domain.places.OsmPlaces
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mosques, dargahs and mazars from OpenStreetMap via the public Overpass API (free, no key).
 * Data © OpenStreetMap contributors (ODbL): the attribution must be shown with it.
 * OSM has no photos, so [NearbyPlace.photoUrl] stays null and the UI shows a placeholder.
 */
@Singleton
class OverpassPlacesSource @Inject constructor() : NearbyPlacesSource {
    override val id = "osm"
    override val attribution = "© OpenStreetMap contributors"

    override suspend fun mosques(latitude: Double, longitude: Double, minCount: Int): List<NearbyPlace> {
        // Dense cities have hundreds of mosques within a few km and Overpass cannot sort by
        // distance, so start small and widen only when needed.
        var found = emptyList<NearbyPlace>()
        for (radius in listOf(1_500, 5_000, 15_000)) {
            val q = "[out:json][timeout:20];" +
                "nwr[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"](around:$radius,${ll(latitude, longitude)});" +
                "out center tags 400;"
            found = parse(query(q))
            if (found.size >= minCount) break
        }
        return found
    }

    override suspend fun notable(latitude: Double, longitude: Double, radiusMeters: Int): List<NearbyPlace> {
        val a = "(around:$radiusMeters,${ll(latitude, longitude)})"
        val muslimPow = "nwr[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"]"
        val shrineNames = "dargah|durgah|mazar|mazaar|darbar|maqbara|درگاہ|مزار|دربار|مقبرہ|ضريح"
        // Fetch the area's Muslim places once into a set and filter that set in memory: far cheaper
        // for the server than several separate 25 km searches (which time out in big cities).
        val q = "[out:json][timeout:40];" +
            "$muslimPow$a->.m;" +
            "(nwr.m[\"wikidata\"];nwr.m[\"wikipedia\"];" +
            "nwr.m[\"place_of_worship\"~\"^(dargah|shrine|mausoleum|tomb|mazar|ziyarat)$\"];" +
            "nwr.m[\"name\"~\"$shrineNames\",i];)->.r;" +
            "nwr[\"historic\"~\"^(tomb|shrine)$\"]$a->.h;" +
            "(nwr.h[\"religion\"=\"muslim\"];nwr.h[\"name\"~\"$shrineNames\",i];)->.t;" +
            "(.r;.t;);out center tags 300;"
        return parse(query(q))
    }

    private fun ll(lat: Double, lng: Double) = String.format(Locale.US, "%.5f,%.5f", lat, lng)

    /** Tries each public server, twice, with a short back-off: they are often busy. */
    private suspend fun query(q: String): String = withContext(Dispatchers.IO) {
        var last: Exception? = null
        for (attempt in 0 until 2) {
            for (endpoint in ENDPOINTS) {
                try {
                    val body = post(endpoint, q)
                    // A server-side timeout still answers 200, with a "remark" and no elements.
                    if (body.contains("\"remark\"") && body.contains("runtime error")) throw IOException("Overpass timeout")
                    return@withContext body
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    last = e
                }
            }
            delay(2_000L * (attempt + 1))
        }
        throw last ?: IOException("Overpass unavailable")
    }

    private fun post(endpoint: String, q: String): String {
        val c = URL(endpoint).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 60_000
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        // Generic client name only (Overpass asks clients to identify themselves).
        c.setRequestProperty("User-Agent", "NOOR-Android")
        try {
            c.outputStream.use { it.write(("data=" + URLEncoder.encode(q, "UTF-8")).toByteArray()) }
            if (c.responseCode != 200) throw IOException("Overpass HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private val ENDPOINTS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
        )
        private val json = Json { ignoreUnknownKeys = true }

        /** Parses an Overpass JSON response; keeps only Muslim places that have a position. */
        fun parse(body: String): List<NearbyPlace> {
            val elements = json.parseToJsonElement(body).jsonObject["elements"]?.jsonArray ?: return emptyList()
            return elements.mapNotNull { e ->
                val o = e.jsonObject
                val type = o["type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val id = o["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val pos = (o["center"] as? JsonObject) ?: o
                val lat = pos["lat"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                val lng = pos["lon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                val tags = (o["tags"] as? JsonObject)?.mapValues { it.value.jsonPrimitive.contentOrNull.orEmpty() } ?: emptyMap()
                OsmPlaces.place(type, id, lat, lng, tags)
            }
        }
    }
}
