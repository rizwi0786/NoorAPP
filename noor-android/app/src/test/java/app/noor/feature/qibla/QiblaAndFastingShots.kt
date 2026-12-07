package app.noor.feature.qibla

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.noor.domain.model.CurrentPrayer
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import app.noor.domain.model.ThemeMode
import app.noor.domain.prayer.FastTimes
import app.noor.domain.prayer.TrackerDay
import app.noor.feature.prayer.FastingCard
import app.noor.feature.prayer.PrayerDayChips
import app.noor.feature.prayer.StreakBadge
import app.noor.feature.prayer.TrackerNote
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
 * The Qibla compass (off the Qibla, then facing it) and Ramadan mode's fasting card, in the dark and
 * the light theme. Run with -Pnoor.shots=true; PNGs go to app/build/nightclock-shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class QiblaAndFastingShots {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private fun shot(name: String, theme: ThemeMode, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            NoorTheme(theme) {
                Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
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

    @Composable0 private fun Fasting(lang: String) {
        val now = java.time.ZonedDateTime.now().withHour(14).withMinute(5).withSecond(20)
        val today = now.toLocalDate()
        val days = (0L until 30L).map { today.minusDays(11).plusDays(it) }
        FastingCard(
            FastTimes(now.withHour(5).withMinute(12), now.withHour(18).withMinute(21), fasting = true), now, lang,
            if (lang == "ur") "رمضان" else "Ramadan", days, days.take(11).toSet() - days[4],
        ) {}
        val times = listOf(PrayerName.FAJR to -540L, PrayerName.DHUHR to -110L, PrayerName.ASR to 100L, PrayerName.MAGHRIB to 256L, PrayerName.ISHA to 330L)
            .map { (n, m) -> PrayerTime(n, now.plusMinutes(m)) }
        val day = TrackerDay(today, times, setOf(PrayerName.FAJR), 12)
        StreakBadge(12, lang, {})
        PrayerDayChips(times, day, now, lang, CurrentPrayer(PrayerName.DHUHR, times[1].time, times[2].time)) {}
        TrackerNote(day, now, lang)
        QiblaCard {}
    }

    @Test @Config(qualifiers = "en-w360dp-h1100dp-xhdpi") fun qiblaTurning() = shot("qibla_turning", ThemeMode.DARK) { QiblaContent(266.6f, 231f, false, true, "New Delhi", 3812) }
    @Test @Config(qualifiers = "en-w360dp-h1100dp-xhdpi") fun qiblaFacing() = shot("qibla_facing", ThemeMode.DARK) { QiblaContent(266.6f, 265.4f, false, true, "New Delhi", 3812) }
    @Test @Config(qualifiers = "ur-w360dp-h1100dp-xhdpi") fun qiblaLightUrdu() = shot("qibla_light_ur", ThemeMode.LIGHT) { QiblaContent(266.6f, 300f, true, true, "نئی دہلی", 3812) }
    @Test @Config(qualifiers = "en-w360dp-h1100dp-xhdpi") fun fastingDark() = shot("fasting_dark", ThemeMode.DARK) { Fasting("en") }
    @Test @Config(qualifiers = "en-w360dp-h1100dp-xhdpi") fun fastingLight() = shot("fasting_light", ThemeMode.LIGHT) { Fasting("en") }
    @Test @Config(qualifiers = "ur-w360dp-h1100dp-xhdpi") fun fastingUrdu() = shot("fasting_ur", ThemeMode.DARK) { Fasting("ur") }
}

private typealias Composable0 = androidx.compose.runtime.Composable
