package app.noor.feature.preview

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.noor.domain.model.AodPreferences
import app.noor.domain.model.NightClockMode
import app.noor.domain.model.NightColor
import app.noor.domain.model.NightDialStyle
import app.noor.domain.model.NightDigitalStyle
import app.noor.platform.nightclock.sampleNightClock
import app.noor.ui.components.NoorBackground
import app.noor.ui.theme.NoorTheme
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The Night clock settings screen, drawn off-device on a very tall window so every option is in the
 * picture. Run with -Pnoor.shots=true; PNGs go to app/build/nightclock-shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class NightClockSettingsShots {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private fun shot(name: String, aod: AodPreferences) {
        rule.mainClock.autoAdvance = false
        val model = sampleNightClock().copy(
            mode = aod.mode, digitalStyle = aod.digitalStyle, dialStyle = aod.dialStyle, color = aod.color, size = aod.size,
            hijri = if (aod.showHijri) "20 Jumada al-Akhirah 1448 AH" else null,
        )
        rule.setContent {
            NoorTheme {
                // As in the app, where the Scaffold supplies the text colour.
                Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                    NoorBackground { NightClockContent(aod, model, hasScreensaver = true, onChange = {}, onStart = {}, onOpenScreensaver = {}) }
                }
            }
        }
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        val root = rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        val bmp = Bitmap.createBitmap(root.width.coerceAtLeast(1), root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { root.draw(android.graphics.Canvas(bmp)) }
        val dir = File("build/nightclock-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test @Config(qualifiers = "en-w412dp-h2100dp-xhdpi") fun english() = shot("settings_en", AodPreferences())
    @Test @Config(qualifiers = "en-w412dp-h820dp-xhdpi") fun firstScreen() = shot("settings_first_screen", AodPreferences(digitalStyle = NightDigitalStyle.STACKED, dialStyle = NightDialStyle.KHATAM, color = NightColor.EMERALD))
    @Test @Config(qualifiers = "ur-w360dp-h2100dp-xhdpi") fun urduSmallPhone() = shot("settings_ur", AodPreferences(mode = NightClockMode.ANALOG, color = NightColor.RED, dialStyle = NightDialStyle.NUMERALS))
}
