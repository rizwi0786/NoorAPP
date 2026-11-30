package app.noor.platform.nightclock

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.noor.domain.names.AsmaUlHusna
import app.noor.platform.wallpaper.NightClock
import app.noor.platform.wallpaper.NightPrayer
import app.noor.platform.wallpaper.PrayerPanel
import app.noor.platform.wallpaper.SkyIcon
import app.noor.ui.theme.QuoteFont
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
 * Renders the Night Clock off-device to PNGs in app/build/nightclock-shots, for design review.
 * Skipped unless run with -Pnoor.shots=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35], qualifiers = "w960dp-h960dp-xhdpi")
class NightClockShots {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private fun model(lang: String = "en", nameIndex: Int = 46) = NightClock(
        time = "3:47", amPm = "AM", hour = 3, minute = 47,
        date = "Tuesday, 1 December",
        hijri = "20 Jumada al-Akhirah 1448 AH",
        prayer = PrayerPanel(
            label = "Now", name = "Isha", icon = SkyIcon.MOON, range = "6:58 PM – 5:21 AM",
            progress = 0.82f, countdown = "1h 34m", countdownCaption = "left",
            sunrise = "Sunrise  6:44 AM", sunset = "Sunset  5:26 PM", rtl = false,
        ),
        prayers = listOf(
            NightPrayer("Fajr", "5:21", 5 * 60 + 21, false),
            NightPrayer("Dhuhr", "12:05", 12 * 60 + 5, false),
            NightPrayer("Asr", "3:12", 15 * 60 + 12, false),
            NightPrayer("Maghrib", "5:26", 17 * 60 + 26, false),
            NightPrayer("Isha", "6:58", 18 * 60 + 58, true),
        ),
        windowStartMinute = 18 * 60 + 58, windowMinutes = 623,
        arabic = "أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ",
        arabicFont = QuoteFont.AMIRI_QURAN,
        translation = "Verily, in the remembrance of Allah do hearts find rest.",
        translationFont = QuoteFont.MANROPE, translationRtl = false,
        reference = "Ar-Ra'd 13:28",
        name = AsmaUlHusna.all[nameIndex],
        nameMeaning = AsmaUlHusna.all[nameIndex].meaning(lang),
        nameNumber = "${nameIndex + 1} / 99",
        dialNumerals = listOf("١٢", "٣", "٦", "٩"),
        rtl = false, amoled = true, analogLandscape = true, epochMinute = 0,
    )

    private fun shot(name: String, w: Int, h: Int, m: NightClock) {
        rule.mainClock.autoAdvance = false
        rule.setContent { NightClockFace(m, Modifier.size(w.dp, h.dp), drift = false) }
        save(name)
    }

    private fun save(name: String) {
        rule.mainClock.advanceTimeBy(3_000)
        rule.waitForIdle()
        // Draw the content view straight into a bitmap (captureToImage waits for a redraw that
        // Robolectric never delivers).
        val root = (rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content)).getChildAt(0)
        val bmp = Bitmap.createBitmap(root.width.coerceAtLeast(1), root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { root.draw(android.graphics.Canvas(bmp)) }
        val dir = File("build/nightclock-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // Diagnostic: the same words at several sizes, plain Text (no animation), to check mark placement.
    @Test fun marks() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            androidx.compose.foundation.layout.Column(Modifier.size(412.dp, 892.dp).then(Modifier.background(androidx.compose.ui.graphics.Color.Black))) {
                for (sz in listOf(19, 28, 36, 48)) for (w in listOf("الرَّحْمَٰنُ", "الْوَدُودُ", "تَطْمَئِنُّ الْقُلُوبُ")) {
                    androidx.compose.material3.Text(w, color = androidx.compose.ui.graphics.Color.White, fontSize = androidx.compose.ui.unit.TextUnit(sz.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp),
                        fontFamily = app.noor.ui.theme.QuoteTypefaces.family(QuoteFont.AMIRI_QURAN), style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Rtl))
                }
            }
        }
        save("marks")
    }

    @Test fun portrait() = shot("portrait", 412, 892, model())
    @Test fun landscapeAnalog() = shot("landscape_analog", 892, 412, model())
    @Test fun landscapeReminderTurn() = shot("landscape_reminder", 892, 412, model().copy(epochMinute = 3))
    @Test fun portraitUrdu() = shot("portrait_urdu", 412, 892, model("ur", 0).copy(translation = "سن لو! اللہ کی یاد ہی میں دلوں کا چین ہے", translationFont = QuoteFont.NASTALIQ, translationRtl = true))
}
