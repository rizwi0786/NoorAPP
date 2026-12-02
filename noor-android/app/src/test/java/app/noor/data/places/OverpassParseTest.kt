package app.noor.data.places

import app.noor.domain.places.PlaceKind
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class OverpassParseTest {
    @Test fun parsesNodesAndWayCentres() {
        val body = """
            {"version":0.6,"elements":[
              {"type":"node","id":1,"lat":28.65,"lon":77.23,"tags":{"amenity":"place_of_worship","religion":"muslim","name":"Sunehri Masjid","wikidata":"Q1"}},
              {"type":"way","id":2,"center":{"lat":28.59,"lon":77.24},"tags":{"name":"Nizamuddin Dargah","religion":"muslim"}},
              {"type":"relation","id":3,"tags":{"name":"no position"}}
            ]}
        """.trimIndent()
        val list = OverpassPlacesSource.parse(body)
        assertThat(list.map { it.id }).containsExactly("osm:node/1", "osm:way/2").inOrder()
        assertThat(list[0].fame).isGreaterThan(0)
        assertThat(list[1].kind).isEqualTo(PlaceKind.SHRINE)
        assertThat(list[1].latitude).isEqualTo(28.59)
    }
}
