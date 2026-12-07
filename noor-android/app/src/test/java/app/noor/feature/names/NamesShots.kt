package app.noor.feature.names

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.noor.domain.names.AsmaUlHusna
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
 * The cards of the 99 Names list and Home's Name of the day: the Arabic Name with its meaning.
 * Run with -Pnoor.shots=true; PNGs go to app/build/nightclock-shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class NamesShots {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private fun shot(name: String, lang: String) {
        rule.setContent {
            NoorTheme {
                Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        NameOfTheDayCard({})
                        // Short and long names and meanings, two to a row as in the list.
                        for (pair in listOf(0 to 1, 8 to 14, 83 to 84)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f)) { NameCard(AsmaUlHusna.all[pair.first], lang) }
                                Column(Modifier.weight(1f)) { NameCard(AsmaUlHusna.all[pair.second], lang) }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val root = rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        val bmp = Bitmap.createBitmap(root.width.coerceAtLeast(1), root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { root.draw(android.graphics.Canvas(bmp)) }
        val dir = File("build/nightclock-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test @Config(qualifiers = "en-w360dp-h900dp-xhdpi") fun english() = shot("names_en", "en")
    @Test @Config(qualifiers = "ur-w360dp-h900dp-xhdpi") fun urdu() = shot("names_ur", "ur")
}
