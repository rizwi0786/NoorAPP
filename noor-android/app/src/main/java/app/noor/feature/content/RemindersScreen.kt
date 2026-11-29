package app.noor.feature.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.ContentFilter
import app.noor.ui.components.EmptyState
import app.noor.ui.components.InfoNote
import app.noor.ui.components.LoadingState
import app.noor.ui.components.ReminderListCard
import app.noor.ui.components.SegmentedChoice
import app.noor.ui.theme.Noor
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.contentCategoryLabel
import app.noor.ui.util.currentLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(onOpen: (String) -> Unit, onOpenSettings: () -> Unit, vm: RemindersViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = currentLanguage()

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.reminders_title), style = MaterialTheme.typography.headlineLarge)
                    Text(
                        stringResource(R.string.reminders_count, TimeFmt.digits(state.items.size.toString(), lang)),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Tune, stringResource(R.string.rotation_title)) }
            }
        }
        item {
            SegmentedChoice(
                options = ContentFilter.entries,
                selected = state.query.filter,
                label = {
                    stringResource(
                        when (it) {
                            ContentFilter.COMBINED -> R.string.filter_combined
                            ContentFilter.QURAN_ONLY -> R.string.filter_quran
                            ContentFilter.HADITH_ONLY -> R.string.filter_hadith
                        },
                    )
                },
                onSelect = vm::setFilter,
            )
        }
        item {
            OutlinedTextField(
                value = state.query.search,
                onValueChange = vm::setSearch,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (state.query.search.isNotEmpty()) ({
                    IconButton(onClick = { vm.setSearch("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.cd_clear)) }
                }) else null,
                placeholder = { Text(stringResource(R.string.reminders_search)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = state.query.favouritesOnly,
                        onClick = vm::toggleFavouritesOnly,
                        leadingIcon = { Icon(if (state.query.favouritesOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) },
                        label = { Text(stringResource(R.string.filter_favourites)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Noor.colors.gold.copy(alpha = 0.2f)),
                    )
                }
                item {
                    FilterChip(selected = state.query.categoryId == null, onClick = { vm.setCategory(null) }, label = { Text(stringResource(R.string.filter_all_topics)) })
                }
                items(state.categories, key = { it.id }) { cat ->
                    FilterChip(
                        selected = state.query.categoryId == cat.id,
                        onClick = { vm.setCategory(if (state.query.categoryId == cat.id) null else cat.id) },
                        label = { Text(contentCategoryLabel(cat.id)?.let { stringResource(it) } ?: cat.name) },
                    )
                }
                item {
                    FilterChip(
                        selected = state.query.includeHidden,
                        onClick = vm::toggleShowHidden,
                        leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                        label = { Text(stringResource(R.string.filter_show_hidden)) },
                    )
                }
            }
        }
        if (state.showsUnreviewed) {
            item { InfoNote(stringResource(R.string.debug_unreviewed_banner), icon = Icons.Rounded.HourglassTop, tint = Noor.colors.warning) }
        }
        when {
            state.loading -> item { LoadingState() }
            state.items.isEmpty() -> item {
                EmptyState(
                    title = stringResource(R.string.reminders_empty_title),
                    body = stringResource(if (state.showsUnreviewed) R.string.reminders_empty_body else R.string.reminders_empty_release),
                )
            }
            else -> items(state.items, key = { it.content.id }) { item ->
                ReminderListCard(
                    content = item.content,
                    isFavourite = item.isFavourite,
                    translation = state.prefs.translationLanguage,
                    showArabic = state.prefs.showArabic,
                    uiLang = lang,
                    onClick = { onOpen(item.content.id) },
                )
            }
        }
    }
}

