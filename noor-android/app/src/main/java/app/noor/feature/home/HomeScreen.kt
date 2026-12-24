package app.noor.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import app.noor.domain.model.RotationInterval
import app.noor.domain.model.RotationTrigger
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
import app.noor.ui.components.SettingSwitchRow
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
    /** The wallpapers NOOR set on each screen (null: not set by NOOR). */
    val lockWallpaper: Wallpaper? = null,
    val homeWallpaper: Wallpaper? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val prayerLog: app.noor.data.prayer.PrayerLogRepository,
    private val fastLog: app.noor.data.prayer.FastLogRepository,
    private val settings: SettingsRepository,
    private val content: ContentRepository,
    prayers: PrayerRepository,
    private val wallpapers: app.noor.data.repository.WallpaperRepositoryImpl,
    private val coordinator: RotationCoordinator,
    private val reminders: app.noor.notifications.PrayerReminderScheduler,
) : ViewModel() {

    /** True when NOOR set a static lock wallpaper (not the live one): unlock refresh is unreliable then. */
    private val staticLock = kotlinx.coroutines.flow.MutableStateFlow(false)
    fun refreshLiveState() {
        viewModelScope.launch {
            val lock = wallpapers.observeDestinationPreferences().first()[WallpaperDestination.LOCK]
            staticLock.value = lock?.lastAppliedAt != null && !wallpapers.isLiveOnLock()
            liveOnHome.value = wallpapers.isLiveOnHome()
        }
    }

    /** NOOR's live wallpaper covers the home screen too, showing the lock screen's design there. */
    val liveOnHome = kotlinx.coroutines.flow.MutableStateFlow(false)
    val showLiveBanner: StateFlow<Boolean> = staticLock

    suspend fun liveIntent(): android.content.Intent {
        val id = wallpapers.observeDestinationPreferences().first()[WallpaperDestination.LOCK]?.selectedWallpaperId
            ?: wallpapers.catalog().first().id
        return wallpapers.prepareLive(id)
    }

    private val today = prayers.observeToday()
    private val tomorrow = today.flatMapLatest { t -> flow { emit(t?.let { prayers.schedule(it.date.plusDays(1)) }) } }
    private val yesterday = today.flatMapLatest { t -> flow { emit(t?.let { prayers.schedule(it.date.minusDays(1)) }) } }

    /** What the prayer tracker needs beyond today's times: last night's (shown until Fajr) and the ticks. */
    val tracker: StateFlow<Pair<PrayerDaySchedule?, Map<java.time.LocalDate, Set<app.noor.domain.model.PrayerName>>>> =
        combine(yesterday, prayerLog.log) { y, log -> y to log }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null to emptyMap())

    /** The days ticked as fasted (Ramadan mode). */
    val fasted: StateFlow<Set<java.time.LocalDate>> = fastLog.fasted.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggleFast(date: java.time.LocalDate) = viewModelScope.launch { fastLog.toggle(date) }

    /** Ticks or unticks a prayer on the tracker's day; the notifications and the home-screen widgets follow. */
    fun togglePrayed(date: java.time.LocalDate, p: app.noor.domain.model.PrayerName) = viewModelScope.launch {
        app.noor.notifications.PrayerTracker.toggle(context, date, p)
        app.noor.widget.NoorWidgets.updateAllAsync(context)
    }

    val state: StateFlow<HomeUiState> = combine(
        settings.settings, content.observeActiveContent(), today, tomorrow, wallpapers.observeDestinationPreferences(),
    ) { s, active, t, tm, dest ->
        val lockId = dest[WallpaperDestination.LOCK]?.selectedWallpaperId ?: s.previewWallpaperId
        HomeUiState(
            loading = false, settings = s, active = active, today = t, tomorrow = tm, destinations = dest,
            previewWallpaper = (lockId?.let { wallpapers.byId(it) }) ?: wallpapers.catalog().first(),
            lockWallpaper = dest[WallpaperDestination.LOCK]?.selectedWallpaperId?.let { wallpapers.byId(it) },
            homeWallpaper = dest[WallpaperDestination.HOME]?.selectedWallpaperId?.let { wallpapers.byId(it) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch { coordinator.reconcileOnForeground() }
    }

    /** Prayer alerts on or off, from the Home screen's own switch (the same setting as in Prayer settings). */
    fun setPrayerAlerts(enabled: Boolean) = viewModelScope.launch {
        settings.updatePrayer { it.copy(notificationsEnabled = enabled) }
        reminders.scheduleNext()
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
    onOpenQibla: () -> Unit = {},
    onOpenPrayer: () -> Unit,
    onOpenReminder: (String) -> Unit,
    onOpenWidgets: () -> Unit = {},
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val showLiveBanner by vm.showLiveBanner.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { vm.refreshLiveState(); onPauseOrDispose { } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val livePicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        vm.refreshLiveState()
    }
    // Prayer alerts: Android 13+ asks for permission the first time the switch is turned on.
    val context = androidx.compose.ui.platform.LocalContext.current
    var canNotify by remember { mutableStateOf(app.noor.notifications.NotificationChannels.canPost(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        canNotify = app.noor.notifications.NotificationChannels.canPost(context)
        onPauseOrDispose { }
    }
    fun openNotificationSettings() {
        runCatching {
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }
    var askedAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = app.noor.notifications.NotificationChannels.canPost(context)
        vm.setPrayerAlerts(granted)
        // An answer that comes at once means Android did not ask (it was refused before): only the
        // phone's own notification settings can allow it now.
        if (!granted && android.os.SystemClock.elapsedRealtime() - askedAt < 400) openNotificationSettings()
    }
    val now by rememberNow(state.settings.clock.showSeconds)
    val lang = currentLanguage()
    val locale = currentLocale()
    val tracker by vm.tracker.collectAsStateWithLifecycle()
    val fasted by vm.fasted.collectAsStateWithLifecycle()
    val current = state.today?.let { PrayerTimeCalculator.currentPrayer(it, state.tomorrow, now.toInstant(), tracker.first) }

    val trackerDay = state.today?.let { app.noor.domain.prayer.PrayerStreak.day(now, it, tracker.first, tracker.second) }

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
                // The streak, where it is seen first. It is there from day nought.
                trackerDay?.let {
                    Spacer(Modifier.width(10.dp))
                    app.noor.feature.prayer.StreakBadge(it.streak, lang, onClick = onOpenPrayer)
                }
            }
        }

        if (state.loading) {
            item { LoadingState() }
            return@LazyColumn
        }

        // Hero: the lock screen as it is now, with everything that changes it right beside it.
        item {
            val liveOnHome by vm.liveOnHome.collectAsStateWithLifecycle()
            // With large text the shortcuts need the room more than the preview does.
            val previewWidth = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) 104.dp else 132.dp
            LockScreenCard(state.lockWallpaper, state.homeWallpaper ?: state.lockWallpaper.takeIf { liveOnHome }, onOpenPreview, onOpenClock, onOpenWallpapers, onOpenAod) {
                state.previewWallpaper?.let { pw ->
                    app.noor.ui.components.RealLockScreen(
                        pw, Modifier.width(previewWidth),
                        refreshKey = listOf(state.settings, state.active?.content?.id),
                    )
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

        // Prayer
        item {
            SectionHeader(stringResource(R.string.nav_prayer), action = stringResource(R.string.action_all_times), onAction = onOpenPrayer)
            if (current != null) {
                app.noor.feature.prayer.CurrentPrayerHero(current, now, lang, compact = true, done = trackerDay?.done)
            } else {
                GlassCard(Modifier.fillMaxWidth(), onClick = onOpenPrayer) {
                    Text(stringResource(R.string.home_prayer_setup), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.home_prayer_setup_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // The day's five prayers with their times, each to tick once prayed; the streak they keep is at the top.
        state.today?.let { today ->
            item {
                val day = trackerDay ?: return@item
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    app.noor.feature.prayer.PrayerDayChips(today.times.filter { it.name.isPrayer }, day, now, lang, current) { vm.togglePrayed(day.date, it) }
                    app.noor.feature.prayer.TrackerNote(day, now, lang)
                }
            }
        }

        // Ramadan mode: the countdown to iftar or to the end of suhoor, and the month's fasts to tick.
        state.today?.let { today ->
            val clock = state.settings.clock
            val hijri = app.noor.data.hijri.HijriDates.resolve(now.toLocalDate(), clock.hijriCalendar, clock.hijriOffsetDays)
            val times = app.noor.domain.prayer.Fasting.times(now, today, state.tomorrow)
            if (times != null && state.settings.prayer.ramadanMode.active(hijri.month)) {
                item {
                    val days = remember(now.toLocalDate(), clock.hijriCalendar, clock.hijriOffsetDays) {
                        app.noor.data.hijri.HijriDates.monthDays(now.toLocalDate(), clock.hijriCalendar, clock.hijriOffsetDays)
                    }
                    app.noor.feature.prayer.FastingCard(times, now, lang, app.noor.data.hijri.HijriDates.monthName(hijri.month, lang), days, fasted) { vm.toggleFast(it) }
                }
            }
        }

        // Prayer alerts, switched on or off right here. Which prayers, and the rest, are in Prayer settings.
        if (state.settings.location != null) {
            item {
                PrayerAlertsCard(checked = state.settings.prayer.notificationsEnabled && canNotify) { on ->
                    when {
                        !on || canNotify -> vm.setPrayerAlerts(on)
                        android.os.Build.VERSION.SDK_INT >= 33 -> {
                            askedAt = android.os.SystemClock.elapsedRealtime()
                            notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                        // Older Android: notifications were turned off for the app in the phone's settings.
                        else -> { vm.setPrayerAlerts(true); openNotificationSettings() }
                    }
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
                        // Says when the reminder really changes, following the user's own setting.
                        val prefs = state.settings.content
                        val everyN = state.settings.unlocksPerChange
                        Text(
                            when {
                                prefs.trigger == RotationTrigger.INTERVAL && prefs.fallbackInterval != RotationInterval.OFF ->
                                    stringResource(R.string.home_rotation_interval, stringResource(prefs.fallbackInterval.label()))
                                prefs.trigger != RotationTrigger.EVERY_UNLOCK -> stringResource(R.string.home_rotation_manual)
                                everyN > 1 -> stringResource(R.string.home_rotation_unlock_n, everyN)
                                else -> stringResource(R.string.home_rotation_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onOpenContentSettings) { Icon(Icons.Rounded.Tune, stringResource(R.string.rotation_title), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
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

        // The Name of the day follows the reminder.
        item { app.noor.feature.names.NameOfTheDayCard(onOpenNames) }

        item { app.noor.feature.qibla.QiblaCard(onOpenQibla) }
        item { app.noor.feature.mosques.NearbyMosquesCard(onOpenMosques) }
        item {
            GlassCard(Modifier.fillMaxWidth(), onClick = onOpenWidgets, contentPadding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    app.noor.ui.components.IconTile(androidx.compose.material.icons.Icons.Rounded.Widgets)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.widgets_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.widgets_summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

/** "Notify me at prayer times", on Home itself. */
@Composable
internal fun PrayerAlertsCard(checked: Boolean, onChange: (Boolean) -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
        SettingSwitchRow(
            title = stringResource(R.string.notif_enable),
            subtitle = stringResource(R.string.home_notify_desc),
            icon = Icons.Rounded.NotificationsActive,
            checked = checked,
            onChange = onChange,
        )
    }
}

/**
 * "Your lock screen": the live [preview] with, beside it, the wallpapers NOOR set and a shortcut to
 * every screen that changes what the preview shows. Tapping the card itself opens the full preview.
 */
@Composable
internal fun LockScreenCard(
    lockWallpaper: Wallpaper?,
    homeWallpaper: Wallpaper?,
    onOpenPreview: () -> Unit,
    onOpenClock: () -> Unit,
    onOpenWallpapers: () -> Unit,
    onOpenAod: () -> Unit,
    preview: @Composable () -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onOpenPreview, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            preview()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_preview_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 6.dp))
                Spacer(Modifier.height(6.dp))
                DestinationLine(Icons.Rounded.Lock, stringResource(R.string.dest_lock), lockWallpaper)
                DestinationLine(Icons.Rounded.Home, stringResource(R.string.dest_home), homeWallpaper)
                Spacer(Modifier.height(6.dp))
                HeroAction(Icons.Rounded.PhoneAndroid, R.string.qa_preview, onOpenPreview)
                HeroAction(Icons.Rounded.Schedule, R.string.qa_clock, onOpenClock)
                HeroAction(Icons.Rounded.Wallpaper, R.string.qa_wallpaper, onOpenWallpapers)
                HeroAction(Icons.Rounded.DarkMode, R.string.qa_aod, onOpenAod)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.preview_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** One shortcut in the lock-screen card: where to change that part of the lock screen. */
@Composable
private fun HeroAction(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Noor.colors.gold, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

/** Which wallpaper NOOR set on a screen, by its name (never the internal id). */
@Composable
private fun DestinationLine(icon: ImageVector, screen: String, wallpaper: Wallpaper?) {
    val name = wallpaper?.let { app.noor.feature.wallpapers.wallpaperName(it) } ?: stringResource(R.string.dest_not_set)
    Row(Modifier.padding(start = 6.dp, top = 2.dp, bottom = 2.dp).semantics(mergeDescendants = true) { contentDescription = "$screen: $name" }, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (wallpaper != null) Noor.colors.gold else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(name, style = MaterialTheme.typography.labelMedium, color = if (wallpaper != null) Noor.colors.gold else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
