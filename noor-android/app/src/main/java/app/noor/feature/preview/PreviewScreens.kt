package app.noor.feature.preview

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.noor.R
import app.noor.data.prefs.AppSettings
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentWithUserState
import app.noor.domain.model.PrayerDaySchedule
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.prayer.PrayerTimeCalculator
import app.noor.domain.repository.ContentRepository
import app.noor.domain.repository.PrayerRepository
import app.noor.domain.repository.WallpaperRepository
import app.noor.platform.DeviceCapabilities
import app.noor.platform.DeviceCompatibility
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.LockScreenPreview
import app.noor.ui.components.NoorTopBar
import app.noor.ui.components.SectionHeader
import app.noor.ui.components.SettingNavRow
import app.noor.ui.components.SettingSwitchRow
import app.noor.ui.components.WallpaperImage
import app.noor.ui.theme.Noor
import app.noor.ui.util.rememberNow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PreviewUiState(
    val settings: AppSettings = AppSettings(),
    val active: ContentWithUserState? = null,
    val today: PrayerDaySchedule? = null,
    val wallpaper: Wallpaper? = null,
    val catalog: List<Wallpaper> = emptyList(),
)

@HiltViewModel
class PreviewViewModel @Inject constructor(
    private val settings: SettingsRepository,
    content: ContentRepository,
    prayers: PrayerRepository,
    private val wallpapers: WallpaperRepository,
    private val capabilities: DeviceCapabilities,
    private val wallpapersImpl: app.noor.data.repository.WallpaperRepositoryImpl,
    val nightClock: app.noor.platform.wallpaper.LockOverlayBuilder,
) : ViewModel() {
    val state: StateFlow<PreviewUiState> = combine(settings.settings, content.observeActiveContent(), prayers.observeToday(), wallpapers.observeDestinationPreferences()) { s, a, t, d ->
        val id = s.previewWallpaperId ?: d[WallpaperDestination.LOCK]?.selectedWallpaperId
        PreviewUiState(s, a, t, id?.let { wallpapers.byId(it) } ?: wallpapers.catalog().first(), wallpapers.catalog())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PreviewUiState())

    fun device(): DeviceCompatibility = capabilities.snapshot()
    fun setWallpaper(id: String) = viewModelScope.launch { settings.setPreviewWallpaper(id) }
    fun setTranslation(l: ContentLanguage) = viewModelScope.launch { settings.updateContent { it.copy(translationLanguage = l) }; refreshLock() }
    fun setLockOverlay(v: Boolean) = viewModelScope.launch { settings.setLockReminderOverlay(v); refreshLock() }
    fun setGlass(v: Boolean) = viewModelScope.launch { settings.setLockGlass(v); refreshLock() }
    fun setQuoteFonts(v: app.noor.ui.theme.QuoteFontPrefs) = viewModelScope.launch { settings.setQuoteFonts(v); refreshLock() }
    fun setLockTextLanguage(v: app.noor.data.prefs.LockTextLanguage) = viewModelScope.launch { settings.setLockTextLanguage(v); refreshLock() }
    fun setNumerals(v: app.noor.domain.model.ClockNumerals) = viewModelScope.launch { settings.updateClock { it.copy(numerals = v) }; refreshLock() }
    fun setHijri(v: Boolean) = viewModelScope.launch { settings.updateClock { it.copy(showHijriDate = v) }; refreshLock() }
    private suspend fun refreshLock() { runCatching { wallpapersImpl.refreshLockReminder() } }
    fun toggleClock() = viewModelScope.launch { settings.updatePreview { it.copy(showClock = !it.showClock) } }
    fun toggleReminder() = viewModelScope.launch { settings.updatePreview { it.copy(showReminder = !it.showReminder) } }
    fun togglePrayer() = viewModelScope.launch { settings.updatePreview { it.copy(showPrayer = !it.showPrayer) }; refreshLock() }
    fun toggleSafeArea() = viewModelScope.launch { settings.updatePreview { it.copy(showSafeArea = !it.showSafeArea) } }
    fun setAmoled(v: Boolean) = viewModelScope.launch { settings.updateAod { it.copy(amoledBlack = v) } }
    fun setMinimal(v: Boolean) = viewModelScope.launch { settings.updateAod { it.copy(minimalClock = v) } }
    fun setAodReminder(v: Boolean) = viewModelScope.launch { settings.updateAod { it.copy(showReminder = v) } }
    fun setAodPrayer(v: Boolean) = viewModelScope.launch { settings.updateAod { it.copy(showNextPrayer = v) } }
    fun setAodNames(v: Boolean) = viewModelScope.launch { settings.updateAod { it.copy(showNames = v) } }
    fun setAodAnalog(v: Boolean) = viewModelScope.launch { settings.updateAod { it.copy(analogLandscape = v) } }
    fun setAodSeconds(v: Boolean) = viewModelScope.launch { settings.updateAod { it.copy(secondsHand = v) } }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LockPreviewScreen(onBack: () -> Unit, onOpenClock: () -> Unit, vm: PreviewViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val now by rememberNow(true)
    // Language test (S05): preview any translation without changing preferences.
    val tl = state.settings.content.translationLanguage

    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.preview_title), onBack) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    state.wallpaper?.let { pw ->
                        app.noor.ui.components.RealLockScreen(
                            pw, Modifier.width(250.dp),
                            refreshKey = listOf(state.settings, state.active?.content?.id),
                        )
                    }
                }
            }
            item { InfoNote(stringResource(R.string.preview_disclaimer), icon = Icons.Rounded.Info) }
            item { SectionHeader(stringResource(R.string.settings_translation)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ContentLanguage.ENGLISH to R.string.lang_english, ContentLanguage.URDU to R.string.lang_urdu, ContentLanguage.ARABIC to R.string.translation_arabic_only).forEach { (l, res) ->
                        FilterChip(tl == l, { vm.setTranslation(l) }, { Text(stringResource(res)) })
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.quote_fonts)) }
            item { QuoteFontPicker(state.settings.quoteFonts) { vm.setQuoteFonts(it) } }
            item { SectionHeader(stringResource(R.string.lock_text_language)) }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.lock_text_language_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            app.noor.data.prefs.LockTextLanguage.AUTO to stringResource(R.string.lock_lang_auto),
                            app.noor.data.prefs.LockTextLanguage.ENGLISH to "English",
                            app.noor.data.prefs.LockTextLanguage.ARABIC to "العربية",
                            app.noor.data.prefs.LockTextLanguage.URDU to "اردو",
                        ).forEach { (l, text) ->
                            FilterChip(state.settings.lockTextLanguage == l, { vm.setLockTextLanguage(l) }, { Text(text) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.lock_digits), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            app.noor.domain.model.ClockNumerals.LOCALE to stringResource(R.string.lock_lang_auto),
                            app.noor.domain.model.ClockNumerals.LATIN to "123",
                            app.noor.domain.model.ClockNumerals.ARABIC_INDIC to "١٢٣",
                            app.noor.domain.model.ClockNumerals.EXTENDED_ARABIC_INDIC to "۱۲۳",
                        ).forEach { (n, text) ->
                            FilterChip(state.settings.clock.numerals == n, { vm.setNumerals(n) }, { Text(text) })
                        }
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.preview_elements)) }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    SettingSwitchRow(stringResource(R.string.preview_el_reminder), state.settings.lockReminderOverlay, { vm.setLockOverlay(it) }, icon = Icons.Rounded.AutoStories)
                    SettingSwitchRow(stringResource(R.string.clock_show_hijri), state.settings.clock.showHijriDate, { vm.setHijri(it) }, icon = Icons.Rounded.Schedule)
                    SettingSwitchRow(stringResource(R.string.lock_glass), state.settings.lockGlass, { vm.setGlass(it) }, icon = Icons.Rounded.Contrast, subtitle = stringResource(R.string.lock_glass_desc))
                    SettingSwitchRow(stringResource(R.string.preview_el_prayer), state.settings.preview.showPrayer, { vm.togglePrayer() }, icon = Icons.Rounded.Mosque)
                    SettingNavRow(stringResource(R.string.qa_clock), icon = Icons.Rounded.Schedule, onClick = onOpenClock)
                }
            }
            item { SectionHeader(stringResource(R.string.preview_wallpaper)) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.catalog, key = { it.id }) { w ->
                        val sel = state.wallpaper?.id == w.id
                        Box(
                            Modifier.width(64.dp).aspectRatio(9f / 19.5f).clip(RoundedCornerShape(12.dp))
                                .border(if (sel) 2.dp else 1.dp, if (sel) Noor.colors.gold else Noor.colors.cardBorder, RoundedCornerShape(12.dp))
                                .clickable(role = Role.RadioButton) { vm.setWallpaper(w.id) },
                        ) { WallpaperImage(w, Modifier.fillMaxSize()) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AodScreen(onBack: () -> Unit, vm: PreviewViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val aod = state.settings.aod
    // Rebuilt every minute and whenever a setting changes, so the preview is exactly what will show.
    val model by app.noor.platform.nightclock.rememberNightClock(vm.nightClock, key = state.settings to state.active?.content?.id)
    val dreamIntent = remember { Intent(Settings.ACTION_DREAM_SETTINGS) }
    val hasDreams = remember { dreamIntent.resolveActivity(context.packageManager) != null }
    var sideways by rememberSaveable { mutableStateOf(false) }

    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.aod_title), onBack) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    FilterChip(!sideways, { sideways = false }, { Text(stringResource(R.string.nc_upright)) })
                    FilterChip(sideways, { sideways = true }, { Text(stringResource(R.string.nc_sideways)) })
                }
            }
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val shape = RoundedCornerShape(28.dp)
                    app.noor.platform.nightclock.NightClockFace(
                        model,
                        (if (sideways) Modifier.fillMaxWidth().aspectRatio(19.5f / 9f) else Modifier.width(250.dp).aspectRatio(9f / 19.5f))
                            .clip(shape).border(1.dp, Noor.colors.gold.copy(alpha = 0.35f), shape),
                        drift = false,
                    )
                }
            }
            item { InfoNote(stringResource(R.string.aod_disclaimer), icon = Icons.Rounded.Info) }

            item { SectionHeader(stringResource(R.string.nc_ambient_title)) }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.nc_ambient_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    androidx.compose.material3.Button(
                        onClick = { context.startActivity(Intent(context, app.noor.platform.nightclock.AmbientActivity::class.java)) },
                        modifier = Modifier.padding(top = 10.dp).fillMaxWidth(),
                    ) { Text(stringResource(R.string.nc_ambient_start)) }
                }
            }

            item { SectionHeader(stringResource(R.string.nc_dream_title)) }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(if (hasDreams) R.string.nc_dream_desc else R.string.nc_dream_missing),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (hasDreams) OutlinedButton(
                        onClick = { runCatching { context.startActivity(dreamIntent) } },
                        modifier = Modifier.padding(top = 10.dp).fillMaxWidth(),
                    ) { Text(stringResource(R.string.nc_dream_open)) }
                }
            }

            item { SectionHeader(stringResource(R.string.aod_style)) }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    SettingSwitchRow(stringResource(R.string.aod_amoled), aod.amoledBlack, { vm.setAmoled(it) }, icon = Icons.Rounded.Contrast, subtitle = stringResource(R.string.aod_amoled_desc))
                    SettingSwitchRow(stringResource(R.string.aod_minimal), aod.minimalClock, { vm.setMinimal(it) }, icon = Icons.Rounded.Schedule, subtitle = stringResource(R.string.aod_minimal_desc))
                    SettingSwitchRow(stringResource(R.string.aod_reminder), aod.showReminder, { vm.setAodReminder(it) }, icon = Icons.Rounded.AutoStories)
                    SettingSwitchRow(stringResource(R.string.aod_prayer), aod.showNextPrayer, { vm.setAodPrayer(it) }, icon = Icons.Rounded.Mosque)
                    SettingSwitchRow(stringResource(R.string.names_title), aod.showNames, { vm.setAodNames(it) }, icon = Icons.Rounded.AutoAwesome, subtitle = stringResource(R.string.nc_names_desc))
                    SettingSwitchRow(stringResource(R.string.nc_analog), aod.analogLandscape, { vm.setAodAnalog(it); if (it) sideways = true }, icon = Icons.Rounded.Schedule, subtitle = stringResource(R.string.nc_analog_desc))
                    if (aod.analogLandscape) SettingSwitchRow(stringResource(R.string.nc_seconds), aod.secondsHand, { vm.setAodSeconds(it); sideways = true }, icon = Icons.Rounded.Timer, subtitle = stringResource(R.string.nc_seconds_desc))
                }
            }
            item { InfoNote(stringResource(R.string.aod_tip), icon = Icons.Rounded.Info) }
        }
    }
}
