package app.noor.feature.wallpapers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.model.WallpaperRotationMode
import app.noor.feature.settings.DestinationRotationCard
import app.noor.feature.settings.SettingsViewModel
import app.noor.ui.theme.Noor

/**
 * The "Auto change" button on the Wallpapers page: says what it does and its current state
 * ("With reminder", "Each unlock", "Off"); tapping opens [WallpaperAutoChangeSheet].
 */
@Composable
fun AutoChangeButton(onClick: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val enabled = listOf(WallpaperDestination.LOCK, WallpaperDestination.HOME).mapNotNull { state.destinations[it]?.takeIf { p -> p.rotationEnabled } }
    val status = enabled.firstOrNull()?.rotationMode?.let { stringResource(modeLabel(it)) } ?: stringResource(R.string.wp_auto_off)
    OutlinedButton(onClick = onClick, shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
        Icon(Icons.Rounded.Autorenew, null, Modifier.size(20.dp), tint = if (enabled.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else Noor.colors.gold)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(stringResource(R.string.wp_auto_change), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun modeLabel(m: WallpaperRotationMode): Int = when (m) {
    WallpaperRotationMode.WITH_REMINDER -> R.string.wp_with_reminder
    WallpaperRotationMode.ON_UNLOCK -> R.string.trigger_unlock
    WallpaperRotationMode.INTERVAL -> R.string.trigger_interval
    WallpaperRotationMode.MANUAL -> R.string.wp_auto_off
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperAutoChangeSheet(onDismiss: () -> Unit, onMoreOptions: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Int?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Autorenew, null, tint = Noor.colors.gold)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.wp_rotation), style = MaterialTheme.typography.titleLarge)
            }
            Text(stringResource(R.string.wp_sheet_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            DestinationRotationCard(Icons.Rounded.Lock, stringResource(R.string.dest_lock), state.destinations[WallpaperDestination.LOCK]) { t -> vm.updateDestination(WallpaperDestination.LOCK, t) }
            DestinationRotationCard(Icons.Rounded.Home, stringResource(R.string.dest_home), state.destinations[WallpaperDestination.HOME]) { t -> vm.updateDestination(WallpaperDestination.HOME, t) }
            FilledTonalButton(
                onClick = { busy = true; result = null; vm.shuffleWallpapersNow { n -> busy = false; result = n } },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.wp_shuffle_now))
            }
            result?.let { n ->
                Text(
                    stringResource(if (n > 0) R.string.wp_shuffle_done else R.string.wp_shuffle_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (n > 0) Noor.colors.gold else MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                )
            }
            TextButton(onClick = { onDismiss(); onMoreOptions() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.rotation_more)) }
        }
    }
}
