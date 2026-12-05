package app.noor.feature.wallpapers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.foundation.clickable
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperCategory
import app.noor.domain.model.WallpaperDestination
import app.noor.platform.wallpaper.WallpaperCatalog
import app.noor.ui.components.EmptyState
import app.noor.ui.components.GlassCard
import app.noor.ui.components.WallpaperImage
import app.noor.ui.theme.Noor
import app.noor.ui.util.label
import app.noor.ui.util.paletteLabel
import app.noor.ui.util.patternLabel

@Composable
fun wallpaperName(w: Wallpaper): String =
    if (w.pattern == app.noor.domain.model.PatternKind.PHOTO) stringResource(R.string.pat_photo)
    else stringResource(R.string.wp_name, stringResource(paletteLabel(WallpaperCatalog.palette(w).key)), stringResource(patternLabel(w.pattern)))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperGalleryScreen(onOpen: (String) -> Unit, onOpenRotation: () -> Unit, vm: WallpaperGalleryViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // System photo picker: no storage permission needed.
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { vm.addPhoto(context, uri)?.let { onOpen(it.id) } }
    }

    var showAuto by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (showAuto) WallpaperAutoChangeSheet(onDismiss = { showAuto = false }, onMoreOptions = onOpenRotation)

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.wallpapers_title), style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.wallpapers_subtitle, WallpaperCatalog.all.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AutoChangeButton(onClick = { showAuto = true })
            }
        }
        // Independent current selections (S08 "Show independent current selections").
        item(span = { GridItemSpan(maxLineSpan) }) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CurrentSelection(Icons.Rounded.Lock, stringResource(R.string.dest_lock), vm.byId(state.destinations[WallpaperDestination.LOCK]?.selectedWallpaperId), Modifier.weight(1f), onOpen)
                    CurrentSelection(Icons.Rounded.Home, stringResource(R.string.dest_home), vm.byId(state.destinations[WallpaperDestination.HOME]?.selectedWallpaperId), Modifier.weight(1f), onOpen)
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(state.filter.category == null && !state.filter.favourites, { vm.setCategory(null) }, { Text(stringResource(R.string.filter_all)) }) }
                item {
                    FilterChip(state.filter.favourites, { vm.setFavourites() }, { Text(stringResource(R.string.filter_favourites)) },
                        leadingIcon = { Icon(Icons.Rounded.Favorite, null, Modifier.size(16.dp)) })
                }
                items(WallpaperCategory.entries) { c ->
                    FilterChip(state.filter.category == c, { vm.setCategory(c) }, { Text(stringResource(c.label())) })
                }
            }
        }
        if (state.filter.category == null || state.filter.category == WallpaperCategory.PHOTOS) {
            item(key = "add_photo") {
                Column {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(9f / 19.5f).clip(RoundedCornerShape(18.dp))
                            .border(1.5.dp, Noor.colors.gold.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                            .background(Noor.colors.gold.copy(alpha = 0.08f))
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.AddPhotoAlternate, null, tint = Noor.colors.gold, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.wp_add_photo), style = MaterialTheme.typography.labelMedium, color = Noor.colors.gold)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.wp_add_photo_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        if (state.items.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { EmptyState(stringResource(R.string.wp_empty_title), stringResource(R.string.wp_empty_body)) }
        }
        items(state.items, key = { it.first.id }) { (w, fav) ->
            val isLock = state.destinations[WallpaperDestination.LOCK]?.selectedWallpaperId == w.id
            val isHome = state.destinations[WallpaperDestination.HOME]?.selectedWallpaperId == w.id
            WallpaperTile(w, fav, isLock, isHome, onClick = { onOpen(w.id) }, onFavourite = { vm.toggleFavourite(w.id, !fav) })
        }
    }
}

@Composable
private fun CurrentSelection(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, w: Wallpaper?, modifier: Modifier, onOpen: (String) -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(44.dp).aspectRatio(9f / 19.5f).clip(RoundedCornerShape(10.dp)).border(1.dp, Noor.colors.cardBorder, RoundedCornerShape(10.dp))) {
            if (w != null) WallpaperImage(w, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Noor.colors.gold, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = Noor.colors.gold)
            }
            Text(w?.let { wallpaperName(it) } ?: stringResource(R.string.dest_not_set), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun WallpaperTile(w: Wallpaper, favourite: Boolean, isLock: Boolean, isHome: Boolean, onClick: () -> Unit, onFavourite: () -> Unit) {
    val name = wallpaperName(w)
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 19.5f)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, if (isLock || isHome) Noor.colors.gold else Noor.colors.cardBorder, RoundedCornerShape(18.dp)),
        ) {
            androidx.compose.material3.Surface(onClick = onClick, color = Color.Transparent, modifier = Modifier.fillMaxSize()) {
                WallpaperImage(w, Modifier.fillMaxSize(), contentDescription = name)
            }
            IconButton(onClick = onFavourite, modifier = Modifier.align(Alignment.TopEnd)) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                    Icon(
                        if (favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        stringResource(if (favourite) R.string.cd_unfavourite else R.string.cd_favourite),
                        tint = if (favourite) Noor.colors.gold else Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Row(Modifier.align(Alignment.BottomStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isLock) Badge(Icons.Rounded.Lock, stringResource(R.string.dest_lock))
                if (isHome) Badge(Icons.Rounded.Home, stringResource(R.string.dest_home))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Badge(icon: androidx.compose.ui.graphics.vector.ImageVector, cd: String) {
    Box(Modifier.size(24.dp).clip(CircleShape).background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        Icon(icon, cd, tint = Noor.colors.gold, modifier = Modifier.size(14.dp))
    }
}

