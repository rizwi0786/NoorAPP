package app.noor.feature.mosques

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.North
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.Numerals
import app.noor.domain.places.NearbyPlace
import app.noor.domain.places.NearbyRanking
import app.noor.domain.places.PlaceKind
import app.noor.domain.places.RankedPlace
import app.noor.platform.maps.Directions
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.NoorTopBar
import app.noor.ui.components.SectionHeader
import app.noor.ui.theme.Noor
import app.noor.ui.util.currentLanguage
import java.util.Locale
import kotlin.math.ceil

private val Ink = Color(0xFF1A1405)

/** Loads a provider photo by reference (Google Places); null when there is none. */
private val LocalPhotos = staticCompositionLocalOf<suspend (String) -> android.graphics.Bitmap?> { { null } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MosquesScreen(onBack: () -> Unit, vm: MosquesViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.load(force = true) }
    fun request() = ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    val fmt = Fmt(lang, state.numerals)

    CompositionLocalProvider(LocalPhotos provides vm::photo) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            NoorTopBar(stringResource(R.string.mosques_title), onBack) {
                if (state.phase == MosquesPhase.READY || state.phase == MosquesPhase.ERROR) {
                    IconButton(onClick = { vm.load(force = true) }) { Icon(Icons.Rounded.Refresh, stringResource(R.string.mosques_refresh)) }
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (state.refreshing || (state.phase == MosquesPhase.READY && state.notablePending && state.result?.notable.isNullOrEmpty())) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = Noor.colors.gold, trackColor = Color.Transparent)
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.approximate && state.phase != MosquesPhase.NEED_LOCATION) item {
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.GpsFixed, null, tint = Noor.colors.gold, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.mosques_approx), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        }
                        TextButton(onClick = ::request, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.mosques_precise)) }
                    }
                }
                when (state.phase) {
                    MosquesPhase.LOCATING, MosquesPhase.SEARCHING -> {
                        item {
                            Text(
                                stringResource(if (state.phase == MosquesPhase.LOCATING) R.string.mosques_locating else R.string.mosques_searching),
                                style = MaterialTheme.typography.titleSmall, color = Noor.colors.gold,
                            )
                            Text(stringResource(if (state.google) R.string.mosques_loading_note else R.string.mosques_slow_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        item { Skeleton(hero = true) }
                        items(4) { Skeleton(hero = false) }
                    }
                    MosquesPhase.NEED_LOCATION -> item {
                        GlassCard(Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.LocationOn, null, tint = Noor.colors.gold, modifier = Modifier.size(34.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.mosques_need_location), style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = { if (vm.hasPermission()) vm.load() else request() }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.mosques_allow))
                            }
                            state.savedCity?.let { city ->
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = { vm.useSavedCity() }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.mosques_use_saved, city), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    MosquesPhase.ERROR -> item {
                        GlassCard(Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.mosques_error), style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = { vm.load(force = true) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.mosques_retry)) }
                        }
                    }
                    MosquesPhase.READY -> {
                        val r = state.result ?: return@LazyColumn
                        if (state.fromSavedCity) item { InfoNote(stringResource(R.string.mosques_saved_note), icon = Icons.Rounded.LocationOn) }
                        val first = r.nearest.firstOrNull()
                        if (first == null) item {
                            Text(stringResource(R.string.mosques_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            item { SectionHeader(stringResource(R.string.mosques_closest)) }
                            item { HeroCard(first, state, fmt) }
                        }
                        val rest = r.nearest.drop(1)
                        if (rest.isNotEmpty()) {
                            item { SectionHeader(stringResource(R.string.mosques_more)) }
                            items(rest, key = { "n" + it.place.id }) { PlaceRow(it, state, fmt) }
                        }
                        if (r.notable.isNotEmpty()) {
                            item { SectionHeader(stringResource(R.string.mosques_notable)) }
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(r.notable, key = { "f" + it.place.id }) { FamousCard(it, state, fmt) }
                                }
                            }
                        } else if (state.notablePending) item {
                            Text(stringResource(R.string.mosques_loading_famous), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (r.provider == "osm") item {
                            Spacer(Modifier.height(4.dp))
                            InfoNote(stringResource(R.string.mosques_missing_note), icon = Icons.Rounded.AddLocationAlt)
                            TextButton(
                                onClick = { openUrl(context, String.format(Locale.US, "https://www.openstreetmap.org/edit#map=19/%.5f/%.5f", state.originLat, state.originLng)) },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.mosques_add_missing)) }
                        }
                        if (r.usesGoogle) item {
                            Text(
                                "Google Maps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                            )
                        }
                        if (r.usesOsm) item {
                            Text(
                                stringResource(R.string.mosques_attribution),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .clickable { openUrl(context, "https://www.openstreetmap.org/copyright") }.padding(8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

// ───────────────────────── cards ─────────────────────────

@Composable
private fun placeName(p: NearbyPlace, lang: String): String? = p.name(lang)

@Composable
private fun fallbackName(p: NearbyPlace) =
    stringResource(if (p.kind == PlaceKind.SHRINE) R.string.mosques_unnamed_shrine else R.string.mosques_unnamed)

/** The nearest mosque, large, with a full-width directions button. */
@Composable
private fun HeroCard(r: RankedPlace, s: MosquesUi, fmt: Fmt) {
    val context = LocalContext.current
    val p = r.place
    val name = placeName(p, fmt.lang)
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(p, 72.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(name ?: fallbackName(p), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Subtitle(p, name == null)
                Rating(p, fmt)
                Spacer(Modifier.height(6.dp))
                Meta(r, s, fmt, big = true)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { Directions.go(context, p.latitude, p.longitude, r.distanceMeters, p.googlePlaceId) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Noor.colors.gold, contentColor = Ink),
            ) {
                Icon(Icons.Rounded.Navigation, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.mosques_directions))
            }
            OutlinedButton(onClick = { Directions.show(context, p.latitude, p.longitude, name) }) {
                Icon(Icons.Rounded.Map, stringResource(R.string.mosques_show_map), Modifier.size(18.dp))
            }
        }
    }
}

/** A compact list row: tap shows the place on a map, the gold button starts directions. */
@Composable
private fun PlaceRow(r: RankedPlace, s: MosquesUi, fmt: Fmt) {
    val context = LocalContext.current
    val p = r.place
    val name = placeName(p, fmt.lang)
    GlassCard(
        Modifier.fillMaxWidth(),
        onClick = { Directions.show(context, p.latitude, p.longitude, name) },
        contentPadding = PaddingValues(12.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(p, 52.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name ?: fallbackName(p), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Subtitle(p, name == null)
                Rating(p, fmt)
                Spacer(Modifier.height(3.dp))
                Meta(r, s, fmt, big = false)
            }
            Spacer(Modifier.width(8.dp))
            GoButton { Directions.go(context, p.latitude, p.longitude, r.distanceMeters, p.googlePlaceId) }
        }
    }
}

/** Famous mosque or dargah: a tall card in a horizontal row. */
@Composable
private fun FamousCard(r: RankedPlace, s: MosquesUi, fmt: Fmt) {
    val context = LocalContext.current
    val p = r.place
    val name = placeName(p, fmt.lang)
    GlassCard(
        Modifier.width(184.dp),
        onClick = { Directions.show(context, p.latitude, p.longitude, name) },
        contentPadding = PaddingValues(10.dp),
        shape = RoundedCornerShape(22.dp),
    ) {
        Thumb(p, 96.dp, wide = true)
        Spacer(Modifier.height(8.dp))
        Text(
            name ?: fallbackName(p), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.height(40.dp),
        )
        Text(
            stringResource(if (p.kind == PlaceKind.SHRINE) R.string.mosques_kind_shrine else R.string.mosques_famous),
            style = MaterialTheme.typography.labelSmall, color = Noor.colors.gold, maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(fmt.distance(r.distanceMeters), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            GoButton(small = true) { Directions.go(context, p.latitude, p.longitude, r.distanceMeters, p.googlePlaceId) }
        }
    }
}

@Composable
private fun Subtitle(p: NearbyPlace, unnamed: Boolean) {
    when {
        p.address != null -> Text(p.address!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        unnamed -> Text(stringResource(R.string.mosques_no_name), style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), maxLines = 1)
    }
}

/** "★ 4.6 (334) · Open now" when the provider has it (Google). */
@Composable
private fun Rating(p: NearbyPlace, fmt: Fmt) {
    val parts = buildList {
        p.rating?.let { add("★ " + fmt.num(String.format(Locale.US, "%.1f", it)) + (p.ratingCount?.let { c -> " (" + fmt.num(c.toString()) + ")" } ?: "")) }
        p.openNow?.let { add(stringResource(if (it) R.string.mosques_open_now else R.string.mosques_closed_now)) }
    }
    if (parts.isNotEmpty()) Text(
        parts.joinToString("  ·  "), style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** "400 m · 5 min walk" with an arrow pointing toward the place (north-up). */
@Composable
private fun Meta(r: RankedPlace, s: MosquesUi, fmt: Fmt, big: Boolean) {
    val p = r.place
    val bearing = NearbyRanking.bearing(s.originLat, s.originLng, p.latitude, p.longitude).toFloat()
    val time = fmt.travel(r.distanceMeters)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Box(
            Modifier.size(if (big) 22.dp else 18.dp).clip(CircleShape).background(Noor.colors.gold.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.North, null, tint = Noor.colors.gold, modifier = Modifier.size(if (big) 14.dp else 12.dp).rotate(bearing)) }
        Spacer(Modifier.width(6.dp))
        Text(
            fmt.distance(r.distanceMeters) + "  ·  " + time,
            style = if (big) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
            color = if (big) Noor.colors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GoButton(small: Boolean = false, onClick: () -> Unit) {
    val label = stringResource(R.string.mosques_go)
    Row(
        Modifier.clip(CircleShape).background(Noor.colors.gold.copy(alpha = 0.16f))
            .border(1.dp, Noor.colors.gold.copy(alpha = 0.45f), CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = if (small) 10.dp else 14.dp, vertical = if (small) 6.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Navigation, null, tint = Noor.colors.gold, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Noor.colors.gold)
    }
}

/** Place photo (Google) over a drawn placeholder (shown while loading, and for OpenStreetMap). */
@Composable
private fun Thumb(p: NearbyPlace, size: Dp, wide: Boolean = false) {
    val gold = Noor.colors.gold
    val shrine = p.kind == PlaceKind.SHRINE
    Box(
        (if (wide) Modifier.fillMaxWidth().height(size) else Modifier.size(size))
            .clip(RoundedCornerShape(if (size > 60.dp) 18.dp else 14.dp))
            .background(
                Brush.linearGradient(
                    if (shrine) listOf(Color(0xFF23473A), Color(0xFF0E1B15)) else listOf(Color(0xFF223156), Color(0xFF0B1222)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Mosque, null, tint = gold.copy(alpha = 0.92f), modifier = Modifier.size(size * if (wide) 0.45f else 0.5f))
        val load = LocalPhotos.current
        var photo by remember(p.photoRef) { mutableStateOf<android.graphics.Bitmap?>(null) }
        LaunchedEffect(p.photoRef) { p.photoRef?.let { photo = load(it) } }
        photo?.let { bmp ->
            Image(bmp.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            // Google requires the photographer's name with the photo.
            p.photoAuthor?.let { author ->
                Text(
                    if (wide) stringResource(R.string.mosques_photo_by, author) else author,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = if (wide) 9.sp else 7.sp, lineHeight = if (wide) 10.sp else 8.sp),
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        if (p.fame > 0) Icon(Icons.Rounded.Star, null, tint = gold, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(14.dp))
    }
}

@Composable
private fun Skeleton(hero: Boolean) {
    val t = rememberInfiniteTransition(label = "sk")
    val a by t.animateFloat(0.35f, 0.75f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    val block = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    GlassCard(Modifier.fillMaxWidth().alpha(a), contentPadding = PaddingValues(if (hero) 16.dp else 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (hero) 72.dp else 52.dp).clip(RoundedCornerShape(14.dp)).background(block))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth(0.7f).height(if (hero) 18.dp else 14.dp).clip(RoundedCornerShape(6.dp)).background(block))
                Box(Modifier.fillMaxWidth(0.45f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(block))
            }
        }
        if (hero) {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(40.dp).clip(CircleShape).background(block))
        }
    }
}

// ───────────────────────── formatting ─────────────────────────

private class Fmt(val lang: String, val numerals: ClockNumerals) {
    fun num(text: String): String = Numerals.apply(text, numerals, lang)

    @Composable
    fun distance(m: Double): String {
        val text = if (m < 1_000) stringResource(R.string.dist_m, String.format(Locale.US, "%d", ((m / 10).toInt() * 10).coerceAtLeast(10)))
        else stringResource(R.string.dist_km, String.format(Locale.US, if (m < 10_000) "%.1f" else "%.0f", m / 1000))
        return Numerals.apply(text, numerals, lang)
    }

    /** Rough door-to-door estimate from the straight-line distance (streets are ~30 percent longer). */
    @Composable
    fun travel(m: Double): String {
        val walk = Directions.travelMode(m) == "walking"
        val minutes = if (walk) ceil(m * 1.3 / 80.0) else ceil(m * 1.4 / 350.0 + 2)
        val text = stringResource(if (walk) R.string.mosques_walk else R.string.mosques_drive, minutes.toInt().coerceAtLeast(1).toString())
        return Numerals.apply(text, numerals, lang)
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Home entry card. */
@Composable
fun NearbyMosquesCard(onOpen: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onOpen, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Noor.colors.gold.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Mosque, null, tint = Noor.colors.gold, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.mosques_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.mosques_home_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Noor.colors.gold)
        }
    }
}
