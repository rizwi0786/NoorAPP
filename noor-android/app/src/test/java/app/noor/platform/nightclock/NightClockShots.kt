package app.noor.platform.nightclock

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.noor.domain.model.NightClockMode
import app.noor.domain.model.NightClockSize
import app.noor.domain.model.NightColor
import app.noor.domain.model.NightDialStyle
import app.noor.domain.model.NightDigitalStyle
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
 * Renders the Night Clock off-device to PNGs in app/build/nightclock-shots, for design review:
 * every digital face, every dial and every colour, upright and sideways.
 * Skipped unless run with -Pnoor.shots=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35], qualifiers = "w960dp-h960dp-xhdpi")
class NightClockShots {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private fun model(lang: String = "en", nameIndex: Int = 46) = sampleNightClock(lang, nameIndex)

    private fun shot(name: String, w: Int, h: Int, m: NightClock, battery: Battery = Battery(82, true)) {
        rule.mainClock.autoAdvance = false
        rule.setContent { NightClockFace(m, Modifier.size(w.dp, h.dp), drift = false, battery = battery) }
        save(name)
    }

    /** Several faces side by side in one picture, [columns] to a row, each [w]×[h] dp. */
    private fun sheet(name: String, w: Int, h: Int, columns: Int, models: List<NightClock>) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Column(Modifier.background(Color(0xFF2A2A2A))) {
                models.chunked(columns).forEach { row ->
                    Row { row.forEach { m -> NightClockFace(m, Modifier.padding(1.dp).size(w.dp, h.dp), drift = false, live = false, battery = Battery(12, false)) } }
                }
            }
        }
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

    @Test fun digitalFaces() = sheet("digital_faces", 188, 408, 5, NightDigitalStyle.entries.map { model().copy(digitalStyle = it) })
    @Test fun digitalFacesLarge24h() = sheet(
        "digital_faces_large_24h", 188, 408, 5,
        NightDigitalStyle.entries.map { model().copy(digitalStyle = it, size = NightClockSize.LARGE, time = "23:47", hourText = "23", amPm = null, hijri = null) },
    )
    @Test fun digitalFacesLandscape() = sheet(
        "digital_faces_landscape", 444, 205, 2,
        NightDigitalStyle.entries.map { model().copy(digitalStyle = it, mode = NightClockMode.DIGITAL) },
    )
    @Test fun dials() = sheet("dials", 444, 205, 2, NightDialStyle.entries.map { model().copy(dialStyle = it) })
    @Test fun dialsNoNames() = sheet("dials_no_names", 444, 205, 2, NightDialStyle.entries.map { model().copy(dialStyle = it, name = null, hijri = null, date = null) })
    @Test fun dialsUpright() = sheet("dials_upright", 235, 510, 4, NightDialStyle.entries.map { model().copy(dialStyle = it, mode = NightClockMode.ANALOG) })
    @Test fun colours() = sheet("colours", 444, 205, 2, NightColor.entries.map { model().copy(color = it, dialStyle = NightDialStyle.entries[it.ordinal % 4]) })
    @Test fun coloursUpright() = sheet("colours_upright", 156, 340, 6, NightColor.entries.map { model().copy(color = it, digitalStyle = NightDigitalStyle.entries[it.ordinal % 5]) })

    @Test fun landscapeSecondsHand() = shot("landscape_seconds", 892, 412, model().copy(secondsHand = true))
    @Test fun analogClockSeconds() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.size(300.dp).background(Color(0xFF0B1222))) {
                app.noor.ui.components.AnalogClock(java.time.ZonedDateTime.now(), 280.dp, Color.White, minimal = false, showSeconds = true)
            }
        }
        save("analog_clock_seconds")
    }
    @Test fun portraitBatteryLow() = shot("portrait_battery_low", 412, 892, model(), Battery(12, false))
    @Test fun portrait() = shot("portrait", 412, 892, model())
    @Test fun landscapeAnalog() = shot("landscape_analog", 892, 412, model())
    @Test fun landscapeLongName() = shot("landscape_long_name", 892, 412, model(nameIndex = 84))
    @Test fun portraitUrdu() = shot("portrait_urdu", 412, 892, model("ur", 0).copy(translation = "سن لو! اللہ کی یاد ہی میں دلوں کا چین ہے", translationFont = QuoteFont.NASTALIQ, translationRtl = true))
}

/** A fixed Night Clock for off-device renders: 3:47 AM in Isha, with a short reminder. */
internal fun sampleNightClock(lang: String = "en", nameIndex: Int = 46) = NightClock(
    time = "3:47", hourText = "03", minuteText = "47", amPm = "AM", hour = 3, minute = 47,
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
    dialNumerals = listOf("١٢", "١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩", "١٠", "١١"),
    rtl = false, amoled = true, epochMinute = 0,
)
