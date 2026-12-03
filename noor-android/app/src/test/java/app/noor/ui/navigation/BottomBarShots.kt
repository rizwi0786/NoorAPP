package app.noor.ui.navigation

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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

/** Bottom bar at growing font sizes on a small (360 dp) phone. Run with -Pnoor.shots=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class BottomBarShots {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private fun shot(name: String) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            NoorTheme {
                Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val d = LocalDensity.current
                    for ((scale, sel) in listOf(1.0f to 1, 1.15f to 1, 1.3f to 1, 2.0f to 1, 2.0f to 2)) {
                        Text("font ×$scale", color = Color.White)
                        CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
                            NoorBottomBar(current = sel, onSelect = {})
                        }
                    }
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

    @Test @Config(qualifiers = "en-w360dp-h900dp-xhdpi") fun english() = shot("bottombar_en")
    @Test @Config(qualifiers = "ur-w360dp-h900dp-xhdpi") fun urdu() = shot("bottombar_ur")
}
