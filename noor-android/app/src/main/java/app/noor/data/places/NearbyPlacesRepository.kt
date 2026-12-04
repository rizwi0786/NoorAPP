package app.noor.data.places

import android.content.Context
import app.noor.domain.places.NearbyPlace
import app.noor.domain.places.NearbyPlacesSource
import app.noor.domain.places.NearbyRanking
import app.noor.domain.places.NearbyResult
import app.noor.domain.places.PlaceKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

/** One step of a search: what to show now, and whether more is still coming. */
data class NearbyUpdate(
    val result: NearbyResult,
    /** Shown from the cache of an earlier search; fresh data is being fetched. */
    val stale: Boolean,
    /** The famous mosques & dargahs section is still loading. */
    val notablePending: Boolean,
)

/**
 * Nearest mosques + famous mosques / dargahs around a point, from whichever [NearbyPlacesSource]
 * is bound (OpenStreetMap today; Google Places can be bound later in di/AppModule).
 *
 * Fast path: the last search is kept on disk and shown at once (distances recomputed from the new
 * position) while fresh data loads; the nearest mosques are shown before the slower famous-places
 * search finishes. Privacy: the position is rounded to ~100 m before it is sent.
 */
@Singleton
class NearbyPlacesRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val source: NearbyPlacesSource,
) {
    private class Snapshot(val lat: Double, val lng: Double, val at: Long, val mosques: List<NearbyPlace>, val notable: List<NearbyPlace>)

    private val file = File(context.filesDir, "nearby_places.json")
    @Volatile private var memory: Snapshot? = null

    fun search(latitude: Double, longitude: Double, force: Boolean): Flow<NearbyUpdate> = flow {
        val lat = round3(latitude)
        val lng = round3(longitude)
        fun rank(m: List<NearbyPlace>, n: List<NearbyPlace>) = NearbyRanking.rank(m, n, latitude, longitude, source.attribution)

        val last = memory ?: load()?.also { memory = it }
        val near = last?.let { NearbyRanking.distanceMeters(it.lat, it.lng, lat, lng) }
        val age = last?.let { System.currentTimeMillis() - it.at }
        if (last != null && near != null && age != null) {
            if (!force && near < REUSE_METERS && age < FRESH_MILLIS) {
                emit(NearbyUpdate(rank(last.mosques, last.notable), stale = false, notablePending = false))
                return@flow
            }
            // Same area: show the old list instantly while refreshing.
            if (near < STALE_OK_METERS && age < STALE_OK_MILLIS) {
                emit(NearbyUpdate(rank(last.mosques, last.notable), stale = true, notablePending = false))
            }
        }

        coroutineScope {
            val notable = async { runCatching { source.notable(lat, lng, NearbyRanking.NOTABLE_RADIUS_METERS) }.getOrNull() }
            val mosques = source.mosques(lat, lng, NearbyRanking.NEAREST_COUNT)
            val oldNotable = last?.notable?.takeIf { near != null && near < STALE_OK_METERS }.orEmpty()
            emit(NearbyUpdate(rank(mosques, oldNotable), stale = false, notablePending = true))
            val fresh = notable.await()
            val finalNotable = fresh ?: oldNotable
            emit(NearbyUpdate(rank(mosques, finalNotable), stale = false, notablePending = false))
            val snap = Snapshot(lat, lng, System.currentTimeMillis(), mosques, finalNotable)
            memory = snap
            // Google's terms forbid storing Places content: only OpenStreetMap data goes to disk.
            if ((mosques + finalNotable).none { it.googlePlaceId != null }) runCatching { save(snap) }
            else runCatching { file.delete() }
        }
    }.flowOn(Dispatchers.IO)

    private fun round3(v: Double) = (v * 1000).roundToLong() / 1000.0

    // ---- disk cache (plain JSON) ----------------------------------------------------------------

    private fun save(s: Snapshot) {
        fun place(p: NearbyPlace) = JsonObject(
            buildMap {
                put("id", JsonPrimitive(p.id))
                put("kind", JsonPrimitive(p.kind.name))
                put("lat", JsonPrimitive(p.latitude))
                put("lng", JsonPrimitive(p.longitude))
                put("fame", JsonPrimitive(p.fame))
                p.address?.let { put("address", JsonPrimitive(it)) }
                p.photoUrl?.let { put("photo", JsonPrimitive(it)) }
                put("names", JsonObject(p.names.mapValues { JsonPrimitive(it.value) }))
            },
        )
        val o = JsonObject(
            mapOf(
                "v" to JsonPrimitive(1),
                "lat" to JsonPrimitive(s.lat),
                "lng" to JsonPrimitive(s.lng),
                "at" to JsonPrimitive(s.at),
                "mosques" to JsonArray(s.mosques.map(::place)),
                "notable" to JsonArray(s.notable.map(::place)),
            ),
        )
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(file)
    }

    private fun load(): Snapshot? = runCatching {
        if (!file.exists()) return null
        val o = Json.parseToJsonElement(file.readText()).jsonObject
        if (o["v"]?.jsonPrimitive?.int != 1) return null
        fun place(e: kotlinx.serialization.json.JsonElement): NearbyPlace {
            val p = e.jsonObject
            return NearbyPlace(
                id = p["id"]!!.jsonPrimitive.content,
                names = p["names"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty(),
                kind = PlaceKind.valueOf(p["kind"]!!.jsonPrimitive.content),
                latitude = p["lat"]!!.jsonPrimitive.double,
                longitude = p["lng"]!!.jsonPrimitive.double,
                address = p["address"]?.jsonPrimitive?.contentOrNull,
                fame = p["fame"]?.jsonPrimitive?.int ?: 0,
                photoUrl = p["photo"]?.jsonPrimitive?.contentOrNull,
            )
        }
        Snapshot(
            o["lat"]!!.jsonPrimitive.double, o["lng"]!!.jsonPrimitive.double, o["at"]!!.jsonPrimitive.long,
            o["mosques"]!!.jsonArray.map(::place), o["notable"]!!.jsonArray.map(::place),
        )
    }.getOrNull()

    private companion object {
        /** Reuse without asking the server at all. */
        const val REUSE_METERS = 300.0
        const val FRESH_MILLIS = 6 * 60 * 60 * 1000L
        /** Show instantly (then refresh) when the last search was nearby and not too old. */
        const val STALE_OK_METERS = 3_000.0
        const val STALE_OK_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}
