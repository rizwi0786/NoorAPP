package app.noor.feature.prayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import app.noor.ui.util.is24Hour
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.LocationMode
import app.noor.domain.model.NoorError
import app.noor.domain.model.PrayerName
import app.noor.domain.prayer.PrayerTimeCalculator
import app.noor.ui.components.EmptyState
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.LoadingState
import app.noor.ui.components.Pill
import app.noor.ui.components.SectionHeader
import app.noor.ui.components.TimeLabel
import app.noor.ui.theme.Noor
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.currentLanguage
import app.noor.ui.util.currentLocale
import app.noor.ui.util.label
import app.noor.ui.util.iconName
import app.noor.ui.util.stateRes
import app.noor.ui.util.titleRes
import app.noor.ui.util.rememberNow
import java.time.Duration

fun PrayerName.icon(): ImageVector = when (this) {
    PrayerName.FAJR -> Icons.Rounded.WbTwilight
    PrayerName.SUNRISE -> Icons.Rounded.WbSunny
    PrayerName.DHUHR -> Icons.Rounded.LightMode
    PrayerName.ASR -> Icons.Rounded.WbSunny
    PrayerName.MAGHRIB -> Icons.Rounded.WbTwilight
    PrayerName.ISHA -> Icons.Rounded.Bedtime
}

@Composable
fun PrayerScreen(onOpenSettings: () -> Unit, onChooseCity: () -> Unit, onOpenMosques: () -> Unit = {}, vm: PrayerViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var explained by remember { mutableStateOf(false) }
    val request = rememberLocationRequest(onGranted = { vm.useDeviceLocation() }, onDenied = { explained = true })
    val now by rememberNow(true)
    val lang = currentLanguage()

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.prayer_title), style = MaterialTheme.typography.headlineLarge)
                    Text(
                        TimeFmt.date(now, true, app.noor.domain.model.ClockNumerals.LOCALE, lang, currentLocale()) + "  ·  " +
                            TimeFmt.hijri(now.toLocalDate(), app.noor.domain.model.ClockNumerals.LOCALE, lang, currentLocale(), state.settings.clock.hijriOffsetDays, state.settings.clock.hijriCalendar),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Tune, stringResource(R.string.prayer_settings)) }
            }
        }

        when {
            state.loading -> item { LoadingState() }
            state.settings.location == null -> item {
                NoLocationCard(
                    locating = state.locating,
                    deniedExplained = explained || state.error == NoorError.PermissionDenied,
                    onUseLocation = { if (vm.hasLocationPermission()) vm.useDeviceLocation() else request() },
                    onChooseCity = onChooseCity,
                )
            }
            state.today == null -> item {
                EmptyState(stringResource(R.string.prayer_unavailable_title), stringResource(R.string.prayer_unavailable_body))
            }
            else -> {
                val today = state.today!!
                val current = PrayerTimeCalculator.currentPrayer(today, state.tomorrow, now.toInstant())
                item {
                    LocationCard(
                        label = state.settings.location!!.label,
                        mode = state.settings.location!!.mode,
                        method = stringResource(today.method.label()),
                        school = stringResource(today.asrSchool.label()),
                        locating = state.locating,
                        onRefresh = { vm.refresh() },
                        onChange = onChooseCity,
                    )
                }
                if (current != null) item { CurrentPrayerHero(current, now, lang) }
                item {
                    val day = app.noor.domain.prayer.PrayerStreak.day(now, today, state.yesterday, state.log)
                    PrayerTrackerCard(day, now, lang) { vm.togglePrayed(day.date, it) }
                }
                item { app.noor.feature.mosques.NearbyMosquesCard(onOpenMosques) }
                state.sun?.let { sun -> item { SunCard(sun, now, lang) } }
                item { SectionHeader(stringResource(R.string.prayer_today)) }
                items(today.times.size) { i ->
                    val p = today.times[i]
                    PrayerRow(
                        name = p.name,
                        isCurrent = current != null && current.name == p.name && current.start.toInstant() == p.time.toInstant(),
                        passed = p.time.isBefore(now),
                        offset = state.adjustments[p.name] ?: 0,
                        time = { TimeLabel(p.time, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
                    )
                }
                item {
                    InfoNote(
                        stringResource(R.string.prayer_disclaimer, stringResource(today.method.label())),
                        icon = Icons.Rounded.Info,
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun NoLocationCard(locating: Boolean, deniedExplained: Boolean, onUseLocation: () -> Unit, onChooseCity: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.LocationOn, null, tint = Noor.colors.gold, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.loc_why_title), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.loc_why_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (deniedExplained) {
            Spacer(Modifier.height(10.dp))
            InfoNote(stringResource(R.string.loc_denied_note))
        }
        Spacer(Modifier.height(16.dp))
        if (locating) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Noor.colors.gold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onUseLocation, enabled = !locating, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.MyLocation, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.loc_use_device))
            }
            OutlinedButton(onClick = onChooseCity, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.loc_choose_city))
            }
        }
    }
}

@Composable
private fun LocationCard(label: String, mode: LocationMode, method: String, school: String, locating: Boolean, onRefresh: () -> Unit, onChange: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (mode == LocationMode.DEVICE) Icons.Rounded.MyLocation else Icons.Rounded.LocationOn, null, tint = Noor.colors.gold)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(if (mode == LocationMode.DEVICE) R.string.loc_source_device else R.string.loc_source_manual),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (mode == LocationMode.DEVICE) {
                IconButton(onClick = onRefresh, enabled = !locating) { Icon(Icons.Rounded.Refresh, stringResource(R.string.cd_refresh_location)) }
            } else {
                IconButton(onClick = onChange) { Icon(Icons.Rounded.Search, stringResource(R.string.loc_choose_city)) }
            }
        }
        if (locating) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Noor.colors.gold)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(stringResource(R.string.prayer_calculated), container = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer)
            Pill(method)
            Pill(stringResource(R.string.asr_prefix, school))
        }
    }
}

/**
 * The ONGOING prayer: e.g. between Dhuhr and Asr it shows Dhuhr, its window (Dhuhr – Asr) and a
 * live timer counting down to the end of its time, with a progress ring.
 */
@Composable
fun CurrentPrayerHero(current: app.noor.domain.model.CurrentPrayer, now: java.time.ZonedDateTime, lang: String, compact: Boolean = false) {
    val remaining = current.remaining(now.toInstant())
    val progress = current.progress(now.toInstant())
    val gold = Noor.colors.gold
    val track = MaterialTheme.colorScheme.outlineVariant
    val label = stringResource(current.titleRes())
    val locale = currentLocale()
    val use24 = is24Hour(null)
    val range = if (current.upcoming) stringResource(R.string.prayer_starts, TimeFmt.shortTime(current.end, use24, lang, locale))
        else TimeFmt.shortTime(current.start, use24, lang, locale) + " – " + TimeFmt.shortTime(current.end, use24, lang, locale)
    val left = stringResource(if (current.upcoming) R.string.prayer_in else R.string.lock_left, TimeFmt.countdown(remaining, lang))
    GlassCard(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        contentDescription = "$label, $range, $left"
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (compact) 92.dp else 124.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val sw = size.minDimension * 0.07f
                    val arc = Size(size.width - sw, size.height - sw)
                    val tl = Offset(sw / 2, sw / 2)
                    drawArc(track, -90f, 360f, false, tl, arc, style = Stroke(sw))
                    drawArc(Brush.sweepGradient(listOf(gold.copy(alpha = 0.4f), gold)), -90f, 360f * progress, false, tl, arc, style = Stroke(sw, cap = StrokeCap.Round))
                }
                Icon(current.iconName.icon(), null, tint = gold, modifier = Modifier.size(if (compact) 30.dp else 40.dp))
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(gold))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(current.stateRes()).uppercase(), style = MaterialTheme.typography.labelSmall, color = gold)
                }
                Text(label, style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall)
                Text(range, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text(
                    left,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * Today's five prayers as circles to tick once prayed, with the run of complete days: the same
 * list as the home-screen widget. Before Fajr it is still yesterday's, so Isha can be ticked.
 */
@Composable
private fun PrayerTrackerCard(day: app.noor.domain.prayer.TrackerDay, now: java.time.ZonedDateTime, lang: String, onToggle: (PrayerName) -> Unit) {
    val gold = Noor.colors.gold
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (day.done >= day.times.size) stringResource(R.string.widget_tracker_done) else TimeFmt.digits(stringResource(R.string.widget_tracker_title, day.done), lang),
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            )
            if (day.streak > 0) {
                Icon(androidx.compose.material.icons.Icons.Rounded.LocalFireDepartment, null, tint = gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(TimeFmt.digits(stringResource(R.string.widget_streak, day.streak), lang), style = MaterialTheme.typography.labelLarge, color = gold)
            }
        }
        Text(
            stringResource(if (day.date == now.toLocalDate()) R.string.tracker_hint else R.string.tracker_yesterday),
            style = MaterialTheme.typography.bodySmall, color = muted,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            day.times.forEach { p ->
                val prayed = p.name in day.prayed
                val started = day.started(p, now)
                val label = stringResource(p.name.label())
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .toggleable(value = prayed, enabled = started, role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = { onToggle(p.name) })
                        .padding(vertical = 8.dp)
                        .semantics { contentDescription = label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    app.noor.ui.components.FitText(label, style = MaterialTheme.typography.labelMedium, color = if (started) ink else muted, minScale = 0.7f)
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape).then(
                            if (prayed) Modifier.background(gold)
                            else Modifier.border(if (started) 2.dp else 1.5.dp, if (started) ink.copy(alpha = 0.7f) else muted.copy(alpha = 0.35f), androidx.compose.foundation.shape.CircleShape),
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (prayed) Icon(androidx.compose.material.icons.Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerRow(name: PrayerName, isCurrent: Boolean, passed: Boolean, offset: Int, time: @Composable () -> Unit) {
    val gold = Noor.colors.gold
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isCurrent) gold.copy(alpha = 0.12f) else Noor.colors.cardSurface)
            .border(1.dp, if (isCurrent) gold.copy(alpha = 0.5f) else Noor.colors.cardBorder, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(name.icon(), null, tint = if (passed && !isCurrent) MaterialTheme.colorScheme.onSurfaceVariant else gold, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(name.label()),
                style = MaterialTheme.typography.titleMedium,
                color = if (passed && !isCurrent) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (!name.isPrayer) Text(stringResource(R.string.prayer_sunrise_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (offset != 0) {
            Pill(stringResource(R.string.offset_minutes, if (offset > 0) "+$offset" else "$offset"), container = Color.Transparent, content = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
        }
        if (isCurrent) {
            Pill(stringResource(R.string.lock_now), container = gold, content = MaterialTheme.colorScheme.surface)
            Spacer(Modifier.width(10.dp))
        }
        time()
    }
}


/** Sunrise → sunset arc with the sun's current position, solar noon and day length. */
@Composable
fun SunCard(sun: app.noor.domain.prayer.PrayerTimeCalculator.SunTimes, now: java.time.ZonedDateTime, lang: String) {
    val gold = Noor.colors.gold
    val track = MaterialTheme.colorScheme.outlineVariant
    val dayLen = Duration.between(sun.sunrise, sun.sunset)
    val progress = (Duration.between(sun.sunrise, now).seconds.toFloat() / dayLen.seconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    val isDay = now.isAfter(sun.sunrise) && now.isBefore(sun.sunset)
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.WbSunny, null, tint = gold, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.sun_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            val hours = dayLen.toMinutes() / 60; val mins = dayLen.toMinutes() % 60
            Text(stringResource(R.string.sun_day_length, TimeFmt.digits("${hours}h ${mins}m", lang)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        SunSky(sun, now, progress, isDay, gold)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.WbTwilight, null, tint = gold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.prayer_sunrise), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TimeLabel(sun.sunrise, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    when {
                        isDay -> stringResource(R.string.sun_until_sunset, TimeFmt.countdown(Duration.between(now, sun.sunset), lang))
                        now.isBefore(sun.sunrise) -> stringResource(R.string.sun_until_sunrise, TimeFmt.countdown(Duration.between(now, sun.sunrise), lang))
                        else -> stringResource(R.string.sun_solar_noon, TimeFmt.shortTime(sun.solarNoon, is24Hour(null), lang, currentLocale()))
                    },
                    style = MaterialTheme.typography.labelMedium, color = gold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.sun_sunset), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TimeLabel(sun.sunset, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Bedtime, null, tint = gold, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * A small sky scene: the sun travels a wide ELLIPTICAL path above the horizon by day (elapsed part
 * drawn in gold), and a shallow night path below it, where a crescent moon travels after sunset.
 * Sky colours follow the time: dawn, day, golden hour, dusk, night (with a few stars).
 */
@Composable
private fun SunSky(
    sun: app.noor.domain.prayer.PrayerTimeCalculator.SunTimes,
    now: java.time.ZonedDateTime,
    dayProgress: Float,
    isDay: Boolean,
    gold: Color,
) {
    // Night progress: last sunset → next sunrise (yesterday/tomorrow approximated by ±1 day).
    val nightProgress = when {
        isDay -> 0f
        now.isBefore(sun.sunrise) -> {
            val start = sun.sunset.minusDays(1)
            Duration.between(start, now).seconds.toFloat() / Duration.between(start, sun.sunrise).seconds.coerceAtLeast(1)
        }
        else -> {
            val end = sun.sunrise.plusDays(1)
            Duration.between(sun.sunset, now).seconds.toFloat() / Duration.between(sun.sunset, end).seconds.coerceAtLeast(1)
        }
    }.coerceIn(0f, 1f)
    // Sun altitude 0 (horizon) .. 1 (noon) for colour.
    val altitude = if (isDay) kotlin.math.sin(Math.PI * dayProgress).toFloat() else 0f
    val (skyTop, skyBottom) = when {
        !isDay -> Color(0xFF0B1630) to Color(0xFF1A2347)
        altitude < 0.25f -> Color(0xFF2E3A66) to Color(0xFFF0955A) // sunrise / golden hour
        altitude < 0.5f -> Color(0xFF2F6FA8) to Color(0xFFF3C78A)
        else -> Color(0xFF2E7FC2) to Color(0xFF9FD3F0)
    }
    val sunColor = androidx.compose.ui.graphics.lerp(Color(0xFFFF8A3D), Color(0xFFFFE9A8), (altitude * 1.6f).coerceIn(0f, 1f))

    Canvas(
        Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp)),
    ) {
        val w = size.width; val h = size.height
        val baseY = h * 0.72f
        val cx = w / 2f
        val rx = w / 2f - 22.dp.toPx()
        val ry = baseY - 18.dp.toPx()            // tall day ellipse
        val nightRy = (h - baseY) - 10.dp.toPx() // shallow night ellipse

        // Sky + ground
        drawRect(Brush.verticalGradient(listOf(skyTop.copy(alpha = 0.55f), skyBottom.copy(alpha = 0.45f)), endY = baseY), size = Size(w, baseY))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF071512).copy(alpha = 0.65f), Color(0xFF040B0A).copy(alpha = 0.8f)), startY = baseY, endY = h), topLeft = Offset(0f, baseY), size = Size(w, h - baseY))
        if (!isDay) {
            val stars = listOf(0.08f to 0.18f, 0.22f to 0.42f, 0.35f to 0.12f, 0.58f to 0.3f, 0.71f to 0.1f, 0.86f to 0.36f, 0.93f to 0.16f, 0.47f to 0.5f)
            stars.forEachIndexed { i, (fx, fy) -> drawCircle(Color.White.copy(alpha = if (i % 2 == 0) 0.75f else 0.45f), (if (i % 3 == 0) 1.6f else 1.1f).dp.toPx(), Offset(w * fx, baseY * fy)) }
        }

        // Paths: full day ellipse (dashed), elapsed day part (gold), night ellipse (faint dashes)
        val dayTl = Offset(cx - rx, baseY - ry); val daySize = Size(rx * 2, ry * 2)
        val nightTl = Offset(cx - rx, baseY - nightRy); val nightSize = Size(rx * 2, nightRy * 2)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
        drawArc(Color.White.copy(alpha = 0.35f), 180f, 180f, false, dayTl, daySize, style = Stroke(1.5.dp.toPx(), pathEffect = dash))
        drawArc(Color.White.copy(alpha = 0.16f), 0f, 180f, false, nightTl, nightSize, style = Stroke(1.2.dp.toPx(), pathEffect = dash))
        if (isDay && dayProgress > 0f) {
            drawArc(
                Brush.horizontalGradient(listOf(gold.copy(alpha = 0.15f), gold), startX = cx - rx, endX = cx - rx + 2 * rx * dayProgress.coerceAtLeast(0.05f)),
                180f, 180f * dayProgress, false, dayTl, daySize, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        // Horizon with a soft glow where the sun is near it
        drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, baseY), Offset(w, baseY), strokeWidth = 1.dp.toPx())
        // Sunrise / noon / sunset markers
        listOf(cx - rx, cx + rx).forEach { x -> drawCircle(Color.White.copy(alpha = 0.6f), 2.5.dp.toPx(), Offset(x, baseY)) }
        drawLine(Color.White.copy(alpha = 0.25f), Offset(cx, baseY - ry - 6.dp.toPx()), Offset(cx, baseY - ry + 6.dp.toPx()), strokeWidth = 1.dp.toPx())

        if (isDay) {
            val a = Math.PI * (1 - dayProgress)
            val p = Offset(cx + (rx * kotlin.math.cos(a)).toFloat(), baseY - (ry * kotlin.math.sin(a)).toFloat())
            // Halo, rays, disc
            drawCircle(Brush.radialGradient(listOf(sunColor.copy(alpha = 0.55f), sunColor.copy(alpha = 0f)), center = p, radius = 34.dp.toPx()), 34.dp.toPx(), p)
            for (k in 0 until 12) {
                val ang = k * Math.PI / 6
                val r0 = 13.dp.toPx(); val r1 = (if (k % 2 == 0) 19 else 16).dp.toPx()
                drawLine(
                    sunColor.copy(alpha = 0.7f),
                    Offset(p.x + (r0 * kotlin.math.cos(ang)).toFloat(), p.y + (r0 * kotlin.math.sin(ang)).toFloat()),
                    Offset(p.x + (r1 * kotlin.math.cos(ang)).toFloat(), p.y + (r1 * kotlin.math.sin(ang)).toFloat()),
                    strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round,
                )
            }
            drawCircle(Brush.radialGradient(listOf(Color.White, sunColor), center = p - Offset(2.dp.toPx(), 2.dp.toPx()), radius = 10.dp.toPx()), 9.dp.toPx(), p)
            // Light on the horizon under the sun when it is low
            if (altitude < 0.35f) {
                drawCircle(Brush.radialGradient(listOf(sunColor.copy(alpha = 0.35f * (1 - altitude / 0.35f)), Color.Transparent), center = Offset(p.x, baseY), radius = 60.dp.toPx()), 60.dp.toPx(), Offset(p.x, baseY))
            }
        } else {
            // Sun below the horizon (right → left along the night path); the moon shines in the sky above it.
            val a = -Math.PI * nightProgress
            val below = Offset(cx + (rx * kotlin.math.cos(a)).toFloat(), baseY - (nightRy * kotlin.math.sin(a)).toFloat())
            drawCircle(Color(0xFFFFB46B).copy(alpha = 0.35f), 5.dp.toPx(), below)
            val moon = Offset(cx + (rx * 0.85f * kotlin.math.cos(Math.PI * (1 - nightProgress))).toFloat(), baseY - (ry * 0.8f * kotlin.math.sin(Math.PI * (1 - nightProgress))).toFloat())
            drawCircle(Brush.radialGradient(listOf(Color(0xFFDDE6FF).copy(alpha = 0.35f), Color.Transparent), center = moon, radius = 26.dp.toPx()), 26.dp.toPx(), moon)
            val crescent = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(moon, 9.dp.toPx()))
                val cut = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(moon + Offset(4.5.dp.toPx(), -3.dp.toPx()), 8.dp.toPx())) }
                op(this, cut, androidx.compose.ui.graphics.PathOperation.Difference)
            }
            drawPath(crescent, Color(0xFFF2F5FF))
        }
    }
}
