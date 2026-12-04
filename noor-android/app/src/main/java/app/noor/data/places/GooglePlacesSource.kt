package app.noor.data.places

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.noor.BuildConfig
import app.noor.domain.places.NearbyPlace
import app.noor.domain.places.NearbyPlacesSource
import app.noor.domain.places.OsmPlaces
import app.noor.domain.places.PlaceKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mosques, famous mosques and dargahs from Google Places API (New).
 *
 * The key (BuildConfig.GOOGLE_PLACES_KEY, from local.properties) is restricted in Google Cloud to
 * this app's package + signing certificate, so every request carries X-Android-Package and
 * X-Android-Cert. Only the fields shown are requested (field mask), which also keeps cost down.
 * Google's terms: show the Google Maps credit and photo authors; do not store Places content
 * beyond the session (the repository keeps Google results in memory only).
 */
@Singleton
class GooglePlacesSource @Inject constructor(@ApplicationContext private val context: Context) : NearbyPlacesSource {
    override val id = "google"
    override val attribution = "Google Maps"

    val configured: Boolean get() = BuildConfig.GOOGLE_PLACES_KEY.isNotBlank()

    private val lang: String get() = Locale.getDefault().language.let { if (it in setOf("ar", "ur")) it else "en" }

    override suspend fun mosques(latitude: Double, longitude: Double, minCount: Int): List<NearbyPlace> {
        // Nearest first; widen once if the area is sparse.
        var found = emptyList<NearbyPlace>()
        for (radius in listOf(5_000.0, 20_000.0)) {
            found = nearby(latitude, longitude, radius, rankByDistance = true)
            if (found.size >= minCount) break
        }
        return found
    }

    override suspend fun notable(latitude: Double, longitude: Double, radiusMeters: Int): List<NearbyPlace> = coroutineScope {
        // Best-known mosques in the wider area (Google ranks by popularity) + a "dargah" search.
        val popular = async { nearby(latitude, longitude, radiusMeters.toDouble(), rankByDistance = false) }
        val shrines = async { runCatching { text("dargah mazar", latitude, longitude, radiusMeters.toDouble()) }.getOrDefault(emptyList()) }
        popular.await() + shrines.await()
    }

    private suspend fun nearby(lat: Double, lng: Double, radius: Double, rankByDistance: Boolean): List<NearbyPlace> {
        val body = buildJsonObject {
            put("includedTypes", JsonArray(listOf(JsonPrimitive("mosque"))))
            put("maxResultCount", 20)
            put("rankPreference", if (rankByDistance) "DISTANCE" else "POPULARITY")
            put("languageCode", lang)
            putJsonObject("locationRestriction") { circle(lat, lng, radius) }
        }
        return parse(post("places:searchNearby", body.toString()), popularity = !rankByDistance)
    }

    private suspend fun text(query: String, lat: Double, lng: Double, radius: Double): List<NearbyPlace> {
        val body = buildJsonObject {
            put("textQuery", query)
            put("maxResultCount", 20)
            put("languageCode", lang)
            putJsonObject("locationBias") { circle(lat, lng, radius) }
        }
        // Keep only actual shrines / places of worship (not "Dargah Biryani").
        return parse(post("places:searchText", body.toString()), popularity = true)
            .filter { it.kind == PlaceKind.SHRINE }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.circle(lat: Double, lng: Double, radius: Double) {
        putJsonObject("circle") {
            putJsonObject("center") { put("latitude", lat); put("longitude", lng) }
            put("radius", radius)
        }
    }

    private suspend fun post(method: String, body: String): String = withContext(Dispatchers.IO) {
        val c = URL("https://places.googleapis.com/v1/$method").openConnection() as HttpURLConnection
        c.connectTimeout = 8_000; c.readTimeout = 15_000
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("X-Goog-Api-Key", BuildConfig.GOOGLE_PLACES_KEY)
        c.setRequestProperty("X-Goog-FieldMask", FIELDS)
        androidHeaders(c)
        try {
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            if (code != 200) throw IOException("Places HTTP $code: " + (c.errorStream?.bufferedReader()?.use { it.readText() }?.take(200) ?: ""))
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** Small in-memory photo cache (Google does not allow storing Places content on disk). */
    private val photos = android.util.LruCache<String, android.graphics.Bitmap>(40)

    /**
     * The first photo of a place, at most [maxPx] wide, or null. Two steps: ask Places for a
     * short-lived image URL (skipHttpRedirect), then download that image.
     */
    suspend fun photo(ref: String, maxPx: Int = 400): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        photos.get(ref)?.let { return@withContext it }
        runCatching {
            val meta = URL("https://places.googleapis.com/v1/$ref/media?maxWidthPx=$maxPx&skipHttpRedirect=true")
                .openConnection() as HttpURLConnection
            val uri = try {
                meta.connectTimeout = 8_000; meta.readTimeout = 10_000
                meta.setRequestProperty("X-Goog-Api-Key", BuildConfig.GOOGLE_PLACES_KEY)
                androidHeaders(meta)
                if (meta.responseCode != 200) return@runCatching null
                val o = json.parseToJsonElement(meta.inputStream.bufferedReader().use { it.readText() }).jsonObject
                o["photoUri"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
            } finally {
                meta.disconnect()
            }
            val img = URL(uri).openConnection() as HttpURLConnection
            try {
                img.connectTimeout = 8_000; img.readTimeout = 15_000
                img.inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }
            } finally {
                img.disconnect()
            }
        }.getOrNull()?.also { photos.put(ref, it) }
    }

    /** Required by the key's Android-app restriction. */
    internal fun androidHeaders(c: HttpURLConnection) {
        c.setRequestProperty("X-Android-Package", context.packageName)
        signingSha1?.let { c.setRequestProperty("X-Android-Cert", it) }
    }

    private val signingSha1: String? by lazy {
        runCatching {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val sig = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners?.firstOrNull()
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
            } ?: return@runCatching null
            MessageDigest.getInstance("SHA-1").digest(sig.toByteArray()).joinToString("") { "%02X".format(it) }
        }.getOrNull()
    }

    companion object {
        /** Photos are off for now (dummy thumbnails); add ",places.photos" here to turn them on — the UI already supports them. */
        private const val FIELDS = "places.id,places.displayName,places.shortFormattedAddress,places.location," +
            "places.rating,places.userRatingCount,places.currentOpeningHours.openNow,places.types"
        private val json = Json { ignoreUnknownKeys = true }

        /** Parses a Places API (New) search response. [popularity]: review counts mark famous places. */
        fun parse(body: String, popularity: Boolean): List<NearbyPlace> {
            val places = json.parseToJsonElement(body).jsonObject["places"]?.jsonArray ?: return emptyList()
            return places.mapNotNull { e ->
                val p = e.jsonObject
                val id = p["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val loc = p["location"] as? JsonObject ?: return@mapNotNull null
                val lat = loc["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                val lng = loc["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                val name = (p["displayName"] as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
                val types = p["types"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val count = p["userRatingCount"]?.jsonPrimitive?.intOrNull
                val photo = p["photos"]?.jsonArray?.firstOrNull()?.jsonObject
                val shrine = OsmPlaces.looksLikeShrine(name)
                // A text search can return shops named after a dargah: require a religious / visitor place.
                val worship = "mosque" in types || "place_of_worship" in types || "tourist_attraction" in types || "cemetery" in types
                if (shrine && !worship) return@mapNotNull null
                NearbyPlace(
                    id = "google:$id",
                    names = if (name != null) mapOf("" to name) else emptyMap(),
                    kind = if (shrine) PlaceKind.SHRINE else PlaceKind.MOSQUE,
                    latitude = lat,
                    longitude = lng,
                    address = p["shortFormattedAddress"]?.jsonPrimitive?.contentOrNull?.let(::cleanAddress),
                    fame = when {
                        count == null -> 0
                        count >= 3_000 -> 3
                        count >= 1_000 -> 2
                        popularity && count >= 300 -> 1
                        else -> 0
                    } + if ("tourist_attraction" in types) 1 else 0,
                    photoRef = photo?.get("name")?.jsonPrimitive?.contentOrNull,
                    photoAuthor = photo?.get("authorAttributions")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("displayName")?.jsonPrimitive?.contentOrNull,
                    rating = p["rating"]?.jsonPrimitive?.doubleOrNull,
                    ratingCount = count,
                    openNow = (p["currentOpeningHours"] as? JsonObject)?.get("openNow")?.jsonPrimitive?.booleanOrNull,
                )
            }
        }

        /** Drops plus codes ("M4PW+CPW, …") from the start of an address. */
        private fun cleanAddress(a: String): String =
            a.split(", ").dropWhile { it.matches(Regex("[23456789CFGHJMPQRVWX]{4,}\\+[23456789CFGHJMPQRVWX]{2,}.*")) }
                .joinToString(", ").ifBlank { a }
    }
}

/**
 * Google Places when a key is configured, otherwise (or when Google fails: no network, quota
 * reached, key problem) the free OpenStreetMap source. The UI shows whose data it is.
 */
@Singleton
class FallbackPlacesSource @Inject constructor(
    private val google: GooglePlacesSource,
    private val osm: OverpassPlacesSource,
) : NearbyPlacesSource {
    override val id = "auto"
    override val attribution: String get() = if (google.configured) google.attribution else osm.attribution

    override suspend fun mosques(latitude: Double, longitude: Double, minCount: Int): List<NearbyPlace> =
        tryGoogle { google.mosques(latitude, longitude, minCount) } ?: osm.mosques(latitude, longitude, minCount)

    override suspend fun notable(latitude: Double, longitude: Double, radiusMeters: Int): List<NearbyPlace> =
        tryGoogle { google.notable(latitude, longitude, radiusMeters) } ?: osm.notable(latitude, longitude, radiusMeters)

    private suspend fun <T> tryGoogle(block: suspend () -> T): T? {
        if (!google.configured) return null
        return try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
}
