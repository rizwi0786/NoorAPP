package app.noor.platform.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTest {
    private fun contrast(bright: Float, blurred: Boolean): Float {
        val l = bright * (1 - Glass.shadeFor(bright, blurred))
        return 1.05f / (l + 0.05f)
    }

    /** White text keeps WCAG AA contrast (4.5:1) over any background up to pure white. */
    @Test fun whiteTextStaysReadable() {
        for (i in 0..100) {
            val bright = i / 100f
            assertTrue("glass at $bright", contrast(bright, true) >= 4.5f - 1e-3f || Glass.shadeFor(bright, true) == 0.86f)
            assertTrue("solid at $bright", contrast(bright, false) >= 4.5f - 1e-3f || Glass.shadeFor(bright, false) == 0.86f)
        }
        // Even pure white behind the card stays at 4.5:1 or better.
        assertTrue(contrast(1f, true) >= 4.5f)
    }

    @Test fun darkBackgroundsKeepALightTint() {
        assertEquals(0.28f, Glass.shadeFor(0.02f, true), 1e-6f)
    }
}
