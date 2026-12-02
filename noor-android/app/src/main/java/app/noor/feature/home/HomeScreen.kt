package app.noor.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.noor.background.RotationCoordinator
import app.noor.data.prefs.AppSettings
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.ContentWithUserState
import app.noor.domain.model.DestinationPreference
import app.noor.domain.model.PrayerDaySchedule
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.prayer.PrayerTimeCalculator
import app.noor.domain.repository.ContentRepository
import app.noor.domain.repository.PrayerRepository
import app.noor.domain.repository.WallpaperRepository
import app.noor.R
import app.noor.feature.prayer.icon
import app.noor.ui.components.EmptyState
import app.noor.ui.components.GlassCard
import app.noor.ui.components.LoadingState
import app.noor.ui.components.LockScreenPreview
import app.noor.ui.components.NoorMark
import app.noor.ui.components.ReferenceRow
import app.noor.ui.components.ReminderText
import app.noor.ui.components.SectionHeader
import app.noor.ui.components.TimeLabel
import app.noor.ui.theme.Noor
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.currentLanguage
import app.noor.ui.util.currentLocale
import app.noor.ui.util.label
import app.noor.ui.util.rememberNow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val loading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val active: ContentWithUserState? = null,
    val today: PrayerDaySchedule? = null,
    val tomorrow: PrayerDaySchedule? = null,
    val destinations: Map<WallpaperDestination, DestinationPreference> = emptyMap(),
    val previewWallpaper: Wallpaper? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    settings: SettingsRepository,
    private val content: ContentRepository,
    prayers: PrayerRepository,
    private val wallpapers: app.noor.data.repository.WallpaperRepositoryImpl,
    private val coordinator: RotationCoordinator,
) : ViewModel() {

    /** True when NOOR set a static lock wallpaper (not the live one): unlock refresh is unreliable then. */
    private val staticLock = kotlinx.coroutines.flow.MutableStateFlow(false)
    fun refreshLiveState() {
        viewModelScope.launch {
            val lock = wallpapers.observeDestinationPreferences().first()[WallpaperDestination.LOCK]
            staticLock.value = lock?.lastAppliedAt != null && !wallpapers.isLiveOnLock()
        }
    }
    val showLiveBanner: StateFlow<Boolean> = staticLock

    suspend fun liveIntent(): android.content.Intent {
        val id = wallpapers.observeDestinationPreferences().first()[WallpaperDestination.LOCK]?.selectedWallpaperId
            ?: wallpapers.catalog().first().id
        return wallpapers.prepareLive(id)
    }

    private val today = prayers.observeToday()
    private val tomorrow = today.flatMapLatest { t -> flow { emit(t?.let { prayers.schedule(it.date.plusDays(1)) }) } }

    val state: StateFlow<HomeUiState> = combine(
        settings.settings, content.observeActiveContent(), today, tomorrow, wallpapers.observeDestinationPreferences(),
    ) { s, active, t, tm, dest ->
        val lockId = dest[WallpaperDestination.LOCK]?.selectedWallpaperId ?: s.previewWallpaperId
        HomeUiState(
            loading = false, settings = s, active = active, today = t, tomorrow = tm, destinations = dest,
            previewWallpaper = (lockId?.let { wallpapers.byId(it) }) ?: wallpapers.catalog().first(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch { coordinator.reconcileOnForeground() }
    }

    fun next() = viewModelScope.launch { coordinator.nextNow() }
    fun toggleFavourite() = viewModelScope.launch { state.value.active?.let { content.setFavourite(it.content.id, !it.isFavourite) } }
}

@Composable
fun HomeScreen(
    onOpenClock: () -> Unit,
    onOpenWallpapers: () -> Unit,
    onOpenContentSettings: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenAod: () -> Unit,
    onOpenNames: () -> Unit,
    onOpenMosques: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenReminder: (String) -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val showLiveBanner by vm.showLiveBanner.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { vm.refreshLiveState(); onPauseOrDispose { } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val livePicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        vm.refreshLiveState()
    }
    val now by rememberNow(state.settings.clock.showSeconds)
    val lang = currentLanguage()
    val locale = currentLocale()
    val current = state.today?.let { PrayerTimeCalculator.currentPrayer(it, state.tomorrow, now.toInstant()) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NoorMark(40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.home_greeting), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        TimeFmt.hijri(now.toLocalDate(), ClockNumerals.LOCALE, lang, locale, state.settings.clock.hijriOffsetDays, state.settings.clock.hijriCalendar),
                        style = MaterialTheme.typography.bodyMedium, color = Noor.colors.gold,
                    )
                }
            }
        }

        if (state.loading) {
            item { LoadingState() }
            return@LazyColumn
        }

        // Hero: preview + current prayer
        item {
            GlassCard(Modifier.fillMaxWidth(), onClick = onOpenPreview, contentPadding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    state.previewWallpaper?.let { pw ->
                        app.noor.ui.components.RealLockScreen(
                            pw, Modifier.width(132.dp),
                            refreshKey = listOf(state.settings, state.active?.content?.id),
                        )
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.home_preview_title), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.home_preview_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        DestinationLine(stringResource(R.string.dest_lock), state.destinations[WallpaperDestination.LOCK]?.selectedWallpaperId)
                        DestinationLine(stringResource(R.string.dest_home), state.destinations[WallpaperDestination.HOME]?.selectedWallpaperId)
                        Text(stringResource(R.string.preview_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (showLiveBanner) {
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Noor.colors.gold.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Noor.colors.gold, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.live_banner_title), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(stringResource(R.string.live_banner_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.material3.Button(
                        onClick = { scope.launch { runCatching { livePicker.launch(vm.liveIntent()) } } },
                        modifier = Modifier.fillMaxWidth(),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Noor.colors.gold, contentColor = androidx.compose.ui.graphics.Color.Black),
                    ) { Text(stringResource(R.string.live_banner_action)) }
                    Text(stringResource(R.string.apply_live_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }

        // Today's reminder
        item {
            SectionHeader(stringResource(R.string.home_reminder), action = stringResource(R.string.action_details), onAction = state.active?.let { a -> { onOpenReminder(a.content.id) } })
            val active = state.active
            if (active == null) {
                EmptyState(stringResource(R.string.reminders_empty_title), stringResource(R.string.home_reminder_empty))
            } else {
                GlassCard(Modifier.fillMaxWidth(), onClick = { onOpenReminder(active.content.id) }, contentPadding = PaddingValues(22.dp)) {
                    AnimatedContent(active.content, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "reminder") { c ->
                        Column {
                            ReminderText(c, state.settings.content.translationLanguage, state.settings.content.showArabic)
                            Spacer(Modifier.height(16.dp))
                            ReferenceRow(c, lang)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.home_rotation_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { vm.toggleFavourite() }) {
                            Icon(
                                if (active.isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                stringResource(if (active.isFavourite) R.string.cd_unfavourite else R.string.cd_favourite),
                                tint = Noor.colors.gold,
                            )
                        }
                        FilledTonalIconButton(onClick = { vm.next() }) { Icon(Icons.Rounded.Refresh, stringResource(R.string.cd_next_reminder)) }
                    }
                }
            }
        }

        // Prayer
        item {
            SectionHeader(stringResource(R.string.nav_prayer), action = stringResource(R.string.action_all_times), onAction = onOpenPrayer)
            if (current != null) {
                app.noor.feature.prayer.CurrentPrayerHero(current, now, lang, compact = true)
            } else {
                GlassCard(Modifier.fillMaxWidth(), onClick = onOpenPrayer) {
                    Text(stringResource(R.string.home_prayer_setup), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.home_prayer_setup_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        state.today?.let { today ->
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(today.times.filter { it.name.isPrayer }) { p ->
                        val isNext = current != null && current.name == p.name && current.start.toInstant() == p.time.toInstant()
                        Column(
                            Modifier.clip(RoundedCornerShape(18.dp))
                                .background(if (isNext) Noor.colors.gold.copy(alpha = 0.14f) else Noor.colors.cardSurface)
                                .border(1.dp, if (isNext) Noor.colors.gold.copy(alpha = 0.5f) else Noor.colors.cardBorder, RoundedCornerShape(18.dp))
                                .clickable(role = Role.Button, onClick = onOpenPrayer)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(p.name.icon(), null, tint = Noor.colors.gold, modifier = Modifier.size(18.dp))
                            Text(stringResource(p.name.label()), style = MaterialTheme.typography.labelMedium)
                            TimeLabel(p.time, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }

        item { app.noor.feature.mosques.NearbyMosquesCard(onOpenMosques) }
        item { app.noor.feature.names.NameOfTheDayCard(onOpenNames) }

        // Quick actions (S04)
        item {
            SectionHeader(stringResource(R.string.home_quick_actions))
            val actions = listOf(
                QuickAction(Icons.Rounded.Schedule, R.string.qa_clock, onOpenClock),
                QuickAction(Icons.Rounded.Wallpaper, R.string.qa_wallpaper, onOpenWallpapers),
                QuickAction(Icons.Rounded.AutoStories, R.string.qa_content, onOpenContentSettings),
                QuickAction(Icons.Rounded.PhoneAndroid, R.string.qa_preview, onOpenPreview),
                QuickAction(Icons.Rounded.DarkMode, R.string.qa_aod, onOpenAod),
                QuickAction(Icons.Rounded.AutoAwesome, R.string.qa_next, { vm.next() }),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                actions.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { a -> QuickActionTile(a, Modifier.weight(1f)) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

private data class QuickAction(val icon: ImageVector, val label: Int, val onClick: () -> Unit)

@Composable
private fun QuickActionTile(a: QuickAction, modifier: Modifier) {
    GlassCard(modifier.heightIn(min = 96.dp), onClick = a.onClick, contentPadding = PaddingValues(14.dp)) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Noor.colors.gold.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(a.icon, null, tint = Noor.colors.gold, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(a.label), style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DestinationLine(label: String, wallpaperId: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label: ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(wallpaperId ?: stringResource(R.string.dest_not_set), style = MaterialTheme.typography.labelMedium, color = if (wallpaperId != null) Noor.colors.gold else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
