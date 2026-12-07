package app.noor.feature.prayer

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.AsrSchool
import app.noor.domain.model.CalculationMethod
import app.noor.domain.model.HighLatitudeRule
import app.noor.domain.model.PrayerName
import app.noor.platform.location.Cities
import app.noor.platform.location.City
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.NoorTopBar
import app.noor.ui.components.Pill
import app.noor.ui.components.SectionHeader
import app.noor.ui.components.SegmentedChoice
import app.noor.ui.components.SettingNavRow
import app.noor.ui.components.SettingSwitchRow
import app.noor.ui.theme.Noor
import app.noor.ui.util.label

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerSettingsScreen(onBack: () -> Unit, onChooseCity: () -> Unit, vm: PrayerViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val s = state.settings
    val request = rememberLocationRequest(onGranted = { vm.useDeviceLocation() }, onDenied = {})
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setNotifications(granted)
    }
    val streakPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setStreakReminder(granted)
    }
    // The streak reminder is on from the start, but it can only be shown where notifications are allowed.
    val canNotify = app.noor.notifications.NotificationChannels.canPost(androidx.compose.ui.platform.LocalContext.current)
    val suggested = suggestedMethod(s.location?.timezoneId)

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = { NoorTopBar(stringResource(R.string.prayer_settings), onBack, scroll) },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { SectionHeader(stringResource(R.string.section_location)) }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    SettingNavRow(
                        title = s.location?.label ?: stringResource(R.string.loc_not_set),
                        subtitle = stringResource(R.string.loc_choose_city),
                        icon = Icons.Rounded.LocationOn,
                        onClick = onChooseCity,
                    )
                    SettingNavRow(
                        title = stringResource(R.string.loc_use_device),
                        subtitle = stringResource(R.string.loc_use_device_desc),
                        icon = Icons.Rounded.MyLocation,
                        onClick = { if (vm.hasLocationPermission()) vm.useDeviceLocation() else request() },
                    )
                    if (s.location != null) {
                        SettingNavRow(
                            title = stringResource(R.string.loc_reset),
                            subtitle = stringResource(R.string.loc_reset_desc),
                            icon = Icons.Rounded.LocationOff,
                            onClick = { vm.clearLocation() },
                        )
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_method)) }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(8.dp)) {
                    CalculationMethod.entries.forEach { m ->
                        MethodRow(m, selected = s.prayer.method == m, suggested = m == suggested && s.location != null) { vm.setMethod(m) }
                    }
                }
            }
            item { InfoNote(stringResource(R.string.method_note), icon = Icons.Rounded.Info) }

            item { SectionHeader(stringResource(R.string.section_asr)) }
            item {
                SegmentedChoice(AsrSchool.entries, s.prayer.asrSchool, { stringResource(it.label()) }, { vm.setSchool(it) })
            }
            item { SectionHeader(stringResource(R.string.ramadan_mode)) }
            item {
                SegmentedChoice(app.noor.data.prefs.RamadanMode.entries, s.prayer.ramadanMode, {
                    stringResource(when (it) {
                        app.noor.data.prefs.RamadanMode.AUTO -> R.string.ramadan_auto
                        app.noor.data.prefs.RamadanMode.ON -> R.string.ramadan_on
                        app.noor.data.prefs.RamadanMode.OFF -> R.string.ramadan_off
                    })
                }, { vm.setRamadanMode(it) })
            }
            item { Text(stringResource(R.string.ramadan_mode_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { SectionHeader(stringResource(R.string.section_high_latitude)) }
            item {
                SegmentedChoice(HighLatitudeRule.entries, s.prayer.highLatitudeRule, { stringResource(it.label()) }, { vm.setHighLatitude(it) })
            }

            item {
                SectionHeader(stringResource(R.string.section_adjustments), action = stringResource(R.string.action_reset), onAction = { vm.resetAdjustments() })
            }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    PrayerName.entries.forEach { p ->
                        val v = state.adjustments[p] ?: 0
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(p.icon(), null, tint = Noor.colors.gold)
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(p.label()), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            FilledTonalIconButton(onClick = { vm.adjust(p, -1) }) { Icon(Icons.Rounded.Remove, stringResource(R.string.cd_minus_minute)) }
                            Text(
                                stringResource(R.string.offset_minutes, if (v > 0) "+$v" else "$v"),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.width(76.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            FilledTonalIconButton(onClick = { vm.adjust(p, +1) }) { Icon(Icons.Rounded.Add, stringResource(R.string.cd_plus_minute)) }
                        }
                    }
                }
            }
            item { InfoNote(stringResource(R.string.adjust_note), icon = Icons.Rounded.Info) }

            item { SectionHeader(stringResource(R.string.section_reminders)) }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    SettingSwitchRow(
                        title = stringResource(R.string.notif_enable),
                        subtitle = stringResource(R.string.notif_enable_desc),
                        icon = Icons.Rounded.NotificationsActive,
                        checked = s.prayer.notificationsEnabled,
                        enabled = s.location != null,
                        onChange = { on ->
                            // Ask for notification permission only now, when the user enables reminders (FR-001).
                            if (on && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.setNotifications(on)
                        },
                    )
                    if (s.prayer.notificationsEnabled) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PrayerName.entries.filter { it.isPrayer }.forEach { p ->
                                FilterChip(selected = p in s.prayer.notifyPrayers, onClick = { vm.toggleNotify(p) }, label = { Text(stringResource(p.label()), maxLines = 1) })
                            }
                        }
                        TextButton(onClick = { vm.testNotification() }) { Text(stringResource(R.string.notif_test)) }
                    }
                    SettingSwitchRow(
                        title = stringResource(R.string.channel_streak),
                        subtitle = stringResource(R.string.streak_reminder_desc),
                        icon = Icons.Rounded.LocalFireDepartment,
                        checked = s.prayer.streakReminder && canNotify,
                        enabled = s.location != null,
                        onChange = { on ->
                            if (on && !canNotify && Build.VERSION.SDK_INT >= 33) streakPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.setStreakReminder(on)
                        },
                    )
                }
            }
            item { InfoNote(stringResource(R.string.backup_note), icon = Icons.Rounded.CloudDone) }
        }
    }
}

@Composable
private fun MethodRow(m: CalculationMethod, selected: Boolean, suggested: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        headlineContent = { Text(stringResource(m.label()), style = MaterialTheme.typography.titleSmall) },
        supportingContent = {
            val isha = m.ishaAngle?.let { "Isha ${it}°" } ?: "Isha +${m.ishaMinutes} min"
            Text("Fajr ${m.fajrAngle}° · $isha", style = MaterialTheme.typography.bodySmall)
        },
        trailingContent = if (suggested) ({ Pill(stringResource(R.string.method_suggested), container = Noor.colors.gold.copy(alpha = 0.16f), content = Noor.colors.gold) }) else null,
    )
}

/** Reusable offline city list (used by onboarding and the city picker route). */
@Composable
fun CityList(onPick: (City) -> Unit, modifier: Modifier = Modifier, header: @Composable () -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { Cities.search(query) }
    LazyColumn(modifier, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
        item { header() }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text(stringResource(R.string.city_search_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                shape = MaterialTheme.shapes.large,
            )
        }
        items(results, key = { it.label + it.latitude }) { city ->
            ListItem(
                modifier = Modifier.selectable(false, role = Role.Button) { onPick(city) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.LocationOn, null, tint = Noor.colors.gold) },
                headlineContent = { Text(city.name) },
                supportingContent = { Text("${city.country} · ${city.timezone}") },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityPickerScreen(onBack: () -> Unit, vm: PrayerViewModel = hiltViewModel()) {
    var lat by rememberSaveable { mutableStateOf("") }
    var lng by rememberSaveable { mutableStateOf("") }
    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.loc_choose_city), onBack) }) { pad ->
        CityList(
            onPick = { vm.setCity(it); onBack() },
            modifier = Modifier.fillMaxSize().padding(pad),
            header = {
                GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), contentPadding = PaddingValues(16.dp)) {
                    Text(stringResource(R.string.coords_title), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(lat, { lat = it }, label = { Text(stringResource(R.string.coords_lat)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(lng, { lng = it }, label = { Text(stringResource(R.string.coords_lng)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    }
                    val la = lat.replace(',', '.').toDoubleOrNull()
                    val lo = lng.replace(',', '.').toDoubleOrNull()
                    val valid = la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { vm.setCoordinates(la!!, lo!!, null); onBack() }, enabled = valid) {
                        Text(stringResource(R.string.coords_use))
                    }
                    Text(stringResource(R.string.coords_tz_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}

