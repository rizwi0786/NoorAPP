package app.noor.feature.preview

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.AodPreferences
import app.noor.domain.model.NightClockMode
import app.noor.domain.model.NightClockSize
import app.noor.domain.model.NightColor
import app.noor.domain.model.NightDialStyle
import app.noor.domain.model.NightDigitalStyle
import app.noor.platform.nightclock.AmbientActivity
import app.noor.platform.nightclock.BigTime
import app.noor.platform.nightclock.LocalNight
import app.noor.platform.nightclock.NightClockFace
import app.noor.platform.nightclock.NightDial
import app.noor.platform.nightclock.palette
import app.noor.platform.nightclock.rememberNightClock
import app.noor.platform.wallpaper.NightClock
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.NoorTopBar
import app.noor.ui.components.SectionHeader
import app.noor.ui.components.SegmentedChoice
import app.noor.ui.components.SettingSwitchRow
import app.noor.ui.theme.Noor

/*
 * Night clock settings. The two previews (upright and sideways) stay in view while the options
 * scroll, so every choice shows its effect at once; faces and dials are picked from small drawings
 * of themselves rather than from names.
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AodScreen(onBack: () -> Unit, vm: PreviewViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Rebuilt every minute and whenever a setting changes, so the previews are exactly what will show.
    val model by rememberNightClock(vm.nightClock, key = state.settings to state.active?.content?.id)
    val dreamIntent = remember { Intent(Settings.ACTION_DREAM_SETTINGS) }
    val hasDreams = remember { dreamIntent.resolveActivity(context.packageManager) != null }

    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.aod_title), onBack) }) { pad ->
        NightClockContent(
            aod = state.settings.aod,
            model = model,
            hasScreensaver = hasDreams,
            onChange = { vm.updateAod(it) },
            onStart = { context.startActivity(Intent(context, AmbientActivity::class.java)) },
            onOpenScreensaver = { runCatching { context.startActivity(dreamIntent) } },
            modifier = Modifier.padding(pad),
        )
    }
}

@Composable
internal fun NightClockContent(
    aod: AodPreferences,
    model: NightClock?,
    hasScreensaver: Boolean,
    onChange: ((AodPreferences) -> AodPreferences) -> Unit,
    onStart: () -> Unit,
    onOpenScreensaver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        // The previews stay put while the options scroll, unless the screen is too short for both.
        val pinned = maxHeight >= 600.dp
        Column {
            if (pinned) NightPreviews(model, onStart, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp))
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 0.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!pinned) item { NightPreviews(model, onStart) }

                item { SectionHeader(stringResource(R.string.nc_face_title)) }
                item { FaceCard(aod, model, onChange) }

                item { SectionHeader(stringResource(R.string.nc_color)) }
                item { ColourCard(aod, onChange) }

                item { SectionHeader(stringResource(R.string.nc_size)) }
                item {
                    SegmentedChoice(NightClockSize.entries, aod.size, {
                        stringResource(when (it) { NightClockSize.SMALL -> R.string.nc_size_small; NightClockSize.MEDIUM -> R.string.nc_size_medium; NightClockSize.LARGE -> R.string.nc_size_large })
                    }, { s -> onChange { it.copy(size = s) } })
                }

                item { SectionHeader(stringResource(R.string.nc_show_title)) }
                item {
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                        SettingSwitchRow(stringResource(R.string.names_title), aod.showNames, { v -> onChange { it.copy(showNames = v) } }, icon = Icons.Rounded.AutoAwesome, subtitle = stringResource(R.string.nc_names_desc))
                        SettingSwitchRow(stringResource(R.string.nc_date), aod.showDate, { v -> onChange { it.copy(showDate = v) } }, icon = Icons.Rounded.Today)
                        SettingSwitchRow(stringResource(R.string.clock_show_hijri), aod.showHijri, { v -> onChange { it.copy(showHijri = v) } }, icon = Icons.Rounded.CalendarMonth)
                        SettingSwitchRow(stringResource(R.string.aod_prayer), aod.showNextPrayer, { v -> onChange { it.copy(showNextPrayer = v) } }, icon = Icons.Rounded.Mosque)
                        SettingSwitchRow(stringResource(R.string.aod_reminder), aod.showReminder, { v -> onChange { it.copy(showReminder = v) } }, icon = Icons.Rounded.AutoStories)
                    }
                }

                item { SectionHeader(stringResource(R.string.nc_background)) }
                item {
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                        SettingSwitchRow(stringResource(R.string.aod_amoled), aod.amoledBlack, { v -> onChange { it.copy(amoledBlack = v) } }, icon = Icons.Rounded.Contrast, subtitle = stringResource(R.string.aod_amoled_desc))
                    }
                }

                item { SectionHeader(stringResource(R.string.nc_use_title)) }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.nc_ambient_title), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.nc_ambient_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.nc_dream_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(if (hasScreensaver) R.string.nc_dream_desc else R.string.nc_dream_missing),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                        )
                        if (hasScreensaver) OutlinedButton(onClick = onOpenScreensaver, modifier = Modifier.padding(top = 10.dp).fillMaxWidth()) { Text(stringResource(R.string.nc_dream_open)) }
                        SettingSwitchRow(stringResource(R.string.nc_battery), aod.showBattery, { v -> onChange { it.copy(showBattery = v) } }, icon = Icons.Rounded.BatteryChargingFull, subtitle = stringResource(R.string.nc_battery_desc))
                        if (hasScreensaver) SettingSwitchRow(stringResource(R.string.nc_dream_bright), aod.dreamBright, { v -> onChange { it.copy(dreamBright = v) } }, icon = Icons.Rounded.LightMode, subtitle = stringResource(R.string.nc_dream_bright_desc))
                    }
                }
                item { InfoNote(stringResource(R.string.aod_disclaimer), icon = Icons.Rounded.Info) }
                item { InfoNote(stringResource(R.string.aod_tip), icon = Icons.Rounded.Info) }
            }
        }
    }
}

/** Upright and sideways previews side by side, with the Start button under the sideways one. */
@Composable
private fun NightPreviews(model: NightClock?, onStart: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 12.dp
        val tall = minOf(210.dp, (maxWidth - gap) * 0.6f)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Column(Modifier.width(tall * (9f / 19.5f))) {
                PreviewCaption(stringResource(R.string.nc_upright))
                PreviewFace(model, Modifier.fillMaxWidth().height(tall))
            }
            Column(Modifier.weight(1f)) {
                PreviewCaption(stringResource(R.string.nc_sideways))
                Column(Modifier.height(tall), verticalArrangement = Arrangement.SpaceBetween) {
                    PreviewFace(model, Modifier.fillMaxWidth().aspectRatio(19.5f / 9f))
                    Button(
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Noor.colors.gold, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.nc_ambient_start), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewCaption(text: String) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    )
}

@Composable
private fun PreviewFace(model: NightClock?, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    NightClockFace(model, modifier.clip(shape).border(1.dp, Noor.colors.gold.copy(alpha = 0.35f), shape), drift = false)
}

// ───────────────────────── clock face ─────────────────────────

@Composable
private fun FaceCard(aod: AodPreferences, model: NightClock?, onChange: ((AodPreferences) -> AodPreferences) -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        SegmentedChoice(NightClockMode.entries, aod.mode, {
            stringResource(when (it) { NightClockMode.AUTO -> R.string.nc_mode_auto; NightClockMode.DIGITAL -> R.string.nc_mode_digital; NightClockMode.ANALOG -> R.string.nc_mode_analog })
        }, { m -> onChange { it.copy(mode = m) } })
        Text(
            stringResource(when (aod.mode) { NightClockMode.AUTO -> R.string.nc_mode_auto_desc; NightClockMode.DIGITAL -> R.string.nc_mode_digital_desc; NightClockMode.ANALOG -> R.string.nc_mode_analog_desc }),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp),
        )
        // The samples are drawn by the clock's own code, in the chosen colour and the user's digits.
        CompositionLocalProvider(LocalNight provides aod.color.palette(), LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (aod.mode != NightClockMode.ANALOG) {
                OptionLabel(stringResource(R.string.nc_digital_style))
                TileGrid(NightDigitalStyle.entries, perRow = 3) { style, tile ->
                    FaceTile(stringResource(style.label()), aod.digitalStyle == style, { onChange { it.copy(digitalStyle = style) } }, tile, Modifier.height(76.dp)) {
                        if (model != null) BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            BigTime(model.copy(amPm = null), minOf(maxWidth / 285f, maxHeight / 235f), 1f, style = style, scale = 1f)
                        }
                    }
                }
            }
            if (aod.mode != NightClockMode.DIGITAL) {
                OptionLabel(stringResource(R.string.nc_dial_style))
                TileGrid(NightDialStyle.entries, perRow = 4) { style, tile ->
                    FaceTile(stringResource(style.label()), aod.dialStyle == style, { onChange { it.copy(dialStyle = style) } }, tile, Modifier.aspectRatio(1f)) {
                        if (model != null) NightDial(model, Modifier.fillMaxSize().padding(5.dp), 1f, style = style, live = false)
                    }
                }
            }
        }
        if (aod.mode != NightClockMode.DIGITAL) {
            Spacer(Modifier.height(4.dp))
            SettingSwitchRow(stringResource(R.string.nc_seconds), aod.secondsHand, { v -> onChange { it.copy(secondsHand = v) } }, icon = Icons.Rounded.Timer, subtitle = stringResource(R.string.nc_seconds_desc))
        }
    }
}

@Composable
private fun OptionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))
}

/** Tiles in rows of [perRow], all the same width; a short last row keeps that width. */
@Composable
private fun <T> TileGrid(items: List<T>, perRow: Int, tile: @Composable (T, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun FaceTile(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier, face: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.clip(shape).selectable(selected, role = Role.RadioButton, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            face.fillMaxWidth().clip(shape).background(Color.Black)
                .border(if (selected) 2.dp else 1.dp, if (selected) Noor.colors.gold else Noor.colors.cardBorder, shape),
            contentAlignment = Alignment.Center,
        ) { content() }
        Text(
            label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) Noor.colors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else null, modifier = Modifier.padding(top = 5.dp, bottom = 5.dp),
        )
    }
}

private fun NightDigitalStyle.label() = when (this) {
    NightDigitalStyle.THIN -> R.string.nc_digital_thin
    NightDigitalStyle.BOLD -> R.string.nc_digital_bold
    NightDigitalStyle.ELEGANT -> R.string.nc_digital_elegant
    NightDigitalStyle.STACKED -> R.string.nc_digital_stacked
    NightDigitalStyle.OUTLINE -> R.string.nc_digital_outline
}

private fun NightDialStyle.label() = when (this) {
    NightDialStyle.ISLAMIC -> R.string.nc_dial_islamic
    NightDialStyle.KHATAM -> R.string.nc_dial_khatam
    NightDialStyle.NUMERALS -> R.string.nc_dial_numerals
    NightDialStyle.MINIMAL -> R.string.nc_dial_minimal
}

internal fun NightColor.label() = when (this) {
    NightColor.GOLD -> R.string.nc_color_gold
    NightColor.IVORY -> R.string.nc_color_ivory
    NightColor.EMERALD -> R.string.nc_color_emerald
    NightColor.SKY -> R.string.nc_color_sky
    NightColor.ROSE -> R.string.nc_color_rose
    NightColor.RED -> R.string.nc_color_red
}

// ───────────────────────── colour ─────────────────────────

@Composable
private fun ColourCard(aod: AodPreferences, onChange: ((AodPreferences) -> AodPreferences) -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NightColor.entries.forEach { c ->
                val selected = aod.color == c
                val name = stringResource(c.label())
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    // A black disc with the colour inside it: how the colour looks on the night screen.
                    Box(
                        Modifier.sizeIn(maxWidth = 48.dp, maxHeight = 48.dp).fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(Color.Black)
                            .border(if (selected) 2.5.dp else 1.dp, if (selected) Noor.colors.gold else Noor.colors.cardBorder, CircleShape)
                            .selectable(selected, role = Role.RadioButton) { onChange { it.copy(color = c) } }
                            .semantics { contentDescription = name },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.fillMaxSize(0.58f).clip(CircleShape).background(c.palette().accent), contentAlignment = Alignment.Center) {
                            if (selected) Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.fillMaxSize(0.7f))
                        }
                    }
                }
            }
        }
        Text(
            stringResource(aod.color.label()) + if (aod.color == NightColor.RED) " · " + stringResource(R.string.nc_color_red_desc) else "",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 10.dp),
        )
    }
}
