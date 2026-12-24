package app.noor.feature.settings

import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Place
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.BuildConfig
import app.noor.R
import app.noor.domain.model.AppLanguage
import app.noor.domain.model.ContentFilter
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.DestinationPreference
import app.noor.domain.model.RotationInterval
import app.noor.domain.model.RotationTrigger
import app.noor.domain.model.ThemeMode
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.model.WallpaperRotationMode
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.NoorMark
import app.noor.ui.components.NoorTopBar
import app.noor.ui.components.SectionHeader
import app.noor.ui.components.SegmentedChoice
import app.noor.ui.components.SettingNavRow
import app.noor.ui.components.SettingSwitchRow
import app.noor.ui.theme.Noor
import app.noor.ui.util.contentCategoryLabel
import app.noor.ui.util.label
import java.text.DateFormat
import java.util.Date

@Composable
fun languageName(l: AppLanguage) = stringResource(
    when (l) {
        AppLanguage.SYSTEM -> R.string.lang_system
        AppLanguage.ARABIC -> R.string.lang_arabic
        AppLanguage.ENGLISH -> R.string.lang_english
        AppLanguage.URDU -> R.string.lang_urdu
    },
)

@Composable
fun translationName(l: ContentLanguage) = stringResource(
    when (l) {
        ContentLanguage.ARABIC -> R.string.translation_arabic_only
        ContentLanguage.ENGLISH -> R.string.lang_english
        ContentLanguage.URDU -> R.string.lang_urdu
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenRotation: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenClock: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenAod: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenReminders: () -> Unit,
    onRestartOnboarding: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
    vm: SettingsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state.settings
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var cacheCleared by rememberSaveable { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query, s.language) { SettingsIndex.search(context, query) }
    // Order of the keyed items below, for scrolling to a section from a search result.
    val order = listOf("title", "search", HubSection.APPEARANCE, HubSection.LOCK, HubSection.REMINDERS, HubSection.WALLPAPERS, HubSection.PRAYER, HubSection.PRIVACY, HubSection.ABOUT)
    fun open(e: SettingEntry) {
        if (e.route == app.noor.ui.navigation.Routes.SETTINGS) {
            query = ""
            val i = order.indexOf(e.anchor).coerceAtLeast(0)
            scope.launch { listState.animateScrollToItem(i) }
        } else onOpenRoute(e.route)
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), state = listState, contentPadding = PaddingValues(20.dp, 16.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item("title") {
            Column(Modifier.padding(bottom = 8.dp)) {
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.settings_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item("search") {
            androidx.compose.material3.OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                placeholder = { Text(stringResource(R.string.settings_search_hint), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) androidx.compose.material3.IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.settings_search_clear))
                    }
                },
            )
        }

        if (query.isNotBlank()) {
            if (results.isEmpty()) item("none") {
                Text(stringResource(R.string.settings_search_none, query.trim()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            }
            items(results.size, key = { "r" + it }) { i ->
                val e = results[i]
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(4.dp)) {
                    SettingNavRow(
                        stringResource(e.title),
                        subtitle = listOfNotNull(e.description?.let { stringResource(it) }, stringResource(R.string.settings_search_in, stringResource(e.where))).joinToString("\n"),
                        icon = Icons.Rounded.Search,
                        onClick = { open(e) },
                    )
                }
            }
            return@LazyColumn
        }

        item(HubSection.APPEARANCE) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(stringResource(R.string.section_appearance))
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Language, null, tint = Noor.colors.gold); Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AppLanguage.entries) { l -> FilterChip(s.language == l, { vm.setLanguage(l) }, { Text(languageName(l)) }) }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DarkMode, null, tint = Noor.colors.gold); Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                SegmentedChoice(ThemeMode.entries, s.themeMode, {
                    stringResource(when (it) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark })
                }, { vm.setTheme(it) })
                Spacer(Modifier.height(6.dp))
                SettingSwitchRow(stringResource(R.string.settings_reduced_motion), s.reducedMotion, { vm.setReducedMotion(it) }, icon = Icons.Rounded.Animation)
            }
            }
        }

        item(HubSection.LOCK) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(stringResource(R.string.section_lockscreen))
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                SettingSwitchRow(stringResource(R.string.lock_overlay), s.lockReminderOverlay, { vm.setLockOverlay(it) }, icon = Icons.Rounded.LockClock, subtitle = stringResource(R.string.lock_overlay_desc))
                SettingSwitchRow(stringResource(R.string.home_overlay), s.homeOverlay, { vm.setHomeOverlay(it) }, icon = Icons.Rounded.Home, subtitle = stringResource(R.string.home_overlay_desc))
                SettingNavRow(stringResource(R.string.qa_preview), subtitle = stringResource(R.string.preview_summary), icon = Icons.Rounded.PhoneAndroid, onClick = onOpenPreview)
                SettingNavRow(stringResource(R.string.qa_clock), subtitle = stringResource(R.string.clock_summary), icon = Icons.Rounded.Schedule, onClick = onOpenClock)
                SettingNavRow(stringResource(R.string.qa_aod), subtitle = stringResource(R.string.aod_summary), icon = Icons.Rounded.DarkMode, onClick = onOpenAod)
                SettingNavRow(stringResource(R.string.widgets_title), subtitle = stringResource(R.string.widgets_summary), icon = Icons.Rounded.Widgets, onClick = { onOpenRoute(app.noor.ui.navigation.Routes.WIDGETS) })
            }
            }
        }

        item(HubSection.REMINDERS) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(stringResource(R.string.section_reminders_content))
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Translate, null, tint = Noor.colors.gold); Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.settings_translation), style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                SegmentedChoice(listOf(ContentLanguage.ENGLISH, ContentLanguage.URDU, ContentLanguage.ARABIC), s.content.translationLanguage, { translationName(it) }, { vm.setTranslation(it) })
                SettingSwitchRow(stringResource(R.string.settings_show_arabic), s.content.showArabic, { vm.setShowArabic(it) }, icon = Icons.Rounded.AutoStories, subtitle = stringResource(R.string.settings_show_arabic_desc))
                SettingNavRow(stringResource(R.string.rotation_title), subtitle = stringResource(R.string.rotation_summary), icon = Icons.Rounded.Autorenew, onClick = onOpenRotation)
                SettingNavRow(stringResource(R.string.report_issue), subtitle = stringResource(R.string.report_issue_desc), icon = Icons.Rounded.Flag, onClick = onOpenReminders)
            }
            }
        }

        item(HubSection.WALLPAPERS) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(stringResource(R.string.nav_wallpapers))
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                SettingNavRow(stringResource(R.string.nav_wallpapers), subtitle = stringResource(R.string.wallpapers_summary), icon = Icons.Rounded.Wallpaper, onClick = { onOpenRoute(app.noor.ui.navigation.Routes.WALLPAPERS) })
                SettingNavRow(stringResource(R.string.wp_rotation), subtitle = stringResource(R.string.wp_rotation_summary), icon = Icons.Rounded.Autorenew, onClick = onOpenRotation)
            }
            }
        }

        item(HubSection.PRAYER) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(stringResource(R.string.nav_prayer))
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                SettingNavRow(
                    stringResource(R.string.prayer_settings),
                    subtitle = (s.location?.label ?: stringResource(R.string.loc_not_set)) + "\n" + stringResource(R.string.prayer_summary),
                    icon = Icons.Rounded.Mosque, onClick = onOpenPrayer,
                )
                SettingNavRow(stringResource(R.string.mosques_title), icon = Icons.Rounded.Place, onClick = { onOpenRoute(app.noor.ui.navigation.Routes.MOSQUES) })
            }
            }
        }

        item(HubSection.PRIVACY) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(stringResource(R.string.section_privacy))
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Text(stringResource(R.string.privacy_summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
                SettingNavRow(
                    stringResource(R.string.settings_clear_cache),
                    subtitle = stringResource(if (cacheCleared) R.string.settings_cache_cleared else R.string.settings_clear_cache_desc),
                    icon = Icons.Rounded.CleaningServices,
                    onClick = { vm.clearCache(); cacheCleared = true },
                )
                SettingNavRow(stringResource(R.string.settings_delete_data), subtitle = stringResource(R.string.settings_delete_data_desc), icon = Icons.Rounded.DeleteForever, onClick = { confirmDelete = true })
            }
            }
        }

        item(HubSection.ABOUT) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(stringResource(R.string.section_about))
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                SettingNavRow(stringResource(R.string.about_title), subtitle = stringResource(R.string.about_summary), icon = Icons.Rounded.Gavel, onClick = onOpenAbout)
                SettingNavRow(stringResource(R.string.diagnostics_title), subtitle = stringResource(R.string.diagnostics_summary), icon = Icons.Rounded.BugReport, onClick = onOpenDiagnostics)
                SettingNavRow(stringResource(R.string.settings_onboarding_again), icon = Icons.Rounded.Replay, onClick = onRestartOnboarding)
            }
            Text(
                "NOOR ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.BUILD_TYPE}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.DeleteForever, null) },
            title = { Text(stringResource(R.string.settings_delete_data)) },
            text = { Text(stringResource(R.string.settings_delete_confirm)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteAllData(onRestartOnboarding) }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotationSettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val c = state.settings.content

    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.rotation_title), onBack) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { SectionHeader(stringResource(R.string.rotation_trigger)) }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(8.dp)) {
                    listOf(
                        Triple(RotationTrigger.EVERY_UNLOCK, R.string.trigger_unlock, R.string.trigger_unlock_desc),
                        Triple(RotationTrigger.INTERVAL, R.string.trigger_interval, R.string.trigger_interval_desc),
                        Triple(RotationTrigger.MANUAL, R.string.trigger_manual, R.string.trigger_manual_desc),
                    ).forEach { (t, title, desc) ->
                        Row(
                            Modifier.fillMaxWidth().selectable(c.trigger == t, role = Role.RadioButton) { vm.setTrigger(t) }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = c.trigger == t, onClick = null)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                                Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (c.trigger == RotationTrigger.EVERY_UNLOCK) {
                item { SectionHeader(stringResource(R.string.unlock_change_after)) }
                item {
                    val per = state.settings.unlocksPerChange
                    val count by vm.unlockCount.collectAsStateWithLifecycle()
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(app.noor.data.prefs.UNLOCKS_PER_CHANGE_OPTIONS) { n ->
                                FilterChip(
                                    per == n, { vm.setUnlocksPerChange(n) },
                                    { Text(if (n == 1) stringResource(R.string.unlock_every_one) else stringResource(R.string.unlock_n, n)) },
                                )
                            }
                        }
                        if (per > 1) {
                            Spacer(Modifier.height(12.dp))
                            val left = (per - count).coerceAtLeast(1)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { count.toFloat() / per },
                                    modifier = Modifier.weight(1f),
                                    color = app.noor.ui.theme.Noor.colors.gold,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("$count / $per", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (left == 1) stringResource(R.string.unlock_next_now) else stringResource(R.string.unlock_next_in, left),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item { InfoNote(stringResource(R.string.unlock_best_effort), icon = Icons.Rounded.Info) }
            item { SectionHeader(stringResource(if (c.trigger == RotationTrigger.INTERVAL) R.string.rotation_interval else R.string.rotation_fallback)) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RotationInterval.entries.filter { c.trigger != RotationTrigger.INTERVAL || it != RotationInterval.OFF }) { i ->
                        FilterChip(c.fallbackInterval == i, { vm.setInterval(i) }, { Text(stringResource(i.label())) }, enabled = c.trigger != RotationTrigger.MANUAL)
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.rotation_source)) }
            item {
                SegmentedChoice(ContentFilter.entries, c.filter, {
                    stringResource(when (it) { ContentFilter.COMBINED -> R.string.filter_combined; ContentFilter.QURAN_ONLY -> R.string.filter_quran; ContentFilter.HADITH_ONLY -> R.string.filter_hadith })
                }, { vm.setFilter(it) })
            }
            item { SectionHeader(stringResource(R.string.rotation_length)) }
            item {
                SegmentedChoice(
                    app.noor.domain.model.ReminderLength.entries, c.maxLength,
                    {
                        stringResource(
                            when (it) {
                                app.noor.domain.model.ReminderLength.SHORT -> R.string.length_short
                                app.noor.domain.model.ReminderLength.MEDIUM -> R.string.length_medium
                                app.noor.domain.model.ReminderLength.ANY -> R.string.length_any
                            },
                        )
                    },
                    { vm.setMaxLength(it) },
                )
            }
            item { InfoNote(stringResource(R.string.rotation_length_note), icon = Icons.Rounded.Info) }
            item { SectionHeader(stringResource(R.string.rotation_avoid_recent, c.avoidRecentCount)) }
            item { Slider(c.avoidRecentCount.toFloat(), { vm.setAvoidRecent(it.toInt()) }, valueRange = 0f..200f, steps = 19) }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    SettingSwitchRow(stringResource(R.string.rotation_favourites_only), c.favouritesOnly, { vm.setFavouritesOnly(it) }, icon = Icons.Rounded.Favorite, subtitle = stringResource(R.string.rotation_favourites_only_desc))
                }
            }
            item { SectionHeader(stringResource(R.string.rotation_topics)) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.categories.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { cat ->
                                FilterChip(
                                    selected = cat.id !in c.excludedCategoryIds,
                                    onClick = { vm.toggleCategory(cat.id) },
                                    label = { Text(contentCategoryLabel(cat.id)?.let { stringResource(it) } ?: cat.name, maxLines = 2) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.wp_rotation)) }
            item {
                DestinationRotationCard(Icons.Rounded.Lock, stringResource(R.string.dest_lock), state.destinations[WallpaperDestination.LOCK]) { t -> vm.updateDestination(WallpaperDestination.LOCK, t) }
            }
            item {
                DestinationRotationCard(Icons.Rounded.Home, stringResource(R.string.dest_home), state.destinations[WallpaperDestination.HOME]) { t -> vm.updateDestination(WallpaperDestination.HOME, t) }
            }
            item { InfoNote(stringResource(R.string.wp_rotation_note), icon = Icons.Rounded.Info) }
            item {
                FilledTonalButton(onClick = { vm.rotateNow() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Rounded.Autorenew, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.rotation_now))
                }
            }
        }
    }
}

@Composable
internal fun DestinationRotationCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, pref: DestinationPreference?, update: ((DestinationPreference) -> DestinationPreference) -> Unit) {
    val enabled = pref?.rotationEnabled == true
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
        SettingSwitchRow(title, enabled, { v -> update { it.copy(rotationEnabled = v) } }, icon = icon, subtitle = stringResource(R.string.wp_rotation_independent))
        if (enabled) {
            SegmentedChoice(
                listOf(WallpaperRotationMode.WITH_REMINDER, WallpaperRotationMode.ON_UNLOCK, WallpaperRotationMode.INTERVAL),
                pref?.rotationMode ?: WallpaperRotationMode.WITH_REMINDER,
                {
                    stringResource(
                        when (it) {
                            WallpaperRotationMode.WITH_REMINDER -> R.string.wp_with_reminder
                            WallpaperRotationMode.ON_UNLOCK -> R.string.trigger_unlock
                            else -> R.string.trigger_interval
                        },
                    )
                },
                { m -> update { it.copy(rotationMode = m) } },
            )
            SettingSwitchRow(stringResource(R.string.rotation_favourites_only), pref?.favouritesOnly == true, { v -> update { it.copy(favouritesOnly = v) } })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val sources by vm.sources.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadSources() }
    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.about_title), onBack) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NoorMark(48.dp); Spacer(Modifier.width(12.dp))
                        Column {
                            Text("NOOR", style = MaterialTheme.typography.headlineMedium)
                            Text(stringResource(R.string.app_tagline), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.about_body), style = MaterialTheme.typography.bodyMedium)
                }
            }
            item { InfoNote(stringResource(R.string.about_not_authority)) }
            item {
                val ver by vm.contentVersion.collectAsStateWithLifecycle()
                val res by vm.contentSyncResult.collectAsStateWithLifecycle()
                val busy by vm.contentSyncing.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { vm.loadContentVersion() }
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.content_updates), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.content_version, java.time.Instant.ofEpochSecond(ver.toLong()).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(if (vm.contentSyncEnabled) R.string.content_updates_desc else R.string.content_updates_off), style = MaterialTheme.typography.bodySmall)
                    res?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(
                                when (it) {
                                    app.noor.data.seed.RemoteContentSync.Result.UPDATED -> R.string.content_sync_updated
                                    app.noor.data.seed.RemoteContentSync.Result.UP_TO_DATE -> R.string.content_sync_uptodate
                                    app.noor.data.seed.RemoteContentSync.Result.DISABLED -> R.string.content_updates_off
                                    app.noor.data.seed.RemoteContentSync.Result.FAILED -> R.string.content_sync_failed
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium, color = Noor.colors.gold,
                        )
                    }
                    if (vm.contentSyncEnabled) {
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.material3.OutlinedButton(onClick = { vm.checkContentNow() }, enabled = !busy) {
                            Text(stringResource(if (busy) R.string.content_checking else R.string.content_check_now))
                        }
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.about_sources)) }
            items(sources, key = { it.id }) { s ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(s.name, style = MaterialTheme.typography.titleMedium)
                    s.edition?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Noor.colors.gold) }
                    Spacer(Modifier.height(8.dp))
                    Text(s.notice, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Text("${stringResource(R.string.detail_license)}: ${s.licenseName}", style = MaterialTheme.typography.labelMedium)
                    s.url?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                }
            }
            item { SectionHeader(stringResource(R.string.about_other_licenses)) }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.about_fonts), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.about_wallpapers), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.about_open_source), style = MaterialTheme.typography.bodySmall)
                }
            }
            item { SectionHeader(stringResource(R.string.section_privacy)) }
            item { GlassCard(Modifier.fillMaxWidth()) { Text(stringResource(R.string.privacy_full), style = MaterialTheme.typography.bodySmall) } }
            item { InfoNote(stringResource(R.string.backup_note), icon = androidx.compose.material.icons.Icons.Rounded.CloudDone) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val d by vm.diagnostics.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadDiagnostics() }
    val fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.diagnostics_title), onBack) }) { pad ->
        val diag = d
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (diag == null) return@LazyColumn
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    DiagRow("Device", "${diag.device.manufacturer} ${diag.device.model}")
                    DiagRow("Android", "${diag.device.release} (API ${diag.device.sdkInt})")
                    DiagRow("Build", "${diag.buildType} · unreviewed preview=${diag.allowUnreviewed}")
                    DiagRow("Wallpaper supported", diag.device.wallpaperSupported.toString())
                    DiagRow("Set wallpaper allowed", diag.device.setWallpaperAllowed.toString())
                    DiagRow("Separate lock wallpaper", diag.device.separateLockWallpaper.toString())
                    DiagRow("System AOD setting", diag.device.systemAodEnabled?.toString() ?: "not exposed by OEM")
                    DiagRow("Third-party AOD rendering", "not supported (platform)")
                    DiagRow("Location permission", diag.device.locationPermission.toString())
                    DiagRow("Notifications allowed", diag.notificationsAllowed.toString())
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    DiagRow("Unlock receiver registered", diag.unlockRegistered.toString())
                    DiagRow("Last unlock delivered", diag.lastUnlockAt?.let { fmt.format(Date(it)) } ?: "none this process")
                    DiagRow("Last rotation", diag.lastRotatedAt?.let { fmt.format(Date(it)) } ?: "—")
                    DiagRow("History rows", diag.historyCount.toString())
                    DiagRow("Local issue reports", diag.reportCount.toString())
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("Content by status", style = MaterialTheme.typography.titleSmall)
                    diag.counts.forEach { (k, v) -> DiagRow(k, v.toString()) }
                }
            }
            if (diag.device.oemBatteryNote) item { InfoNote(stringResource(R.string.diag_oem_note)) }
        }
    }
}

@Composable
private fun DiagRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(v, style = MaterialTheme.typography.bodySmall)
    }
}
