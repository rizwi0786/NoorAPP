package app.noor.data.prefs

import app.noor.domain.model.NightClockMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** The clock type survives the move from the old on/off switch to the choice of three. */
class NightClockModeTest {
    @Test fun newInstall_isAuto() = assertEquals(NightClockMode.AUTO, nightClockMode(null, null))

    @Test fun oldSwitchOn_isAuto() = assertEquals(NightClockMode.AUTO, nightClockMode(null, true))

    @Test fun oldSwitchOff_staysDigital() = assertEquals(NightClockMode.DIGITAL, nightClockMode(null, false))

    @Test fun aChoiceMadeSince_winsOverTheOldSwitch() {
        assertEquals(NightClockMode.ANALOG, nightClockMode("ANALOG", false))
        assertEquals(NightClockMode.AUTO, nightClockMode("AUTO", false))
    }

    @Test fun anUnknownStoredValue_fallsBackLikeNoValue() {
        assertEquals(NightClockMode.AUTO, nightClockMode("SOMETHING_ELSE", null))
        assertEquals(NightClockMode.DIGITAL, nightClockMode("SOMETHING_ELSE", false))
    }
}
