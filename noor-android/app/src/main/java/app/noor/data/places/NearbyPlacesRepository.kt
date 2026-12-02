package app.noor.data.places

import app.noor.domain.places.NearbyPlacesSource
import app.noor.domain.places.NearbyRanking
import app.noor.domain.places.NearbyResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

/**
 * Nearest mosques + famous mosques / dargahs around a point, from whichever [NearbyPlacesSource]
 * is bound (OpenStreetMap today; Google Places can be bound later in di/AppModule).
 *
 * Privacy: the position is rounded to ~100 m before it is sent. Results are kept in memory and
 * reused while the user stays within [REUSE_METERS] for [REUSE_MILLIS].
 */
@Singleton
class NearbyPlacesRepository @Inject constructor(private val source: NearbyPlacesSource) {
    private data class Cached(val lat: Double, val lng: Double, val at: Long, val result: NearbyResult)

    private val mutex = Mutex()
    private var cached: Cached? = null

    val attribution: String get() = source.attribution

    suspend fun nearby(latitude: Double, longitude: Double, force: Boolean = false): NearbyResult = mutex.withLock {
        val lat = round3(latitude)
        val lng = round3(longitude)
        cached?.let { c ->
            val fresh = System.currentTimeMillis() - c.at < REUSE_MILLIS
            if (!force && fresh && NearbyRanking.distanceMeters(c.lat, c.lng, lat, lng) < REUSE_METERS) return@withLock c.result
        }
        val result = coroutineScope {
            val notable = async { runCatching { source.notable(lat, lng, NearbyRanking.NOTABLE_RADIUS_METERS) }.getOrDefault(emptyList()) }
            val mosques = source.mosques(lat, lng, NearbyRanking.NEAREST_COUNT)
            // Distances are measured from the exact position, not the rounded one.
            NearbyRanking.rank(mosques, notable.await(), latitude, longitude, source.attribution)
        }
        cached = Cached(lat, lng, System.currentTimeMillis(), result)
        result
    }

    private fun round3(v: Double) = (v * 1000).roundToLong() / 1000.0

    private companion object {
        const val REUSE_METERS = 300.0
        const val REUSE_MILLIS = 6 * 60 * 60 * 1000L
    }
}
