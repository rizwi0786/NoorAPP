package app.noor.feature.qibla

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.noor.R
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.LocationSnapshot
import app.noor.domain.prayer.Qibla
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.NoorTopBar
import app.noor.ui.theme.Noor
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.currentLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

@HiltViewModel
class QiblaViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    /** The saved prayer location: the Qibla is worked out from it, so nothing new is asked for. */
    val location: StateFlow<LocationSnapshot?> =
        settings.settings.map { it.location }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Where the phone's top edge points, in degrees from true north, and how sure the compass is. */
private class Compass(val heading: Float?, val unsure: Boolean, val available: Boolean)

/**
 * Listens to the phone's compass while the screen is shown. The reading is corrected from magnetic to
 * true north for the place ([lat], [lng]) and smoothed a little, so the dial does not tremble.
 */
@Composable
private fun rememberCompass(lat: Double, lng: Double): Compass {
    val context = LocalContext.current
    val view = LocalView.current
    val manager = remember { context.getSystemService(SensorManager::class.java) }
    val sensor = remember {
        manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: manager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
    }
    var heading by remember { mutableStateOf<Float?>(null) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
    val declination = remember(lat, lng) {
        runCatching { GeomagneticField(lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis()).declination }.getOrDefault(0f)
    }
    DisposableEffect(sensor, declination) {
        if (manager == null || sensor == null) return@DisposableEffect onDispose {}
        val matrix = FloatArray(9)
        val turned = FloatArray(9)
        val angles = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (e.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) return
                SensorManager.getRotationMatrixFromVector(matrix, e.values)
                // The screen may be turned sideways: the top edge is then another axis of the phone.
                val (x, y) = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(matrix, x, y, turned)
                SensorManager.getOrientation(turned, angles)
                val now = ((Math.toDegrees(angles[0].toDouble()).toFloat() + declination) % 360f + 360f) % 360f
                val before = heading
                heading = if (before == null) now else {
                    val step = ((now - before + 540f) % 360f) - 180f
                    ((before + step * 0.18f) % 360f + 360f) % 360f
                }
            }

            override fun onAccuracyChanged(s: Sensor, a: Int) {
                if (s.type == Sensor.TYPE_MAGNETIC_FIELD) accuracy = a
            }
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        // Only for its accuracy reports: they say when the compass needs the figure-of-8 movement.
        manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL) }
        onDispose { manager.unregisterListener(listener) }
    }
    return Compass(heading, accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW, sensor != null)
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun QiblaScreen(onBack: () -> Unit, vm: QiblaViewModel = hiltViewModel()) {
    val location by vm.location.collectAsStateWithLifecycle()
    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.qibla_title), onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val loc = location
            if (loc == null) {
                InfoNote(stringResource(R.string.qibla_no_location), icon = Icons.Rounded.Info)
            } else {
                val compass = rememberCompass(loc.latitude, loc.longitude)
                QiblaContent(Qibla.bearing(loc.latitude, loc.longitude).toFloat(), compass.heading, compass.unsure, compass.available, loc.label)
            }
        }
    }
}

/**
 * @param bearing the Qibla, degrees from true north.
 * @param heading where the phone's top points, or null while there is no reading.
 */
@Composable
internal fun QiblaContent(bearing: Float, heading: Float?, unsure: Boolean, available: Boolean, place: String) {
    val lang = currentLanguage()
    val gold = Noor.colors.gold
    val turn = heading?.let { Qibla.turn(it.toDouble(), bearing.toDouble()).toFloat() }
    val facing = turn != null && abs(turn) <= FACING_WITHIN
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(facing) { if (facing) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    fun digits(x: Int) = TimeFmt.digits(x.toString(), lang)

    if (place.isNotBlank()) Text(stringResource(R.string.qibla_from, place), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(digits(bearing.roundToInt() % 360) + "°", style = MaterialTheme.typography.displaySmall, color = gold)
    Text(stringResource(R.string.qibla_bearing, digits(bearing.roundToInt() % 360)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(16.dp))

    val status = when {
        !available -> stringResource(R.string.qibla_no_sensor)
        turn == null -> ""
        facing -> stringResource(R.string.qibla_facing)
        turn > 0 -> stringResource(R.string.qibla_turn_right, digits(abs(turn).roundToInt()))
        else -> stringResource(R.string.qibla_turn_left, digits(abs(turn).roundToInt()))
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val emerald = MaterialTheme.colorScheme.primary
    val dark = MaterialTheme.colorScheme.surface
    Canvas(
        Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f).semantics { contentDescription = status },
    ) {
        dial(heading ?: 0f, bearing, facing, gold, ink, muted, emerald, dark)
    }
    Spacer(Modifier.height(14.dp))
    Text(
        status, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center,
        color = if (facing) emerald else ink,
    )
    Spacer(Modifier.height(6.dp))
    if (available) {
        Text(
            stringResource(if (unsure) R.string.qibla_calibrate else R.string.qibla_hold_flat),
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = if (unsure) Noor.colors.warning else muted,
        )
    }
    Spacer(Modifier.height(18.dp))
    InfoNote(stringResource(R.string.qibla_note), icon = Icons.Rounded.Info)
}

/** The dial turns with the phone so that its north stays north; the Kaaba mark sits on it at [bearing]. */
private fun DrawScope.dial(heading: Float, bearing: Float, facing: Boolean, gold: Color, ink: Color, muted: Color, emerald: Color, dark: Color) {
    val r = size.minDimension / 2f
    val c = center
    val u = r / 160f
    val rim = r - 22f * u
    // The fixed pointer: what the top of the phone is aimed at.
    val pointer = Path().apply {
        moveTo(c.x, c.y - r + 20f * u); lineTo(c.x - 9f * u, c.y - r + 2f * u); lineTo(c.x + 9f * u, c.y - r + 2f * u); close()
    }
    drawPath(pointer, if (facing) emerald else ink)
    drawCircle(if (facing) emerald.copy(alpha = 0.10f) else Color.Transparent, rim, c)
    drawCircle(if (facing) emerald else gold.copy(alpha = 0.55f), rim, c, style = Stroke((if (facing) 3.5f else 2f) * u))

    rotate(-heading, c) {
        for (deg in 0 until 360 step 5) {
            val major = deg % 30 == 0
            rotate(deg.toFloat(), c) {
                drawLine(
                    if (major) ink.copy(alpha = 0.8f) else muted.copy(alpha = 0.45f),
                    Offset(c.x, c.y - rim + 5f * u), Offset(c.x, c.y - rim + (if (major) 19f else 11f) * u),
                    strokeWidth = (if (major) 2f else 1.2f) * u, cap = StrokeCap.Round,
                )
            }
        }
        // North: a small solid arrowhead inside the rim.
        val north = Path().apply {
            moveTo(c.x, c.y - rim + 24f * u); lineTo(c.x - 7f * u, c.y - rim + 40f * u); lineTo(c.x + 7f * u, c.y - rim + 40f * u); close()
        }
        drawPath(north, Color(0xFFE5625A))
        // The Qibla: a line from the middle and the Kaaba at its end.
        rotate(bearing, c) {
            val tint = if (facing) emerald else gold
            drawLine(tint, c, Offset(c.x, c.y - rim + 64f * u), strokeWidth = 3.5f * u, cap = StrokeCap.Round)
            val s = 34f * u
            val top = c.y - rim + 26f * u
            drawRoundRect(Color(0xFF14110B), Offset(c.x - s / 2, top), Size(s, s), CornerRadius(4f * u))
            drawRect(tint, Offset(c.x - s / 2, top + s * 0.24f), Size(s, s * 0.14f))
            drawRoundRect(tint, Offset(c.x - s / 2, top), Size(s, s), CornerRadius(4f * u), style = Stroke(1.6f * u))
        }
    }
    drawCircle(dark, 9f * u, c)
    drawCircle(if (facing) emerald else gold, 6f * u, c)
}

/** The Qibla counts as faced within this many degrees either side. */
private const val FACING_WITHIN = 3f

/** Home's and the Prayer page's way in to the compass. */
@Composable
fun QiblaCard(onOpen: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onOpen, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Noor.colors.gold.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Explore, null, tint = Noor.colors.gold, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.qibla_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.qibla_home_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Noor.colors.gold)
        }
    }
}
