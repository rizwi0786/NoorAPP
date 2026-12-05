package app.noor.domain.places

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyPlacesTest {
    private val here = 28.6139 to 77.2090 // Delhi

    private fun mosque(id: Int, dLat: Double, fame: Int = 0, kind: PlaceKind = PlaceKind.MOSQUE) =
        NearbyPlace("osm:node/$id", mapOf("" to "M$id"), kind, here.first + dLat, here.second, null, fame)

    @Test fun nearest_isTopTenMosquesByDistance() {
        val list = (1..15).map { mosque(it, it * 0.001) }.shuffled()
        val r = NearbyRanking.rank(list, emptyList(), here.first, here.second, "x")
        assertThat(r.nearest).hasSize(10)
        assertThat(r.nearest.map { it.place.id }).isEqualTo((1..10).map { "osm:node/$it" })
        assertThat(r.nearest.first().distanceMeters).isWithin(5.0).of(111.0)
    }

    @Test fun notable_listsFamousAndShrines_notAlreadyShown_famousFirst() {
        val near = (1..10).map { mosque(it, it * 0.001) }
        val famousClose = mosque(1, 0.001, fame = 2) // already in nearest: not repeated
        val jama = mosque(50, 0.05, fame = 3)
        val dargah = mosque(51, 0.02, kind = PlaceKind.SHRINE)
        val plain = mosque(52, 0.03) // ordinary and far: not notable
        val tooFar = mosque(53, 0.5, fame = 3) // ~55 km
        val r = NearbyRanking.rank(near, listOf(famousClose, jama, dargah, plain, tooFar), here.first, here.second, "x")
        assertThat(r.notable.map { it.place.id }).containsExactly("osm:node/50", "osm:node/51").inOrder()
        assertThat(r.nearest.none { it.place.kind == PlaceKind.SHRINE }).isTrue()
    }

    @Test fun credits_followTheDataShown() {
        val g = mosque(1, 0.001).copy(id = "google:ChIJa")
        val o = mosque(2, 0.002, fame = 2)
        val googleOnly = NearbyRanking.rank(listOf(g), emptyList(), here.first, here.second, "")
        assertTrue(googleOnly.usesGoogle && !googleOnly.usesOsm)
        // Google answered the nearest list, but the famous list fell back to OpenStreetMap.
        val mixed = NearbyRanking.rank(listOf(g), listOf(o), here.first, here.second, "")
        assertTrue(mixed.usesGoogle && mixed.usesOsm)
        val osmOnly = NearbyRanking.rank(listOf(o), emptyList(), here.first, here.second, "")
        assertTrue(!osmOnly.usesGoogle && osmOnly.usesOsm)
    }

    @Test fun osmTags_classifyDargahsAndFame() {
        assertThat(OsmPlaces.kind(mapOf("name" to "Dargah Hazrat Nizamuddin"))).isEqualTo(PlaceKind.SHRINE)
        assertThat(OsmPlaces.kind(mapOf("name" to "مزار شریف"))).isEqualTo(PlaceKind.SHRINE)
        assertThat(OsmPlaces.kind(mapOf("place_of_worship" to "dargah", "name" to "X"))).isEqualTo(PlaceKind.SHRINE)
        assertThat(OsmPlaces.kind(mapOf("name" to "Jama Masjid"))).isEqualTo(PlaceKind.MOSQUE)
        assertThat(OsmPlaces.fame(mapOf("wikidata" to "Q1", "tourism" to "attraction"))).isEqualTo(3)
        assertThat(OsmPlaces.fame(mapOf("name" to "Masjid"))).isEqualTo(0)
        assertThat(OsmPlaces.address(mapOf("addr:street" to "Chandni Chowk", "addr:city" to "Delhi"))).isEqualTo("Chandni Chowk, Delhi")
        val p = OsmPlaces.place("way", 7, 1.0, 2.0, mapOf("name" to "مسجد", "name:en" to "Masjid"))
        assertThat(p.id).isEqualTo("osm:way/7")
        assertThat(p.name("en")).isEqualTo("Masjid")
        assertThat(p.name("ur")).isEqualTo("مسجد")
    }
}
