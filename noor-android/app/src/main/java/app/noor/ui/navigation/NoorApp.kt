package app.noor.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.noor.R
import app.noor.data.prefs.AppSettings
import app.noor.feature.clock.ClockStudioScreen
import app.noor.feature.content.ReminderDetailScreen
import app.noor.feature.content.RemindersScreen
import app.noor.feature.home.HomeScreen
import app.noor.feature.onboarding.OnboardingScreen
import app.noor.feature.prayer.CityPickerScreen
import app.noor.feature.prayer.PrayerScreen
import app.noor.feature.prayer.PrayerSettingsScreen
import app.noor.feature.preview.AodScreen
import app.noor.feature.preview.LockPreviewScreen
import app.noor.feature.settings.AboutScreen
import app.noor.feature.settings.DiagnosticsScreen
import app.noor.feature.settings.RotationSettingsScreen
import app.noor.feature.settings.SettingsScreen
import app.noor.feature.wallpapers.WallpaperDetailScreen
import app.noor.feature.wallpapers.WallpaperGalleryScreen
import app.noor.ui.components.NoorBackground

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val WALLPAPERS = "wallpapers"
    const val WALLPAPER = "wallpaper/{id}"
    const val REMINDERS = "reminders"
    const val REMINDER = "reminder/{id}"
    const val PRAYER = "prayer"
    const val PRAYER_SETTINGS = "prayer/settings"
    const val CITY = "prayer/city"
    const val SETTINGS = "settings"
    const val ROTATION = "settings/rotation"
    const val ABOUT = "settings/about"
    const val DIAGNOSTICS = "settings/diagnostics"
    const val CLOCK = "clock"
    const val PREVIEW = "preview"
    const val AOD = "aod"
    const val NAMES = "names"
    const val MOSQUES = "mosques"
    const val QIBLA = "qibla"
    const val WIDGETS = "widgets"

    fun wallpaper(id: String) = "wallpaper/$id"
    fun reminder(id: String) = "reminder/$id"
}

private data class TopDest(val route: String, val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val topLevel = listOf(
    TopDest(Routes.HOME, R.string.nav_home, Icons.Outlined.Home, Icons.Rounded.Home),
    TopDest(Routes.WALLPAPERS, R.string.nav_wallpapers, Icons.Outlined.Wallpaper, Icons.Rounded.Wallpaper),
    TopDest(Routes.REMINDERS, R.string.nav_reminders, Icons.Outlined.AutoStories, Icons.Rounded.AutoStories),
    TopDest(Routes.PRAYER, R.string.nav_prayer, Icons.Outlined.Mosque, Icons.Rounded.Mosque),
    TopDest(Routes.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings, Icons.Rounded.Settings),
)

/**
 * App shell. The five top-level screens live in one swipeable pager (Home, Wallpapers, Reminders,
 * Prayer, Settings) kept in sync with the bottom bar; detail screens are regular routes on top.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoorApp(settings: AppSettings, open: String? = null, onOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val onMain = entry?.destination?.route == Routes.HOME
    val pager = rememberPagerState { topLevel.size }
    val scope = rememberCoroutineScope()

    fun goTo(route: String) {
        val index = topLevel.indexOfFirst { it.route == route }.coerceAtLeast(0)
        if (!onMain) nav.popBackStack(Routes.HOME, inclusive = false)
        scope.launch { if (settings.reducedMotion) pager.scrollToPage(index) else pager.animateScrollToPage(index) }
    }

    // A home-screen widget asked for a screen: a tab of the pager, or a screen on top of it.
    androidx.compose.runtime.LaunchedEffect(open) {
        val route = open ?: return@LaunchedEffect
        if (settings.onboardingComplete) {
            runCatching {
                if (topLevel.any { it.route == route }) {
                    goTo(route)
                } else {
                    nav.popBackStack(Routes.HOME, inclusive = false)
                    nav.navigate(route) { launchSingleTop = true }
                }
            }
        }
        onOpened()
    }

    // Back on another tab returns to Home before leaving the app.
    BackHandler(enabled = onMain && pager.currentPage != 0) {
        scope.launch { pager.animateScrollToPage(0) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (onMain) {
                NoorBottomBar(pager.currentPage) { goTo(topLevel[it].route) }
            }
        },
    ) { padding ->
        NoorBackground {
            Box(Modifier.fillMaxSize().padding(padding)) {
                NavHost(
                    navController = nav,
                    startDestination = if (settings.onboardingComplete) Routes.HOME else Routes.ONBOARDING,
                    enterTransition = { fadeEnter(settings.reducedMotion) },
                    exitTransition = { fadeExit(settings.reducedMotion) },
                    popEnterTransition = { fadeEnter(settings.reducedMotion) },
                    popExitTransition = { fadeExit(settings.reducedMotion) },
                ) {
                    composable(Routes.ONBOARDING) {
                        OnboardingScreen(onDone = {
                            nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                        })
                    }
                    composable(Routes.HOME) {
                        HorizontalPager(
                            state = pager,
                            modifier = Modifier.fillMaxSize(),
                            beyondViewportPageCount = 1,
                            key = { topLevel[it].route },
                        ) { page ->
                            when (topLevel[page].route) {
                                Routes.HOME -> HomeScreen(
                                    onOpenClock = { nav.navigate(Routes.CLOCK) },
                                    onOpenWallpapers = { goTo(Routes.WALLPAPERS) },
                                    onOpenContentSettings = { nav.navigate(Routes.ROTATION) },
                                    onOpenPreview = { nav.navigate(Routes.PREVIEW) },
                                    onOpenAod = { nav.navigate(Routes.AOD) },
                                    onOpenNames = { nav.navigate(Routes.NAMES) },
                                    onOpenMosques = { nav.navigate(Routes.MOSQUES) },
                                    onOpenQibla = { nav.navigate(Routes.QIBLA) },
                                    onOpenWidgets = { nav.navigate(Routes.WIDGETS) },
                                    onOpenPrayer = { goTo(Routes.PRAYER) },
                                    onOpenReminder = { nav.navigate(Routes.reminder(it)) },
                                )
                                Routes.WALLPAPERS -> WallpaperGalleryScreen(onOpen = { nav.navigate(Routes.wallpaper(it)) }, onOpenRotation = { nav.navigate(Routes.ROTATION) })
                                Routes.REMINDERS -> RemindersScreen(onOpen = { nav.navigate(Routes.reminder(it)) }, onOpenSettings = { nav.navigate(Routes.ROTATION) })
                                Routes.PRAYER -> PrayerScreen(onOpenSettings = { nav.navigate(Routes.PRAYER_SETTINGS) }, onChooseCity = { nav.navigate(Routes.CITY) }, onOpenMosques = { nav.navigate(Routes.MOSQUES) }, onOpenQibla = { nav.navigate(Routes.QIBLA) })
                                else -> SettingsScreen(
                                    onOpenRotation = { nav.navigate(Routes.ROTATION) },
                                    onOpenPrayer = { nav.navigate(Routes.PRAYER_SETTINGS) },
                                    onOpenClock = { nav.navigate(Routes.CLOCK) },
                                    onOpenPreview = { nav.navigate(Routes.PREVIEW) },
                                    onOpenAod = { nav.navigate(Routes.AOD) },
                                    onOpenAbout = { nav.navigate(Routes.ABOUT) },
                                    onOpenDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) },
                                    onOpenReminders = { goTo(Routes.REMINDERS) },
                                    onRestartOnboarding = { nav.navigate(Routes.ONBOARDING) { popUpTo(0) } },
                                    onOpenRoute = { r -> if (topLevel.any { it.route == r }) goTo(r) else nav.navigate(r) },
                                )
                            }
                        }
                    }
                    composable(Routes.WALLPAPER, arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                        WallpaperDetailScreen(onBack = { nav.popBackStack() })
                    }
                    composable(Routes.REMINDER, arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                        ReminderDetailScreen(onBack = { nav.popBackStack() })
                    }
                    composable(Routes.PRAYER_SETTINGS) { PrayerSettingsScreen(onBack = { nav.popBackStack() }, onChooseCity = { nav.navigate(Routes.CITY) }) }
                    composable(Routes.CITY) { CityPickerScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.ROTATION) { RotationSettingsScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.ABOUT) { AboutScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.DIAGNOSTICS) { DiagnosticsScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.CLOCK) { ClockStudioScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.PREVIEW) { LockPreviewScreen(onBack = { nav.popBackStack() }, onOpenClock = { nav.navigate(Routes.CLOCK) }) }
                    composable(Routes.AOD) { AodScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.NAMES) { app.noor.feature.names.NamesScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.QIBLA) { app.noor.feature.qibla.QiblaScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.MOSQUES) { app.noor.feature.mosques.MosquesScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.WIDGETS) { app.noor.feature.widgets.WidgetsScreen(onBack = { nav.popBackStack() }) }
                }
            }
        }
    }
}

private fun AnimatedContentTransitionScope<*>.fadeEnter(reduced: Boolean): EnterTransition =
    if (reduced) EnterTransition.None else fadeIn(tween(220)) + slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(260), initialOffset = { it / 12 })

private fun AnimatedContentTransitionScope<*>.fadeExit(reduced: Boolean): ExitTransition =
    if (reduced) ExitTransition.None else fadeOut(tween(180))

/**
 * Bottom bar for the five top-level tabs. Labels never wrap ("Wallpape / rs"):
 *  - normal font sizes: the standard bar; labels grow with the font setting only up to 1.3x and
 *    shrink to fit their fifth of the width;
 *  - large font sizes (1.3x+, or whenever a label still cannot fit): the selected tab takes double
 *    width and shows its full label; the others are icons only, with their names kept for TalkBack.
 */
@Composable
internal fun NoorBottomBar(current: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    var labelOverflow by androidx.compose.runtime.remember(fontScale) { androidx.compose.runtime.mutableStateOf(false) }
    val compact = fontScale >= 1.3f || labelOverflow
    val base = MaterialTheme.typography.labelMedium
    val labelStyle = base.copy(fontSize = app.noor.ui.components.cappedSp(base.fontSize))
    val indicator = MaterialTheme.colorScheme.primaryContainer
    NavigationBar(modifier, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        topLevel.forEachIndexed { i, t ->
            val selected = current == i
            if (compact) {
                CompactTab(t, selected, labelStyle, indicator) { onSelect(i) }
            } else {
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(i) },
                    icon = { Icon(if (selected) t.selectedIcon else t.icon, contentDescription = null) },
                    label = {
                        app.noor.ui.components.FitText(
                            stringResource(t.label), style = labelStyle, minScale = 0.85f,
                            onFit = { fits -> if (!fits && !labelOverflow) labelOverflow = true },
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = indicator,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.CompactTab(
    t: TopDest,
    selected: Boolean,
    labelStyle: androidx.compose.ui.text.TextStyle,
    indicator: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val label = stringResource(t.label)
    val weight by androidx.compose.animation.core.animateFloatAsState(if (selected) 2f else 1f, label = "tab")
    androidx.compose.foundation.layout.Column(
        Modifier.weight(weight)
            .heightIn(min = 80.dp)
            .selectable(selected = selected, onClick = onClick, role = androidx.compose.ui.semantics.Role.Tab)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Box(
            Modifier.clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (selected) indicator else androidx.compose.ui.graphics.Color.Transparent)
                // Only the selected tab has the pill; padding on the narrow icon-only tabs would
                // squeeze their icons.
                .padding(horizontal = if (selected) 20.dp else 0.dp, vertical = 4.dp),
        ) {
            Icon(
                if (selected) t.selectedIcon else t.icon,
                modifier = Modifier.size(24.dp),
                contentDescription = if (selected) null else label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
            app.noor.ui.components.FitText(label, style = labelStyle, color = MaterialTheme.colorScheme.onSurface, minScale = 0.7f)
        }
    }
}
