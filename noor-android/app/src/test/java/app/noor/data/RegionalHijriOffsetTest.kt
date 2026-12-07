package app.noor.data

import app.noor.data.prefs.regionalHijriOffset
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where the Hijri adjustment starts: a day back where the month begins by local sighting in South Asia. */
class RegionalHijriOffsetTest {
    @Test fun southAsia_startsADayBehind() {
        for (zone in listOf("Asia/Kolkata", "Asia/Calcutta", "Asia/Karachi", "Asia/Dhaka")) assertEquals(zone, -1, regionalHijriOffset(zone))
    }

    @Test fun elsewhere_isUnchanged() {
        for (zone in listOf("Asia/Riyadh", "Europe/London", "America/New_York", "Asia/Dubai", "UTC")) assertEquals(zone, 0, regionalHijriOffset(zone))
    }
}
