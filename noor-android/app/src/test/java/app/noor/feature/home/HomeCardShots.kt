package app.noor.feature.home

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.noor.platform.wallpaper.WallpaperCatalog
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
 * Home's "Your lock screen" card at normal and large font sizes (the phone preview is a grey
 * stand-in). Run with -Pnoor.shots=true; PNGs go to app/build/nightclock-shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class HomeCardShots {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private fun shot(name: String) {
        rule.mainClock.autoAdvance = false
        val wallpapers = WallpaperCatalog.all
        rule.setContent {
            NoorTheme {
                Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        val d = LocalDensity.current
                        for ((scale, set) in listOf(1f to true, 1f to false, 1.3f to true)) {
                            CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
                                LockScreenCard(wallpapers.first().takeIf { set }, wallpapers.last().takeIf { set }, {}, {}, {}, {}) {
                                    Box(Modifier.width(132.dp).aspectRatio(9f / 19.5f).clip(RoundedCornerShape(22.dp)).background(Color(0xFF26333A)))
                                }
                                // The prayer-alert switch, on and off.
                                PrayerAlertsCard(checked = set) {}
                            }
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

    @Test @Config(qualifiers = "en-w412dp-h1200dp-xhdpi") fun english() = shot("home_card_en")
    @Test @Config(qualifiers = "ur-w360dp-h1200dp-xhdpi") fun urduSmallPhone() = shot("home_card_ur")
}
