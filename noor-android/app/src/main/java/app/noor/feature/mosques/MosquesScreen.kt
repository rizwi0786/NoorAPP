package app.noor.feature.mosques

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.Numerals
import app.noor.domain.places.NearbyPlace
import app.noor.domain.places.PlaceKind
import app.noor.domain.places.RankedPlace
import app.noor.platform.maps.Directions
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.NoorTopBar
import app.noor.ui.components.Pill
import app.noor.ui.components.SectionHeader
import app.noor.ui.theme.Noor
import app.noor.ui.util.currentLanguage
import java.util.Locale

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MosquesScreen(onBack: () -> Unit, vm: MosquesViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.load() }
    fun request() = ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))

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
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (state.phase) {
                MosquesPhase.LOCATING, MosquesPhase.SEARCHING -> item {
                    Progress(stringResource(if (state.phase == MosquesPhase.LOCATING) R.string.mosques_locating else R.string.mosques_searching))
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
                    if (state.fromSavedCity) item {
                        InfoNote(stringResource(R.string.mosques_saved_note), icon = Icons.Rounded.LocationOn)
                    }
                    item { SectionHeader(stringResource(R.string.mosques_nearest)) }
                    if (r.nearest.isEmpty()) item {
                        Text(stringResource(R.string.mosques_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(r.nearest, key = { "n" + it.place.id }) { PlaceCard(it, lang, state.numerals) }
                    if (r.notable.isNotEmpty()) {
                        item { Spacer(Modifier.height(6.dp)); SectionHeader(stringResource(R.string.mosques_notable)) }
                        items(r.notable, key = { "f" + it.place.id }) { PlaceCard(it, lang, state.numerals) }
                    }
                    item {
                        Spacer(Modifier.height(6.dp))
                        InfoNote(stringResource(R.string.mosques_missing_note), icon = Icons.Rounded.Info)
                    }
                    item {
                        val context = LocalContext.current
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

@Composable
private fun Progress(text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = Noor.colors.gold, strokeWidth = 2.dp)
        Spacer(Modifier.height(14.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PlaceCard(r: RankedPlace, lang: String, numerals: ClockNumerals) {
    val context = LocalContext.current
    val p = r.place
    val name = p.name(lang) ?: stringResource(if (p.kind == PlaceKind.SHRINE) R.string.mosques_unnamed_shrine else R.string.mosques_unnamed)
    GlassCard(
        Modifier.fillMaxWidth(),
        onClick = { Directions.show(context, p.latitude, p.longitude, name) },
        contentPadding = PaddingValues(12.dp),
        shape = RoundedCornerShape(22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlaceThumbnail(p, Modifier.size(72.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                p.address?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(distance(r.distanceMeters, lang, numerals), icon = Icons.Rounded.LocationOn)
                    if (p.kind == PlaceKind.SHRINE) Pill(stringResource(R.string.mosques_kind_shrine), container = Noor.colors.gold.copy(alpha = 0.14f), content = Noor.colors.gold)
                    else if (p.fame > 0) Pill(stringResource(R.string.mosques_famous), icon = Icons.Rounded.Star, container = Noor.colors.gold.copy(alpha = 0.14f), content = Noor.colors.gold)
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { Directions.go(context, p.latitude, p.longitude, r.distanceMeters) },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Noor.colors.gold, contentColor = Color(0xFF1A1405)),
            ) {
                Icon(Icons.Rounded.Navigation, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.mosques_go))
            }
        }
    }
}

/**
 * Placeholder thumbnail (OpenStreetMap has no photos). When a Google Places source fills
 * [NearbyPlace.photoUrl], load that image here instead (e.g. with Coil) and keep this as fallback.
 */
@Composable
private fun PlaceThumbnail(p: NearbyPlace, modifier: Modifier) {
    val gold = Noor.colors.gold
    val shrine = p.kind == PlaceKind.SHRINE
    Box(
        modifier.clip(RoundedCornerShape(18.dp)).background(
            Brush.linearGradient(
                if (shrine) listOf(Color(0xFF1F3A2E), Color(0xFF0E1B15)) else listOf(Color(0xFF1B2640), Color(0xFF0B1222)),
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Mosque, null, tint = gold.copy(alpha = 0.9f), modifier = Modifier.size(34.dp))
        if (p.fame > 0) {
            Icon(Icons.Rounded.Star, null, tint = gold, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(14.dp))
        }
    }
}

@Composable
private fun distance(m: Double, lang: String, numerals: ClockNumerals): String {
    val text = if (m < 1_000) stringResource(R.string.dist_m, String.format(Locale.US, "%d", ((m / 10).toInt() * 10).coerceAtLeast(10)))
    else stringResource(R.string.dist_km, String.format(Locale.US, if (m < 10_000) "%.1f" else "%.0f", m / 1000))
    return Numerals.apply(text, numerals, lang)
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
