package app.noor.data

import app.noor.data.prefs.inSouthAsia
import app.noor.data.prefs.regionalHijriOffset
import app.noor.domain.model.LocationMode
import app.noor.domain.model.LocationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where the Hijri adjustment starts: a day back where the month begins by local sighting in South Asia. */
class RegionalHijriOffsetTest {
    private fun at(lat: Double, lng: Double) = LocationSnapshot(lat, lng, "", "UTC", LocationMode.MANUAL_COORDINATES, 0L)

    @Test fun theSubcontinent_startsADayBehind() {
        val places = mapOf(
            "Delhi" to (28.61 to 77.21), "Mumbai" to (19.08 to 72.88), "Kolkata" to (22.57 to 88.36), "Chennai" to (13.08 to 80.27),
            "Srinagar" to (34.08 to 74.80), "Guwahati" to (26.14 to 91.74), "Imphal" to (24.82 to 93.94), "Kochi" to (9.93 to 76.27),
            "Karachi" to (24.86 to 67.00), "Lahore" to (31.55 to 74.34), "Quetta" to (30.18 to 66.98), "Peshawar" to (34.01 to 71.52),
            "Dhaka" to (23.81 to 90.41), "Chittagong" to (22.36 to 91.78), "Kathmandu" to (27.72 to 85.32), "Colombo" to (6.93 to 79.86),
        )
        for ((name, p) in places) assertEquals(name, -1, regionalHijriOffset(at(p.first, p.second)))
    }

    @Test fun elsewhere_isUnchanged() {
        val places = mapOf(
            "Riyadh" to (24.71 to 46.68), "Dubai" to (25.20 to 55.27), "Muscat" to (23.59 to 58.41), "Kabul" to (34.53 to 69.17),
            "Kandahar" to (31.61 to 65.71), "Lhasa" to (29.65 to 91.14), "Yangon" to (16.84 to 96.17), "Kuala Lumpur" to (3.14 to 101.69),
            "London" to (51.51 to -0.13), "New York" to (40.71 to -74.01), "Istanbul" to (41.01 to 28.98),
        )
        for ((name, p) in places) assertEquals(name, false, inSouthAsia(p.first, p.second))
    }

    /** The saved place decides, wherever the phone's clock is set; the time zone only stands in until a place is saved. */
    @Test fun thePlaceComesBeforeTheTimeZone() {
        assertEquals(-1, regionalHijriOffset(at(28.61, 77.21), zone = "Asia/Dubai"))
        assertEquals(0, regionalHijriOffset(at(25.20, 55.27), zone = "Asia/Kolkata"))
        assertEquals(-1, regionalHijriOffset(null, zone = "Asia/Kolkata"))
        assertEquals(0, regionalHijriOffset(null, zone = "Asia/Riyadh"))
    }
}
