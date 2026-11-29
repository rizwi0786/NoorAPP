package app.noor.platform.nightclock

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.noor.R
import app.noor.platform.wallpaper.LockOverlayBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import javax.inject.Inject

/**
 * Ambient mode: the Night Clock full screen while NOOR is open. Keeps the screen on only while this
 * window is visible (no wake lock), dims the display, hides the system bars, and closes itself when
 * the battery is low and the phone is not charging. Tap to show Dimmer / Brighter / Exit.
 */
@AndroidEntryPoint
class AmbientActivity : ComponentActivity() {

    @Inject lateinit var builder: LockOverlayBuilder

    private val prefs by lazy { getSharedPreferences("noor_ambient", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // If the screen is switched off and on again, the clock shows over the lock screen (like a
        // bedside clock app). Nothing is unlocked by this: leaving returns to the lock screen.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) setShowWhenLocked(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val start = prefs.getInt(KEY_LEVEL, 1).coerceIn(LEVELS.indices)
        applyBrightness(start)

        setContent {
            val model by rememberNightClock(builder)
            var level by remember { mutableIntStateOf(start) }
            var controls by remember { mutableStateOf(false) }
            var touch by remember { mutableIntStateOf(0) }
            LaunchedEffect(touch) { if (controls) { delay(5_000); controls = false } }
            LaunchedEffect(Unit) {
                while (true) {
                    if (batteryLow()) finish()
                    delay(60_000)
                }
            }
            fun set(l: Int) { level = l; applyBrightness(l); prefs.edit().putInt(KEY_LEVEL, l).apply(); touch++ }

            Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { controls = !controls; touch++ }) {
                NightClockFace(model, Modifier.fillMaxSize(), dim = LEVELS[level].text)
                AnimatedVisibility(controls, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                    Row(Modifier.navigationBarsPadding().padding(bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE3C27A))
                        OutlinedButton(onClick = { set((level - 1).coerceAtLeast(0)) }, enabled = level > 0, colors = colors) { Text(stringResource(R.string.nc_dimmer)) }
                        OutlinedButton(onClick = { set((level + 1).coerceAtMost(LEVELS.lastIndex)) }, enabled = level < LEVELS.lastIndex, colors = colors) { Text(stringResource(R.string.nc_brighter)) }
                        OutlinedButton(onClick = { finish() }, colors = colors) { Text(stringResource(R.string.nc_exit)) }
                    }
                }
            }
        }
    }

    private fun applyBrightness(level: Int) {
        window.attributes = window.attributes.apply { screenBrightness = LEVELS[level].screen }
    }

    private fun batteryLow(): Boolean {
        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        return !plugged && level >= 0 && level * 100 / scale < LOW_BATTERY_PERCENT
    }

    private data class Level(val screen: Float, val text: Float)

    private companion object {
        const val KEY_LEVEL = "brightness_level"
        const val LOW_BATTERY_PERCENT = 15
        /** Darkest → brightest. The last one follows the system brightness. */
        val LEVELS = listOf(
            Level(0.01f, 0.55f),
            Level(0.06f, 0.8f),
            Level(0.2f, 1f),
            Level(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, 1f),
        )
    }
}
