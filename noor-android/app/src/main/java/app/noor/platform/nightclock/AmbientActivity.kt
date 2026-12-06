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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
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
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.NightClockMode
import app.noor.domain.model.NightColor
import app.noor.platform.wallpaper.LockOverlayBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Ambient mode: the Night Clock full screen while NOOR is open. Keeps the screen on only while this
 * window is visible (no wake lock), keeps the brightness the user chose, hides the system bars, and closes itself when
 * the battery is low and the phone is not charging. Tap to show the controls: Dimmer, Brighter,
 * Face (next clock face for the way the phone is held), Colour (next colour) and Exit.
 */
@OptIn(ExperimentalLayoutApi::class)
@AndroidEntryPoint
class AmbientActivity : ComponentActivity() {

    @Inject lateinit var builder: LockOverlayBuilder
    @Inject lateinit var settings: SettingsRepository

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
        // Until the user picks a level the clock keeps the brightness the phone already has: the look it
        // opens with stays, instead of sinking to a fixed dim level a moment later.
        val start = prefs.getInt(KEY_LEVEL, LEVELS.lastIndex).coerceIn(LEVELS.indices)
        applyBrightness(start)

        setContent {
            // The clock is rebuilt as soon as an option changes (here or in the app), not only each minute.
            val aod by remember { settings.settings.map { it.aod }.distinctUntilChanged() }.collectAsState(initial = null)
            val model by rememberNightClock(builder, key = aod)
            val scope = rememberCoroutineScope()
            var level by remember { mutableIntStateOf(start) }
            // The controls show for a few seconds at the start, so Dimmer and Brighter are found.
            var controls by remember { mutableStateOf(true) }
            var touch by remember { mutableIntStateOf(0) }
            LaunchedEffect(touch) { if (controls) { delay(5_000); controls = false } }
            LaunchedEffect(Unit) {
                while (true) {
                    if (batteryLow()) finish()
                    delay(60_000)
                }
            }
            fun set(l: Int) { level = l; applyBrightness(l); prefs.edit().putInt(KEY_LEVEL, l).apply(); touch++ }

            BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { controls = !controls; touch++ }) {
                // Same test as the face itself, so "Face" changes the clock that is showing.
                val sideways = maxWidth > maxHeight * 1.15f
                fun nextFace() {
                    touch++
                    scope.launch {
                        settings.updateAod { p ->
                            val analog = when (p.mode) { NightClockMode.AUTO -> sideways; NightClockMode.DIGITAL -> false; NightClockMode.ANALOG -> true }
                            if (analog) p.copy(dialStyle = p.dialStyle.next()) else p.copy(digitalStyle = p.digitalStyle.next())
                        }
                    }
                }
                fun nextColour() { touch++; scope.launch { settings.updateAod { it.copy(color = it.color.next()) } } }

                NightClockFace(model, Modifier.fillMaxSize(), dim = LEVELS[level].text)
                AnimatedVisibility(controls, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                    FlowRow(
                        Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        val accent = (aod?.color ?: NightColor.GOLD).palette().accent
                        val colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = accent)
                        OutlinedButton(onClick = { set((level - 1).coerceAtLeast(0)) }, enabled = level > 0, colors = colors) { Text(stringResource(R.string.nc_dimmer)) }
                        OutlinedButton(onClick = { set((level + 1).coerceAtMost(LEVELS.lastIndex)) }, enabled = level < LEVELS.lastIndex, colors = colors) { Text(stringResource(R.string.nc_brighter)) }
                        OutlinedButton(onClick = { nextFace() }, colors = colors) { Text(stringResource(R.string.nc_next_face)) }
                        OutlinedButton(onClick = { nextColour() }, colors = colors) { Text(stringResource(R.string.nc_color)) }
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

    private inline fun <reified T : Enum<T>> T.next(): T = enumValues<T>().let { it[(ordinal + 1) % it.size] }

    private companion object {
        const val KEY_LEVEL = "brightness_level_v2"
        const val LOW_BATTERY_PERCENT = 15
        /** Darkest → brightest. The last one follows the system brightness. */
        val LEVELS = listOf(
            Level(0.01f, 0.55f),
            Level(0.06f, 0.8f),
            Level(0.2f, 1f),
            Level(0.45f, 1f),
            Level(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, 1f),
        )
    }
}
