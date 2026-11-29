package app.noor.feature.onboarding

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.noor.MainActivity
import app.noor.R
import app.noor.background.RotationCoordinator
import app.noor.data.prefs.AppSettings
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.AppLanguage
import app.noor.domain.model.AsrSchool
import app.noor.domain.model.CalculationMethod
import app.noor.domain.model.ContentFilter
import app.noor.domain.model.ContentLanguage
import app.noor.domain.repository.ContentRepository
import app.noor.feature.prayer.CityList
import app.noor.feature.prayer.PrayerViewModel
import app.noor.feature.prayer.rememberLocationRequest
import app.noor.feature.prayer.suggestedMethod
import app.noor.feature.settings.languageName
import app.noor.feature.settings.translationName
import app.noor.ui.components.GlassCard
import app.noor.ui.components.IconTile
import app.noor.ui.components.InfoNote
import app.noor.ui.components.NoorMark
import app.noor.ui.components.SegmentedChoice
import app.noor.ui.components.StepDots
import app.noor.ui.theme.Noor
import app.noor.ui.util.label
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val content: ContentRepository,
    private val coordinator: RotationCoordinator,
) : ViewModel() {
    val state: StateFlow<AppSettings> = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    init { viewModelScope.launch { content.ensureSeeded() } }

    fun setLanguage(l: AppLanguage) = viewModelScope.launch {
        settings.setLanguage(l)
        // Default the translation to the chosen UI language; the user can change it independently (FR-008).
        when (l) {
            AppLanguage.URDU -> settings.updateContent { it.copy(translationLanguage = ContentLanguage.URDU) }
            AppLanguage.ENGLISH -> settings.updateContent { it.copy(translationLanguage = ContentLanguage.ENGLISH) }
            else -> Unit
        }
        MainActivity.applyLanguage(l)
    }
    fun setFilter(f: ContentFilter) = viewModelScope.launch { settings.updateContent { it.copy(filter = f) } }
    fun setTranslation(l: ContentLanguage) = viewModelScope.launch { settings.updateContent { it.copy(translationLanguage = l) } }

    fun finish(onDone: () -> Unit) = viewModelScope.launch {
        settings.setOnboardingComplete(true)
        runCatching { coordinator.reconcileOnForeground() }
        coordinator.scheduleFallback()
        onDone()
    }
}

private const val PAGES = 6

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit, vm: OnboardingViewModel = hiltViewModel(), prayerVm: PrayerViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val prayer by prayerVm.state.collectAsStateWithLifecycle()
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    var citySheet by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            StepDots(PAGES, pager.currentPage)
            Spacer(Modifier.weight(1f))
            if (pager.currentPage in 1 until PAGES - 1) {
                TextButton(onClick = { scope.launch { pager.animateScrollToPage(PAGES - 1) } }) { Text(stringResource(R.string.action_skip)) }
            }
        }
        HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = true) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (page) {
                    0 -> WelcomePage(s.language, { vm.setLanguage(it) })
                    1 -> FeaturesPage()
                    2 -> HonestLockScreenPage()
                    3 -> RemindersPage(s, { vm.setFilter(it) }, { vm.setTranslation(it) })
                    4 -> PrayerPage(
                        locationLabel = s.location?.label,
                        locating = prayer.locating,
                        denied = prayer.error != null,
                        method = s.prayer.method,
                        school = s.prayer.asrSchool,
                        suggested = suggestedMethod(s.location?.timezoneId),
                        hasPermission = prayerVm.hasLocationPermission(),
                        onUseLocation = { prayerVm.useDeviceLocation() },
                        onChooseCity = { citySheet = true },
                        onMethod = { prayerVm.setMethod(it) },
                        onSchool = { prayerVm.setSchool(it) },
                    )
                    else -> ReadyPage(s)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (pager.currentPage > 0) {
                OutlinedButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, modifier = Modifier.height(54.dp)) {
                    Text(stringResource(R.string.action_back))
                }
            }
            Button(
                onClick = {
                    if (pager.currentPage == PAGES - 1) vm.finish(onDone)
                    else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                },
                modifier = Modifier.weight(1f).height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Noor.colors.gold, contentColor = Color.Black),
            ) {
                Text(
                    stringResource(
                        when (pager.currentPage) {
                            0 -> R.string.onb_begin
                            PAGES - 1 -> R.string.onb_enter
                            4 -> if (s.location == null) R.string.onb_later else R.string.action_continue
                            else -> R.string.action_continue
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }

    if (citySheet) {
        ModalBottomSheet(onDismissRequest = { citySheet = false }) {
            CityList(onPick = { prayerVm.setCity(it); citySheet = false }, modifier = Modifier.fillMaxHeight(0.85f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun WelcomePage(language: AppLanguage, onLanguage: (AppLanguage) -> Unit) {
    val glow = rememberInfiniteTransition(label = "glow")
    val pulse by glow.animateFloat(0.94f, 1.04f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "pulse")
    Spacer(Modifier.height(24.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { NoorMark(150.dp, Modifier.scale(pulse)) }
    Text("NOOR", style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text("نور", style = MaterialTheme.typography.headlineMedium.copy(fontFamily = app.noor.ui.theme.Amiri), color = Noor.colors.gold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(stringResource(R.string.app_tagline), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.onb_choose_language), style = MaterialTheme.typography.labelLarge, color = Noor.colors.gold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.forEach { l ->
            FilterChip(
                selected = language == l, onClick = { onLanguage(l) }, label = { Text(languageName(l)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Noor.colors.gold.copy(alpha = 0.22f)),
            )
        }
    }
}

@Composable
private fun FeaturesPage() {
    PageTitle(R.string.onb_features_title, R.string.onb_features_body)
    Feature(Icons.Rounded.Schedule, R.string.onb_f_clock, R.string.onb_f_clock_desc)
    Feature(Icons.Rounded.Wallpaper, R.string.onb_f_wallpaper, R.string.onb_f_wallpaper_desc)
    Feature(Icons.Rounded.AutoStories, R.string.onb_f_reminders, R.string.onb_f_reminders_desc)
    Feature(Icons.Rounded.Mosque, R.string.onb_f_prayer, R.string.onb_f_prayer_desc)
}

@Composable
private fun HonestLockScreenPage() {
    PageTitle(R.string.onb_lock_title, R.string.onb_lock_body)
    Feature(Icons.Rounded.Lock, R.string.onb_lock_dest, R.string.onb_lock_dest_desc)
    Feature(Icons.Rounded.LockClock, R.string.onb_lock_overlay, R.string.onb_lock_overlay_desc)
    Feature(Icons.Rounded.PhonelinkLock, R.string.onb_lock_preview, R.string.onb_lock_preview_desc)
    Feature(Icons.Rounded.Shield, R.string.onb_lock_security, R.string.onb_lock_security_desc)
}

@Composable
private fun RemindersPage(s: AppSettings, onFilter: (ContentFilter) -> Unit, onTranslation: (ContentLanguage) -> Unit) {
    PageTitle(R.string.onb_rem_title, R.string.onb_rem_body)
    Text(stringResource(R.string.rotation_source), style = MaterialTheme.typography.labelLarge, color = Noor.colors.gold)
    SegmentedChoice(ContentFilter.entries, s.content.filter, {
        stringResource(when (it) { ContentFilter.COMBINED -> R.string.filter_combined; ContentFilter.QURAN_ONLY -> R.string.filter_quran; ContentFilter.HADITH_ONLY -> R.string.filter_hadith })
    }, onFilter)
    Text(stringResource(R.string.settings_translation), style = MaterialTheme.typography.labelLarge, color = Noor.colors.gold)
    SegmentedChoice(listOf(ContentLanguage.ENGLISH, ContentLanguage.URDU, ContentLanguage.ARABIC), s.content.translationLanguage, { translationName(it) }, onTranslation)
    InfoNote(stringResource(R.string.onb_rem_sources))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrayerPage(
    locationLabel: String?,
    locating: Boolean,
    denied: Boolean,
    method: CalculationMethod,
    school: AsrSchool,
    suggested: CalculationMethod,
    hasPermission: Boolean,
    onUseLocation: () -> Unit,
    onChooseCity: () -> Unit,
    onMethod: (CalculationMethod) -> Unit,
    onSchool: (AsrSchool) -> Unit,
) {
    var explainedDenial by rememberSaveable { mutableStateOf(false) }
    val request = rememberLocationRequest(onGranted = onUseLocation, onDenied = { explainedDenial = true })
    PageTitle(R.string.onb_prayer_title, R.string.loc_why_body)
    GlassCard(Modifier.fillMaxWidth()) {
        if (locationLabel != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = Noor.colors.success)
                Spacer(Modifier.width(10.dp))
                Text(locationLabel, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
        }
        if (locating) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 10.dp), color = Noor.colors.gold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { if (hasPermission) onUseLocation() else request() }, enabled = !locating, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.MyLocation, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.loc_use_device))
            }
            OutlinedButton(onClick = onChooseCity, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.loc_choose_city))
            }
        }
        if (explainedDenial || denied) {
            Spacer(Modifier.height(10.dp))
            InfoNote(stringResource(R.string.loc_denied_note))
        }
    }
    if (locationLabel != null) {
        Text(stringResource(R.string.section_method), style = MaterialTheme.typography.labelLarge, color = Noor.colors.gold)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(suggested, CalculationMethod.MUSLIM_WORLD_LEAGUE, CalculationMethod.KARACHI, CalculationMethod.UMM_AL_QURA, CalculationMethod.ISNA, CalculationMethod.EGYPTIAN)
                .distinct().forEach { m ->
                    FilterChip(
                        selected = method == m, onClick = { onMethod(m) }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(m.label()) + if (m == suggested) " · " + stringResource(R.string.method_suggested) else "") },
                    )
                }
        }
        Text(stringResource(R.string.section_asr), style = MaterialTheme.typography.labelLarge, color = Noor.colors.gold)
        SegmentedChoice(AsrSchool.entries, school, { stringResource(it.label()) }, onSchool)
        InfoNote(stringResource(R.string.method_note))
    }
}

@Composable
private fun ReadyPage(s: AppSettings) {
    Spacer(Modifier.height(24.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { NoorMark(110.dp) }
    Text(stringResource(R.string.onb_ready_title), style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(stringResource(R.string.onb_ready_body), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
    GlassCard(Modifier.fillMaxWidth()) {
        Summary(stringResource(R.string.settings_language), languageName(s.language))
        Summary(stringResource(R.string.settings_translation), translationName(s.content.translationLanguage))
        Summary(stringResource(R.string.section_location), s.location?.label ?: stringResource(R.string.loc_not_set))
        Summary(stringResource(R.string.section_method), stringResource(s.prayer.method.label()))
    }
    InfoNote(stringResource(R.string.onb_ready_wallpaper_note))
}

@Composable
private fun Summary(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(v, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun PageTitle(title: Int, body: Int) {
    Spacer(Modifier.height(8.dp))
    Text(stringResource(title), style = MaterialTheme.typography.headlineLarge)
    Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Feature(icon: ImageVector, title: Int, desc: Int) {
    Row(verticalAlignment = Alignment.Top) {
        IconTile(icon)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
