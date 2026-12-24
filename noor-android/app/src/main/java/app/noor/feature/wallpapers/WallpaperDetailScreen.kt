package app.noor.feature.wallpapers

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.ClockPosition
import app.noor.domain.model.NoorError
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperApplyResult
import app.noor.domain.model.WallpaperDestination
import app.noor.platform.wallpaper.WallpaperCatalog
import app.noor.ui.components.ClockDisplay
import app.noor.ui.components.InfoNote
import app.noor.ui.components.SettingSwitchRow
import app.noor.ui.components.WallpaperImage
import app.noor.ui.components.referenceText
import app.noor.ui.theme.Noor
import app.noor.ui.util.currentLanguage
import app.noor.ui.util.label
import app.noor.ui.util.rememberNow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperDetailScreen(onBack: () -> Unit, vm: WallpaperDetailViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val w = state.wallpaper ?: return
    val now by rememberNow(false)
    val lang = currentLanguage()
    var showOverlay by rememberSaveable { mutableStateOf(true) }
    var sheet by rememberSaveable { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<WallpaperDestination?>(null) }
    val snackbar = remember { SnackbarHostState() }

    val msgSuccess = stringResource(R.string.apply_success)
    val msgPartial = stringResource(R.string.apply_partial)
    val msgFailed = stringResource(R.string.apply_failed)
    val msgPermission = stringResource(R.string.apply_permission)
    val msgPicker = stringResource(R.string.apply_picker_returned)
    val msgLive = stringResource(R.string.apply_live_hint)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // The system picker does not report back reliably; never claim success here (FR-003).
        vm.consume()
    }
    LaunchedEffect(state.apply) {
        when (val a = state.apply) {
            is ApplyState.Picker -> { runCatching { picker.launch(a.intent) }; snackbar.showSnackbar(msgPicker) }
            is ApplyState.Live -> { runCatching { picker.launch(a.intent) }; snackbar.showSnackbar(msgLive) }
            is ApplyState.Done -> {
                snackbar.showSnackbar(
                    when (val r = a.result) {
                        is WallpaperApplyResult.Success -> msgSuccess
                        is WallpaperApplyResult.Partial -> msgPartial
                        is WallpaperApplyResult.Failed -> if (r.error == NoorError.PermissionDenied) msgPermission else msgFailed
                        is WallpaperApplyResult.NeedsSystemPicker -> msgFailed
                    },
                )
                vm.consume()
            }
            else -> Unit
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        WallpaperImage(w, Modifier.fillMaxSize(), contentDescription = wallpaperName(w))
        if (showOverlay) {
            // Exactly what NOOR will draw on the lock screen with this design.
            app.noor.ui.components.RealLockScreen(
                w, Modifier.fillMaxSize(), framed = false,
                refreshKey = listOf(state.settings, state.active?.content?.id),
            )
        }

        // Top controls
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIcon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), onClick = onBack)
            Spacer(Modifier.weight(1f))
            CircleIcon(if (showOverlay) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, stringResource(R.string.cd_toggle_overlay)) { showOverlay = !showOverlay }
            if (w.pattern == app.noor.domain.model.PatternKind.PHOTO) {
                CircleIcon(Icons.Rounded.Delete, stringResource(R.string.wp_delete_photo)) { vm.deletePhoto(); onBack() }
            }
            CircleIcon(Icons.Rounded.Info, stringResource(R.string.cd_wallpaper_info)) { info = true }
            CircleIcon(
                if (state.favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                stringResource(if (state.favourite) R.string.cd_unfavourite else R.string.cd_favourite),
                tint = if (state.favourite) Noor.colors.gold else Color.White,
            ) { vm.toggleFavourite() }
        }

        // Bottom: name + apply
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(20.dp)) {
            Text(wallpaperName(w), color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(w.category.label()) + if (w.isAmoled) " · AMOLED" else "", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { sheet = true },
                enabled = state.apply !is ApplyState.Applying,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Noor.colors.gold, contentColor = Color.Black),
            ) {
                if (state.apply is ApplyState.Applying) CircularProgressIndicator(Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.dp)
                else Text(stringResource(R.string.apply_wallpaper), style = MaterialTheme.typography.titleMedium)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp))
    }

    if (sheet) {
        ModalBottomSheet(onDismissRequest = { sheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.apply_where), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.apply_where_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DestinationOption(Icons.Rounded.AutoAwesome, stringResource(R.string.dest_live), stringResource(if (state.liveOnLock) R.string.dest_live_active else R.string.dest_live_desc), null) { sheet = false; vm.applyLive() }
                DestinationOption(Icons.Rounded.Lock, stringResource(R.string.dest_lock), stringResource(R.string.dest_lock_desc), current(state, WallpaperDestination.LOCK)) { sheet = false; confirm = WallpaperDestination.LOCK }
                DestinationOption(Icons.Rounded.Home, stringResource(R.string.dest_home), stringResource(R.string.dest_home_desc), current(state, WallpaperDestination.HOME)) { sheet = false; confirm = WallpaperDestination.HOME }
                DestinationOption(Icons.Rounded.PhonelinkSetup, stringResource(R.string.dest_both), stringResource(R.string.dest_both_desc), null) { sheet = false; confirm = WallpaperDestination.BOTH }
                SettingSwitchRow(
                    title = stringResource(R.string.lock_overlay),
                    subtitle = stringResource(R.string.lock_overlay_desc),
                    checked = state.settings.lockReminderOverlay,
                    onChange = { vm.setOverlay(it) },
                )
                SettingSwitchRow(
                    title = stringResource(R.string.home_overlay),
                    subtitle = stringResource(R.string.home_overlay_desc),
                    checked = state.settings.homeOverlay,
                    onChange = { vm.setHomeOverlay(it) },
                )
                if (!state.supported) InfoNote(stringResource(R.string.apply_unsupported), icon = Icons.Rounded.Warning, tint = Noor.colors.warning)
                TextButton(onClick = { sheet = false; vm.openPickerFallback() }) { Text(stringResource(R.string.apply_use_system_picker)) }
            }
        }
    }

    confirm?.let { dest ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            icon = { Icon(Icons.Rounded.CheckCircle, null) },
            title = { Text(stringResource(R.string.apply_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            when (dest) {
                                WallpaperDestination.LOCK -> R.string.apply_confirm_lock
                                WallpaperDestination.HOME -> R.string.apply_confirm_home
                                WallpaperDestination.BOTH -> R.string.apply_confirm_both
                            },
                        ),
                    )
                    if (dest == WallpaperDestination.HOME && state.lockMirrorsHome) {
                        InfoNote(stringResource(R.string.apply_mirror_warning), icon = Icons.Rounded.Warning, tint = Noor.colors.warning)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.apply(dest); confirm = null }) { Text(stringResource(R.string.action_apply)) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (info) {
        ModalBottomSheet(onDismissRequest = { info = false }) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(wallpaperName(w), style = MaterialTheme.typography.headlineSmall)
                InfoRow(stringResource(R.string.wp_info_id), w.id)
                InfoRow(stringResource(R.string.wp_info_license), if (w.pattern == app.noor.domain.model.PatternKind.PHOTO) stringResource(R.string.wp_license_photo) else stringResource(R.string.wp_license_value))
                InfoRow(stringResource(R.string.wp_info_attribution), stringResource(R.string.wp_attribution_value))
                InfoRow(stringResource(R.string.wp_info_palette), WallpaperCatalog.palette(w).key)
                InfoRow(stringResource(R.string.wp_info_resolution), stringResource(R.string.wp_resolution_value))
                InfoNote(stringResource(R.string.wp_info_note))
            }
        }
    }
}

private fun current(state: DetailUiState, d: WallpaperDestination): Wallpaper? =
    state.destinations[d]?.selectedWallpaperId?.let { WallpaperCatalog.byId(it) }

@Composable
private fun DestinationOption(icon: ImageVector, title: String, desc: String, current: Wallpaper?, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Noor.colors.gold, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (current != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.width(30.dp).aspectRatio(9f / 19.5f).clip(RoundedCornerShape(6.dp))) { WallpaperImage(current, Modifier.fillMaxSize()) }
                    Text(stringResource(R.string.dest_current), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Noor.colors.gold, modifier = Modifier.width(120.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CircleIcon(icon: ImageVector, cd: String, tint: Color = Color.White, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x66000000)), contentAlignment = Alignment.Center) {
            Icon(icon, cd, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

