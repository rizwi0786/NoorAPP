package app.noor.feature.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.noor.R
import app.noor.ui.navigation.Routes
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class SettingsSearchTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun find(q: String) = SettingsIndex.search(context, q)

    @Test fun everyEntryResolves() {
        for (e in SettingsIndex.entries) {
            assertTrue(context.getString(e.title).isNotBlank())
            assertTrue(context.getString(e.where).isNotBlank())
            if (e.route == Routes.SETTINGS) assertTrue("hub entry needs a section", e.anchor != null)
        }
    }

    @Test fun findsWhereThingsAre() {
        val seconds = find("seconds")
        assertTrue(seconds.any { it.title == R.string.clock_show_seconds && it.route == Routes.CLOCK })
        assertTrue(seconds.any { it.title == R.string.nc_seconds && it.route == Routes.AOD })
        val font = find("font")
        assertTrue(font.any { it.route == Routes.CLOCK } && font.any { it.route == Routes.PREVIEW })
        assertTrue(find("wallpaper").any { it.title == R.string.wp_rotation && it.route == Routes.ROTATION })
        assertTrue(find("hanafi").any { it.route == Routes.PRAYER_SETTINGS })
        assertTrue(find("DARK theme").any { it.title == R.string.settings_theme })
        assertTrue(find("hijri date").size >= 2)
        assertTrue(find("zzzz").isEmpty())
        assertTrue(find("   ").isEmpty())
    }
}
