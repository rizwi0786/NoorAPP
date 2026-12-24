package app.noor.feature.clock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.currentLanguage
import app.noor.ui.util.currentLocale
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.noor.R
import app.noor.data.prefs.AppSettings
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.ClockAlignment
import app.noor.domain.model.ClockFont
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.ClockPosition
import app.noor.domain.model.ClockPreferences
import app.noor.domain.model.ClockStyle
import app.noor.domain.model.ContentWithUserState
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.repository.ContentRepository
import app.noor.domain.repository.WallpaperRepository
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.LockScreenPreview
import app.noor.ui.components.NoorTopBar
import app.noor.ui.components.SectionHeader
import app.noor.ui.components.SegmentedChoice
import app.noor.ui.components.SettingSwitchRow
import app.noor.ui.theme.Noor
import app.noor.ui.theme.NoorPalette
import app.noor.ui.util.label
import app.noor.ui.util.rememberNow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ClockUiState(
    val settings: AppSettings = AppSettings(),
    val wallpaper: Wallpaper? = null,
    val active: ContentWithUserState? = null,
    val hijriSync: Map<app.noor.domain.hijri.HijriCalendar, Long> = emptyMap(),
)

@HiltViewModel
class ClockViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val settings: SettingsRepository,
    private val wallpapers: app.noor.data.repository.WallpaperRepositoryImpl,
    content: ContentRepository,
) : ViewModel() {
    val state: StateFlow<ClockUiState> = combine(
        settings.settings, wallpapers.observeDestinationPreferences(), content.observeActiveContent(), app.noor.data.hijri.HijriDates.lastSync,
    ) { s, d, a, sync ->
        val id = d[WallpaperDestination.LOCK]?.selectedWallpaperId ?: s.previewWallpaperId
        ClockUiState(s, id?.let { wallpapers.byId(it) } ?: wallpapers.catalog().first(), a, sync)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClockUiState())

    fun setCalendar(cal: app.noor.domain.hijri.HijriCalendar) = viewModelScope.launch {
        update { it.copy(hijriCalendar = cal) }.join()
        if (cal.needsSync) syncHijri().join()
    }

    fun syncHijri() = viewModelScope.launch {
        val cal = settings.current().clock.hijriCalendar
        if (cal.needsSync && app.noor.data.hijri.HijriDates.sync(cal)) {
            wallpapers.refreshLockReminder()
            app.noor.widget.NoorWidgets.updateAll(context)
        }
    }

    fun update(t: (ClockPreferences) -> ClockPreferences) = viewModelScope.launch {
        val before = settings.current().clock
        settings.updateClock(t)
        val after = settings.current().clock
        // The Hijri line is baked into the lock wallpaper, so re-render it when its settings change.
        val hijriChanged = before.showHijriDate != after.showHijriDate ||
            (after.showHijriDate && (before.numerals != after.numerals || before.hijriOffsetDays != after.hijriOffsetDays || before.hijriCalendar != after.hijriCalendar))
        // The Name medallion keeps below the phone's clock, so it moves with the clock's position.
        if (hijriChanged || before.position != after.position) {
            wallpapers.refreshLockReminder()
            app.noor.widget.NoorWidgets.updateAll(context)
        }
    }
}

private enum class HourMode { SYSTEM, H12, H24 }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockStudioScreen(onBack: () -> Unit, vm: ClockViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val c = state.settings.clock
    val now by rememberNow(true)

    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.clock_studio), onBack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            // Live preview stays pinned while controls scroll.
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                LockScreenPreview(
                    wallpaper = state.wallpaper,
                    clock = c,
                    now = now,
                    content = state.active?.content,
                    translation = state.settings.content.translationLanguage,
                    showArabic = state.settings.content.showArabic,
                    nextPrayer = null,
                    elements = state.settings.preview.copy(showReminder = false, showPrayer = false),
                    modifier = Modifier.width(168.dp),
                )
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, 32.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item { InfoNote(stringResource(R.string.clock_where_note), icon = Icons.Rounded.Info) }
                item { SectionHeader(stringResource(R.string.clock_style)) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ClockStyle.entries) { s -> FilterChip(c.style == s, { vm.update { it.copy(style = s) } }, { Text(stringResource(s.label())) }) }
                    }
                }
                item { SectionHeader(stringResource(R.string.clock_format)) }
                item {
                    val mode = when (c.use24Hour) { null -> HourMode.SYSTEM; true -> HourMode.H24; false -> HourMode.H12 }
                    SegmentedChoice(
                        HourMode.entries, mode,
                        { stringResource(when (it) { HourMode.SYSTEM -> R.string.clock_hours_system; HourMode.H12 -> R.string.clock_hours_12; HourMode.H24 -> R.string.clock_hours_24 }) },
                        { m -> vm.update { it.copy(use24Hour = when (m) { HourMode.SYSTEM -> null; HourMode.H12 -> false; HourMode.H24 -> true }) } },
                    )
                }
                item { SectionHeader(stringResource(R.string.clock_numerals)) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ClockNumerals.entries) { n -> FilterChip(c.numerals == n, { vm.update { it.copy(numerals = n) } }, { Text(stringResource(n.label())) }) }
                    }
                }
                item { SectionHeader(stringResource(R.string.clock_font)) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ClockFont.entries) { f -> FilterChip(c.font == f, { vm.update { it.copy(font = f) } }, { Text(stringResource(f.label())) }) }
                    }
                }
                item { SectionHeader(stringResource(R.string.clock_size)) }
                item {
                    Slider(value = c.sizeScale, onValueChange = { v -> vm.update { it.copy(sizeScale = v) } }, valueRange = 0.7f..1.4f, steps = 6,
                        modifier = Modifier.semantics { contentDescription = "size" })
                }
                item { SectionHeader(stringResource(R.string.clock_weight)) }
                item {
                    Slider(value = c.weight.toFloat(), onValueChange = { v -> vm.update { it.copy(weight = (v / 100).toInt() * 100) } }, valueRange = 200f..800f, steps = 5)
                }
                item { SectionHeader(stringResource(R.string.clock_color)) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NoorPalette.clockColors.forEachIndexed { i, col ->
                            val selected = c.colorIndex == i
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(col)
                                    .border(if (selected) 3.dp else 1.dp, if (selected) Noor.colors.gold else Color(0x55FFFFFF), CircleShape)
                                    .clickable(role = Role.RadioButton) { vm.update { it.copy(colorIndex = i) } }
                                    .semantics { this.selected = selected; contentDescription = "colour ${i + 1}" },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) Icon(Icons.Rounded.Check, null, tint = if (col.luminance() > 0.5f) Color.Black else Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                item { SectionHeader(stringResource(R.string.clock_alignment)) }
                item {
                    SegmentedChoice(ClockAlignment.entries, c.alignment, {
                        stringResource(when (it) { ClockAlignment.START -> R.string.align_start; ClockAlignment.CENTER -> R.string.align_center; ClockAlignment.END -> R.string.align_end })
                    }, { a -> vm.update { it.copy(alignment = a) } })
                }
                item { SectionHeader(stringResource(R.string.clock_position)) }
                item {
                    SegmentedChoice(ClockPosition.entries, c.position, {
                        stringResource(when (it) { ClockPosition.TOP -> R.string.pos_top; ClockPosition.UPPER_THIRD -> R.string.pos_upper; ClockPosition.CENTER -> R.string.pos_center })
                    }, { p -> vm.update { it.copy(position = p) } })
                    Text(stringResource(R.string.clock_position_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp))
                }
                item { SectionHeader(stringResource(R.string.clock_elements)) }
                item {
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                        SettingSwitchRow(stringResource(R.string.clock_show_date), c.showDate, { v -> vm.update { it.copy(showDate = v) } }, icon = Icons.Rounded.Today)
                        SettingSwitchRow(stringResource(R.string.clock_show_weekday), c.showWeekday, { v -> vm.update { it.copy(showWeekday = v) } }, icon = Icons.Rounded.CalendarMonth, enabled = c.showDate)
                        SettingSwitchRow(stringResource(R.string.clock_show_hijri), c.showHijriDate, { v -> vm.update { it.copy(showHijriDate = v) } }, icon = Icons.Rounded.DarkMode, subtitle = stringResource(R.string.clock_hijri_note))
                        SettingSwitchRow(stringResource(R.string.clock_show_seconds), c.showSeconds, { v -> vm.update { it.copy(showSeconds = v) } }, icon = Icons.Rounded.Timer, subtitle = stringResource(R.string.clock_seconds_desc))
                    }
                }
                item {
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                        Text(stringResource(R.string.hijri_cal_title), style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        app.noor.domain.hijri.HijriCalendar.entries.forEach { cal ->
                            val (title, desc) = when (cal) {
                                app.noor.domain.hijri.HijriCalendar.UMM_AL_QURA -> R.string.hijri_cal_uaq to R.string.hijri_cal_desc_uaq
                                app.noor.domain.hijri.HijriCalendar.SAUDI_ANNOUNCED -> R.string.hijri_cal_saudi to R.string.hijri_cal_desc_saudi
                                app.noor.domain.hijri.HijriCalendar.UNIFIED -> R.string.hijri_cal_unified to R.string.hijri_cal_desc_unified
                                app.noor.domain.hijri.HijriCalendar.MATHEMATICAL -> R.string.hijri_cal_math to R.string.hijri_cal_desc_math
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { vm.setCalendar(cal) }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.material3.RadioButton(selected = c.hijriCalendar == cal, onClick = null)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(title), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (c.hijriCalendar.needsSync) {
                            val synced = app.noor.data.hijri.HijriDates.isAvailable(c.hijriCalendar, now.toLocalDate())
                            val at = state.hijriSync[c.hijriCalendar]
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (synced && at != null) stringResource(R.string.hijri_sync_ok, java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(at)))
                                    else stringResource(R.string.hijri_sync_pending),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (synced) Noor.colors.success else Noor.colors.warning,
                                    modifier = Modifier.weight(1f),
                                )
                                androidx.compose.material3.TextButton(onClick = { vm.syncHijri() }) { Text(stringResource(R.string.hijri_sync_now)) }
                            }
                            Text(stringResource(R.string.hijri_sync_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Noor.colors.cardBorder)
                        Text(stringResource(R.string.hijri_adjust_title), style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Column(Modifier.weight(1f)) {
                                val o = c.hijriOffsetDays
                                Text(stringResource(R.string.hijri_adjust_shift, if (o > 0) "+$o" else "$o"), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    stringResource(R.string.hijri_adjust_result, TimeFmt.hijri(now.toLocalDate(), c.numerals, currentLanguage(), currentLocale(), o, c.hijriCalendar)),
                                    style = MaterialTheme.typography.bodyMedium, color = Noor.colors.gold,
                                )
                            }
                            FilledTonalIconButton(onClick = { vm.update { it.copy(hijriOffsetDays = (it.hijriOffsetDays - 1).coerceAtLeast(-2)) } }, enabled = c.hijriOffsetDays > -2) {
                                Icon(Icons.Rounded.Remove, stringResource(R.string.cd_minus_minute))
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalIconButton(onClick = { vm.update { it.copy(hijriOffsetDays = (it.hijriOffsetDays + 1).coerceAtMost(2)) } }, enabled = c.hijriOffsetDays < 2) {
                                Icon(Icons.Rounded.Add, stringResource(R.string.cd_plus_minute))
                            }
                        }
                        Text(stringResource(R.string.hijri_adjust_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item { InfoNote(stringResource(R.string.clock_system_note)) }
            }
        }
    }
}
