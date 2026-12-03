package app.noor.data.places

import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Manual live check against the public servers (Old Delhi test point). Run with -Pnoor.live=true. */
class OverpassLiveCheck {
    @Test fun live() { runBlocking {
        assumeTrue(System.getProperty("noor.live") == "true")
        val src = OverpassPlacesSource()
        val t = System.currentTimeMillis()
        val r = runCatching { src.mosques(28.6507, 77.2334, 10) }
        println("LIVE mosques: ${r.map { it.size }} in ${System.currentTimeMillis() - t} ms")
        r.exceptionOrNull()?.printStackTrace()
    }
    }
}
