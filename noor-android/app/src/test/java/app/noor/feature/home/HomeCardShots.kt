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
import app.noor.domain.model.CurrentPrayer
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import app.noor.domain.prayer.TrackerDay
import app.noor.feature.prayer.PrayerDayChips
import app.noor.feature.prayer.PrayerTrackerCard
import app.noor.feature.prayer.StreakBadge
import app.noor.feature.prayer.TrackerNote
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
 * Home's prayer chips with the streak, and its "Your lock screen" card at normal and large font
 * sizes (the phone preview is a grey stand-in). Run with -Pnoor.shots=true; PNGs go to app/build/nightclock-shots.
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
                        // The prayer tracker: a run to keep with Asr under way, then a first day, then large type.
                        val now = java.time.ZonedDateTime.now()
                        val times = listOf(
                            PrayerName.FAJR to -540L, PrayerName.DHUHR to -180L, PrayerName.ASR to -30L, PrayerName.MAGHRIB to 72L, PrayerName.ISHA to 180L,
                        ).map { (name, minutes) -> PrayerTime(name, now.plusMinutes(minutes)) }
                        val day = TrackerDay(now.toLocalDate(), times, setOf(PrayerName.FAJR, PrayerName.DHUHR), 12)
                        val asr = CurrentPrayer(PrayerName.ASR, times[2].time, times[3].time)
                        val lang = app.noor.ui.util.currentLanguage()
                        // Home's five prayer chips with the streak under them. (The ongoing-prayer card above them is
                        // left out: its light type makes this renderer draw every later weight too thin.)
                        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StreakBadge(0, lang, {}); StreakBadge(1, lang, {}); StreakBadge(12, lang, {}); StreakBadge(128, lang, {})
                        }
                        // Last here, as its light type makes this renderer draw later weights too thin.
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrayerDayChips(times, day, now, lang, asr) {}
                            TrackerNote(day, now, lang)
                        }
                        val fresh = day.copy(prayed = emptySet(), streak = 0)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrayerDayChips(times, fresh, now, lang, asr) {}
                            TrackerNote(fresh, now, lang)
                        }
                        CompositionLocalProvider(LocalDensity provides Density(d.density, 1.3f)) {
                            val full = day.copy(prayed = app.noor.domain.prayer.PrayerStreak.FIVE, streak = 128)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                PrayerDayChips(times, full, now, lang, asr) {}
                                TrackerNote(full, now, lang)
                            }
                        }
                        for ((scale, set) in listOf(1f to true, 1f to false, 1.3f to true)) {
                            CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
                                LockScreenCard(wallpapers.first().takeIf { set }, wallpapers.last().takeIf { set }, {}, {}, {}, {}) {
                                    Box(Modifier.width(132.dp).aspectRatio(9f / 19.5f).clip(RoundedCornerShape(22.dp)).background(Color(0xFF26333A)))
                                }
                                // The prayer-alert switch, on and off.
                                PrayerAlertsCard(checked = set) {}
                            }
                        }
                        PrayerTrackerCard(day, now, lang, asr) {}
                        app.noor.feature.prayer.CurrentPrayerHero(asr, now, lang, compact = true, done = 2)
                        app.noor.feature.prayer.CurrentPrayerHero(asr, now, lang, compact = true, done = 5)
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

    @Test @Config(qualifiers = "en-w412dp-h2800dp-xhdpi") fun english() = shot("home_card_en")
    @Test @Config(qualifiers = "ur-w360dp-h2800dp-xhdpi") fun urduSmallPhone() = shot("home_card_ur")
}
