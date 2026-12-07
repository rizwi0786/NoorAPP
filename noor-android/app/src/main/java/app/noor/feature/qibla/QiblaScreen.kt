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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
                QiblaContent(Qibla.bearing(loc.latitude, loc.longitude).toFloat(), compass.heading, compass.unsure, compass.available, loc.label, Qibla.distanceKm(loc.latitude, loc.longitude).roundToInt())
            }
        }
    }
}

/**
 * @param bearing the Qibla, degrees from true north.
 * @param heading where the phone's top points, or null while there is no reading.
 * @param distanceKm how far the Kaaba is, or null to leave it out.
 */
@Composable
internal fun QiblaContent(bearing: Float, heading: Float?, unsure: Boolean, available: Boolean, place: String, distanceKm: Int? = null) {
    val lang = currentLanguage()
    val gold = Noor.colors.gold
    val turn = heading?.let { Qibla.turn(it.toDouble(), bearing.toDouble()).toFloat() }
    val facing = turn != null && abs(turn) <= FACING_WITHIN
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(facing) { if (facing) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    fun digits(x: Int) = TimeFmt.digits(x.toString(), lang)

    if (place.isNotBlank()) {
        Text(stringResource(R.string.qibla_from, place), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
    }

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
    val measurer = rememberTextMeasurer()
    val labels = DialLabels(
        listOf(stringResource(R.string.qibla_n), stringResource(R.string.qibla_e), stringResource(R.string.qibla_s), stringResource(R.string.qibla_w)),
        MaterialTheme.typography.labelLarge, ::digits,
    )
    Canvas(
        Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f).semantics { contentDescription = status },
    ) {
        dial(heading ?: 0f, bearing, facing, gold, ink, muted, emerald, dark, measurer, labels)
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
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Stat(stringResource(R.string.qibla_title), digits(bearing.roundToInt() % 360) + "°", gold, Modifier.weight(1f))
            Divider()
            Stat(stringResource(R.string.qibla_stat_heading), heading?.let { digits(it.roundToInt() % 360) + "°" } ?: "–", if (facing) emerald else ink, Modifier.weight(1f))
            if (distanceKm != null) {
                Divider()
                val km = TimeFmt.digits(String.format(java.util.Locale.US, "%,d", distanceKm), lang)
                Stat(stringResource(R.string.qibla_stat_distance), stringResource(R.string.qibla_km, km), ink, Modifier.weight(1.25f))
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    InfoNote(stringResource(R.string.qibla_note), icon = Icons.Rounded.Info)
}

@Composable
private fun Stat(label: String, value: String, tint: Color, modifier: Modifier) {
    Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = tint, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Divider() = Box(Modifier.width(1.dp).height(30.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)))

/** What is written round the dial: north, east, south, west, the style to write in, and the digits of the language. */
private class DialLabels(val cardinals: List<String>, val style: TextStyle, val digits: (Int) -> String)

/**
 * The dial turns with the phone so that its north stays north. The Kaaba sits on it at [bearing], at
 * the end of the needle, and stays upright however the dial is turned. The mark at the top is fixed:
 * it is where the top of the phone is aimed.
 */
private fun DrawScope.dial(
    heading: Float, bearing: Float, facing: Boolean, gold: Color, ink: Color, muted: Color, emerald: Color, dark: Color,
    measurer: TextMeasurer, labels: DialLabels,
) {
    val r = size.minDimension / 2f
    val c = center
    val u = r / 160f
    val bezel = 146f * u
    val tint = if (facing) emerald else gold
    val red = Color(0xFFE5625A)
    /** A point at [deg] clockwise from the top of the screen, [radius] from the middle. */
    fun at(deg: Float, radius: Float): Offset {
        val a = Math.toRadians(deg.toDouble())
        return Offset(c.x + radius * sin(a).toFloat(), c.y - radius * cos(a).toFloat())
    }

    // The face and its rim.
    drawCircle(ink.copy(alpha = 0.035f), bezel, c)
    drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = if (facing) 0.22f else 0.10f), Color.Transparent), c, bezel), bezel, c)
    drawCircle(tint.copy(alpha = 0.22f), bezel + 6f * u, c, style = Stroke(1f * u))
    drawCircle(
        Brush.sweepGradient(listOf(tint, tint.copy(alpha = 0.40f), tint, tint.copy(alpha = 0.40f), tint), c),
        bezel, c, style = Stroke((if (facing) 4f else 3f) * u),
    )
    drawCircle(muted.copy(alpha = 0.28f), 100f * u, c, style = Stroke(1f * u))

    rotate(-heading, c) {
        for (deg in 0 until 360 step 2) {
            val len = when { deg % 30 == 0 -> 15f; deg % 10 == 0 -> 10f; else -> 5f }
            rotate(deg.toFloat(), c) {
                drawLine(
                    when { deg == 0 -> red; deg % 30 == 0 -> ink.copy(alpha = 0.85f); deg % 10 == 0 -> ink.copy(alpha = 0.55f); else -> muted.copy(alpha = 0.40f) },
                    Offset(c.x, c.y - bezel + 4f * u), Offset(c.x, c.y - bezel + (4f + len) * u),
                    strokeWidth = (if (deg % 30 == 0) 2f else 1f) * u, cap = StrokeCap.Round,
                )
            }
        }
        // The rose: eight points, each lit on one side, with north in red.
        fun point(deg: Float, len: Float, half: Float, lit: Color, shade: Color) = rotate(deg, c) {
            drawPath(Path().apply { moveTo(c.x, c.y - len); lineTo(c.x - half, c.y - half); lineTo(c.x, c.y); close() }, lit)
            drawPath(Path().apply { moveTo(c.x, c.y - len); lineTo(c.x + half, c.y - half); lineTo(c.x, c.y); close() }, shade)
        }
        for (deg in 45 until 360 step 90) point(deg.toFloat(), 38f * u, 7f * u, ink.copy(alpha = 0.16f), ink.copy(alpha = 0.07f))
        for (deg in 90 until 360 step 90) point(deg.toFloat(), 58f * u, 9f * u, ink.copy(alpha = 0.30f), ink.copy(alpha = 0.13f))
        point(0f, 58f * u, 9f * u, red, red.copy(alpha = 0.55f))
    }

    // The letters and numbers stay upright, so they can be read whichever way the phone is turned.
    val wordy = labels.cardinals.any { it.length > 1 }
    for (deg in 0 until 360 step 30) {
        val cardinal = deg % 90 == 0
        val text = if (cardinal) labels.cardinals[deg / 90] else labels.digits(deg)
        val px = (if (!cardinal) 10.5f else if (wordy) 11.5f else 16f) * u
        val layout = measurer.measure(
            text, labels.style.copy(fontSize = px.toSp(), lineHeight = (px * 1.25f).toSp(), fontWeight = if (cardinal) FontWeight.Bold else FontWeight.Medium),
            maxLines = 1,
        )
        val p = at(deg - heading, 115f * u)
        drawText(
            layout, if (deg == 0) red else if (cardinal) ink else muted,
            topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f),
        )
    }

    // The Qibla: a needle from the middle, a bead on the rim, and the Kaaba between them.
    rotate(bearing - heading, c) {
        drawPath(Path().apply { moveTo(c.x, c.y - 62f * u); lineTo(c.x - 4.5f * u, c.y - 8f * u); lineTo(c.x + 4.5f * u, c.y - 8f * u); close() }, tint)
        drawLine(tint.copy(alpha = 0.55f), Offset(c.x, c.y - 129f * u), Offset(c.x, c.y - bezel), strokeWidth = 1.5f * u)
        drawCircle(dark, 6.5f * u, Offset(c.x, c.y - bezel))
        drawCircle(tint, 4.5f * u, Offset(c.x, c.y - bezel))
    }
    val k = at(bearing - heading, 81f * u)
    drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.40f), Color.Transparent), k, 34f * u), 34f * u, k)
    drawCircle(dark, 20f * u, k)
    drawCircle(tint.copy(alpha = 0.16f), 20f * u, k)
    drawCircle(tint, 20f * u, k, style = Stroke(1.8f * u))
    kaaba(k, 27f * u, gold)

    // The middle, and the fixed mark at the top.
    drawCircle(dark, 10f * u, c)
    drawCircle(tint, 6.5f * u, c)
    drawCircle(dark, 2.2f * u, c)
    val mark = Path().apply {
        moveTo(c.x, c.y - bezel - 2f * u); lineTo(c.x - 9f * u, c.y - r + 1f * u); lineTo(c.x + 9f * u, c.y - r + 1f * u); close()
    }
    drawPath(mark, if (facing) emerald else ink)
}

/**
 * The Kaaba as a small cube seen from a corner: the black cloth, its gold band and the door.
 * [o] is its middle and [s] its height.
 */
internal fun DrawScope.kaaba(o: Offset, s: Float, gold: Color) {
    fun p(x: Float, y: Float) = Offset(o.x + x * s, o.y + y * s)
    fun quad(a: Offset, b: Offset, c: Offset, d: Offset, color: Color) =
        drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }, color)
    val top = p(0f, -0.50f)
    val left = p(-0.44f, -0.28f)
    val right = p(0.44f, -0.28f)
    val front = p(0f, -0.06f)
    val h = 0.56f * s
    fun down(pt: Offset, part: Float) = Offset(pt.x, pt.y + h * part)
    fun along(part: Float) = Offset(front.x + (right.x - front.x) * part, front.y + (right.y - front.y) * part)

    quad(top, right, front, left, Color(0xFF3B352B))
    quad(left, front, down(front, 1f), down(left, 1f), Color(0xFF1C1812))
    quad(front, right, down(right, 1f), down(front, 1f), Color(0xFF0B0907))
    // The band of the cloth, a little darker on the shaded wall.
    quad(down(left, 0.20f), down(front, 0.20f), down(front, 0.34f), down(left, 0.34f), gold)
    quad(down(front, 0.20f), down(right, 0.20f), down(right, 0.34f), down(front, 0.34f), gold.copy(alpha = 0.78f))
    // The door.
    quad(down(along(0.32f), 0.52f), down(along(0.62f), 0.52f), down(along(0.62f), 1f), down(along(0.32f), 1f), gold.copy(alpha = 0.92f))
    val edge = Stroke(s * 0.035f)
    drawPath(
        Path().apply {
            moveTo(top.x, top.y); lineTo(right.x, right.y); down(right, 1f).let { lineTo(it.x, it.y) }; down(front, 1f).let { lineTo(it.x, it.y) }
            down(left, 1f).let { lineTo(it.x, it.y) }; lineTo(left.x, left.y); close()
        },
        gold.copy(alpha = 0.75f), style = edge,
    )
    drawLine(gold.copy(alpha = 0.45f), left, front, strokeWidth = s * 0.03f)
    drawLine(gold.copy(alpha = 0.45f), front, right, strokeWidth = s * 0.03f)
    drawLine(gold.copy(alpha = 0.45f), front, down(front, 1f), strokeWidth = s * 0.03f)
}

/** The Kaaba mark on its own, for cards and buttons. */
@Composable
fun KaabaIcon(modifier: Modifier = Modifier) {
    val gold = Noor.colors.gold
    Canvas(modifier) { kaaba(center, size.minDimension, gold) }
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
            ) { KaabaIcon(Modifier.size(30.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.qibla_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.qibla_home_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Noor.colors.gold)
        }
    }
}
