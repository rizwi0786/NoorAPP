package app.noor.data.places

import app.noor.domain.places.PlaceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GooglePlacesParseTest {
    private val body = """
    {"places":[
      {"id":"ChIJmadina","types":["mosque","place_of_worship","point_of_interest"],
       "shortFormattedAddress":"M4PW+CPW, H Block, Shakurpur, Delhi",
       "location":{"latitude":28.6894,"longitude":77.1452},
       "rating":4.6,"userRatingCount":334,
       "displayName":{"text":"Madina Jama Masjid","languageCode":"en"},
       "currentOpeningHours":{"openNow":true},
       "photos":[{"name":"places/ChIJmadina/photos/abc","widthPx":800,"heightPx":600,
                  "authorAttributions":[{"displayName":"Ahmed K","uri":"//maps.google.com/x"}]}]},
      {"id":"ChIJdargah","types":["place_of_worship","tourist_attraction"],
       "location":{"latitude":28.59,"longitude":77.24},"userRatingCount":45000,
       "displayName":{"text":"Hazrat Nizamuddin Dargah"}},
      {"id":"ChIJshop","types":["restaurant","food"],
       "location":{"latitude":28.6,"longitude":77.2},"displayName":{"text":"Dargah Biryani"}},
      {"id":"ChIJnoloc","displayName":{"text":"No location"}}
    ]}
    """.trimIndent()

    @Test fun parsesPlaces() {
        val places = GooglePlacesSource.parse(body, popularity = false)
        assertEquals(listOf("google:ChIJmadina", "google:ChIJdargah"), places.map { it.id })

        val m = places[0]
        assertEquals("Madina Jama Masjid", m.name("en"))
        assertEquals(PlaceKind.MOSQUE, m.kind)
        assertEquals("H Block, Shakurpur, Delhi", m.address)
        assertEquals(4.6, m.rating!!, 0.001)
        assertEquals(334, m.ratingCount)
        assertEquals(true, m.openNow)
        assertEquals("places/ChIJmadina/photos/abc", m.photoRef)
        assertEquals("Ahmed K", m.photoAuthor)
        assertEquals("ChIJmadina", m.googlePlaceId)
        assertEquals(0, m.fame)

        val d = places[1]
        assertEquals(PlaceKind.SHRINE, d.kind)
        assertTrue(d.fame >= 3)
        assertNull(d.address)
    }

    @Test fun emptyResponse() {
        assertEquals(emptyList<Any>(), GooglePlacesSource.parse("{}", popularity = true))
    }
}
