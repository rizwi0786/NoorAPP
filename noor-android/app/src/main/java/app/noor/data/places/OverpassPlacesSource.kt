package app.noor.data.places

import app.noor.domain.places.NearbyPlace
import app.noor.domain.places.NearbyPlacesSource
import app.noor.domain.places.OsmPlaces
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
        // Overpass cannot sort by distance, so search a city-sized circle first and widen only when
        // it holds too few (each extra round trip costs seconds on the busy public servers).
        var found = emptyList<NearbyPlace>()
        for (radius in listOf(3_000, 10_000, 25_000)) {
            val a = "(around:$radius,${ll(latitude, longitude)})"
            // Also mosques tagged without religion=muslim but named "masjid", and building=mosque.
            val q = "[out:json][timeout:25];" +
                "nwr[\"amenity\"=\"place_of_worship\"]$a->.p;" +
                "(nwr.p[\"religion\"=\"muslim\"];nwr.p[\"name\"~\"masjid|mosque|musalla|مسجد|مصلى\",i];" +
                "nwr[\"building\"=\"mosque\"]$a;);" +
                "out center tags 500;"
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

    /**
     * Sends the query to every public server at once and uses the first good answer (they are often
     * busy, and whichever is free answers in seconds); the slower requests are cancelled. One retry.
     */
    private suspend fun query(q: String): String {
        var last: Exception? = null
        repeat(2) { attempt ->
            try {
                return race(q)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
            }
            delay(2_000L * (attempt + 1))
        }
        throw last ?: IOException("Overpass unavailable")
    }

    private suspend fun race(q: String): String {
        val answers = Channel<Result<String>>(ENDPOINTS.size)
        // Not children of the caller: once one server answers we return at once instead of waiting
        // for the slower requests, which are cancelled (their sockets closed) in the background.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        ENDPOINTS.forEach { endpoint -> scope.launch { answers.send(runCatching { post(endpoint, q) }) } }
        var error: Throwable? = null
        try {
            repeat(ENDPOINTS.size) {
                val r = answers.receive()
                val body = r.getOrNull()
                if (body != null && isGoodAnswer(body)) return body
                error = r.exceptionOrNull() ?: IOException("Overpass: unusable answer")
            }
            throw (error ?: IOException("Overpass unavailable"))
        } finally {
            scope.cancel()
        }
    }

    /**
     * Busy servers sometimes reply "200 OK" with an XML/HTML error page, or JSON whose "remark"
     * says the query timed out: neither is a real answer.
     */
    private fun isGoodAnswer(body: String): Boolean {
        val t = body.trimStart()
        return t.startsWith("{") && t.contains("\"elements\"") && !(t.contains("\"remark\"") && t.contains("runtime error"))
    }

    /** Blocking POST; cancelling the coroutine disconnects the socket. */
    @OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
    private suspend fun post(endpoint: String, q: String): String {
        val c = URL(endpoint).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000; c.readTimeout = 35_000
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        // Generic client name only (Overpass asks clients to identify themselves).
        c.setRequestProperty("User-Agent", "NOOR-Android")
        val job = currentCoroutineContext()[Job]
        val hook = job?.invokeOnCompletion(onCancelling = true, invokeImmediately = true) { if (it != null) c.disconnect() }
        try {
            c.outputStream.use { it.write(("data=" + URLEncoder.encode(q, "UTF-8")).toByteArray()) }
            if (c.responseCode != 200) throw IOException("Overpass HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            hook?.dispose()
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
