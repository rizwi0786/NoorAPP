package app.noor.data.places

import androidx.test.core.app.ApplicationProvider
import app.noor.domain.places.NearbyPlacesSource
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Manual live check of Google Places + fallback (Delhi test points). Run with -Pnoor.live=true. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class GooglePlacesLiveCheck {
    @Test fun live() { runBlocking {
        assumeTrue(System.getProperty("noor.live") == "true")
        val google = GooglePlacesSource(ApplicationProvider.getApplicationContext())
        println("LIVE configured=${google.configured}")
        suspend fun show(label: String, src: NearbyPlacesSource, block: suspend NearbyPlacesSource.() -> List<app.noor.domain.places.NearbyPlace>) {
            val t = System.currentTimeMillis()
            val r = runCatching { src.block() }
            println("LIVE $label (${System.currentTimeMillis() - t} ms): " + r.fold({ "${it.size} places" }, { "ERROR ${it.message}" }))
            r.getOrNull()?.take(6)?.forEach { p ->
                println("   - ${p.name("en")} | ${p.kind} | fame=${p.fame} | ★${p.rating} (${p.ratingCount}) open=${p.openNow} | ${p.address} | photo=${p.photoRef != null}")
            }
        }
        show("google nearest (Shakurpur)", google) { mosques(28.6894, 77.1452, 10) }
        show("google notable (Old Delhi 15km)", google) { notable(28.6507, 77.2334, 15_000) }
        show("google nearest (sparse: Thar desert)", google) { mosques(26.9, 70.9, 5) }
        show("fallback nearest", FallbackPlacesSource(google, OverpassPlacesSource())) { mosques(28.6894, 77.1452, 10) }
        show("osm nearest", OverpassPlacesSource()) { mosques(28.6894, 77.1452, 10) }
    } }
}
