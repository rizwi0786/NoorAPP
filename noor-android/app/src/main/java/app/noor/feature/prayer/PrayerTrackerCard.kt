package app.noor.feature.prayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.noor.R
import app.noor.domain.model.CurrentPrayer
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import app.noor.domain.prayer.TrackerDay
import app.noor.ui.components.FitText
import app.noor.ui.components.GlassCard
import app.noor.ui.theme.Noor
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.currentLocale
import app.noor.ui.util.is24Hour
import app.noor.ui.util.label
import java.time.ZonedDateTime

/**
 * The run of complete days and the day's tally, then one line saying what to do or what counts.
 * It heads the tracker wherever the tracker is shown.
 */
@Composable
private fun ColumnScope.StreakHeader(day: TrackerDay, now: ZonedDateTime, lang: String) {
    val gold = Noor.colors.gold
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val running = day.streak > 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (running) {
            Icon(Icons.Rounded.LocalFireDepartment, null, tint = gold, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(6.dp))
        }
        FitText(
            if (running) TimeFmt.digits(stringResource(R.string.widget_streak, day.streak), lang) else stringResource(R.string.widget_streak_start),
            modifier = Modifier.weight(1f),
            style = if (running) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleMedium,
            color = if (running) gold else MaterialTheme.colorScheme.onSurface,
            minScale = 0.7f,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            if (day.done >= day.times.size) stringResource(R.string.widget_tracker_done) else TimeFmt.digits(stringResource(R.string.widget_tracker_title, day.done), lang),
            style = MaterialTheme.typography.labelLarge, color = muted,
        )
    }
    Spacer(Modifier.height(2.dp))
    Text(
        stringResource(
            when {
                day.date != now.toLocalDate() -> R.string.tracker_yesterday
                // Someone who has not ticked anything yet first learns how; after that, what makes a day count.
                !running && day.done == 0 -> R.string.tracker_hint
                else -> R.string.streak_rule
            },
        ),
        style = MaterialTheme.typography.bodySmall, color = muted,
    )
}

/** The circle that is ticked once a prayer is prayed. It is faint until the prayer's time has begun. */
@Composable
private fun Tick(prayed: Boolean, started: Boolean, size: Dp) {
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier.size(size).clip(CircleShape).then(
            if (prayed) Modifier.background(Noor.colors.gold)
            else Modifier.border(if (started) 2.dp else 1.5.dp, if (started) ink.copy(alpha = 0.7f) else muted.copy(alpha = 0.35f), CircleShape),
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (prayed) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(size * 0.64f))
    }
}

/**
 * The prayer tracker on the Prayer screen: the run of complete days first, then the day's five
 * prayers as circles to tick once prayed, each with its time. It is the same list as the
 * home-screen widget's. Before Fajr it is still yesterday's, so Isha can be ticked.
 *
 * [current] is the ongoing prayer, whose column is framed.
 */
@Composable
fun PrayerTrackerCard(day: TrackerDay, now: ZonedDateTime, lang: String, current: CurrentPrayer?, onToggle: (PrayerName) -> Unit) {
    val gold = Noor.colors.gold
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val use24 = is24Hour(null)
    val locale = currentLocale()
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        // The streak leads: it is what the ticks below are for.
        StreakHeader(day, now, lang)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            day.times.forEach { p ->
                val prayed = p.name in day.prayed
                val started = day.started(p, now)
                val isCurrent = current != null && current.name == p.name && current.start.toInstant() == p.time.toInstant()
                val label = stringResource(p.name.label())
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.weight(1f).padding(horizontal = 2.dp).clip(shape)
                        .then(if (isCurrent) Modifier.background(gold.copy(alpha = 0.10f)).border(1.dp, gold.copy(alpha = 0.45f), shape) else Modifier)
                        .toggleable(value = prayed, enabled = started, role = Role.Checkbox, onValueChange = { onToggle(p.name) })
                        .padding(vertical = 8.dp)
                        .semantics { contentDescription = label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    FitText(
                        label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium),
                        color = if (isCurrent) gold else if (started) ink else muted,
                        minScale = 0.7f,
                    )
                    Spacer(Modifier.height(6.dp))
                    Tick(prayed, started, 32.dp)
                    Spacer(Modifier.height(6.dp))
                    // One line always: at a large text size "12:04 PM" would otherwise break in two.
                    FitText(
                        TimeFmt.shortTime(p.time, use24, lang, locale),
                        style = MaterialTheme.typography.labelSmall, color = if (started) ink.copy(alpha = 0.85f) else muted, minScale = 0.7f,
                    )
                }
            }
        }
    }
}

/**
 * Home's row of the day's five prayers. Each chip shows the prayer's sign, its name and its time,
 * and under them a small circle that is ticked by tapping the chip once the prayer is prayed.
 * The ongoing prayer's chip is framed.
 *
 * [times] are today's, so the times read are always the coming ones. The ticks are [day]'s, which
 * until Fajr is still yesterday: Isha prayed after midnight can be ticked.
 */
@Composable
fun PrayerDayChips(times: List<PrayerTime>, day: TrackerDay, now: ZonedDateTime, lang: String, current: CurrentPrayer?, onToggle: (PrayerName) -> Unit) {
    val gold = Noor.colors.gold
    val use24 = is24Hour(null)
    val locale = currentLocale()
    val names = times.map { stringResource(it.name.label()) }
    val clock = times.map { TimeFmt.shortTime(it.time, use24, lang, locale) }
    val nameStyle = MaterialTheme.typography.labelMedium
    val timeStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
    val shape = RoundedCornerShape(18.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = if (maxWidth < 340.dp) 6.dp else 8.dp
        val pad = 4.dp
        val inner = (maxWidth - gap * (times.size - 1).coerceAtLeast(0)) / times.size.coerceAtLeast(1) - pad * 2
        // All five share one size: a chip whose text alone was shrunk would look out of step.
        val nameFit = nameStyle.fitting(names, inner)
        val timeFit = timeStyle.fitting(clock, inner)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            times.forEachIndexed { i, p ->
                val tracked = day.times.firstOrNull { it.name == p.name }
                val prayed = p.name in day.prayed
                val started = tracked != null && day.started(tracked, now)
                val isCurrent = current != null && current.name == p.name
                Column(
                    Modifier.weight(1f).clip(shape)
                        .background(if (isCurrent) gold.copy(alpha = 0.14f) else Noor.colors.cardSurface)
                        .border(1.dp, if (isCurrent) gold.copy(alpha = 0.5f) else Noor.colors.cardBorder, shape)
                        .toggleable(value = prayed, enabled = started, role = Role.Checkbox, onValueChange = { onToggle(p.name) })
                        .padding(horizontal = pad, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(p.name.icon(), null, tint = gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.height(2.dp))
                    Text(names[i], style = nameFit, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    Text(clock[i], style = timeFit, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    Tick(prayed, started, 20.dp)
                }
            }
        }
    }
}

/**
 * The streak, at the top of Home: the flame and the number of complete days in a row, also when
 * that is still nought, so there is always a number to raise. Tapping it opens the tracker.
 */
@Composable
fun StreakBadge(streak: Int, lang: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val gold = Noor.colors.gold
    val running = streak > 0
    val shape = RoundedCornerShape(18.dp)
    val spoken = TimeFmt.digits(stringResource(R.string.widget_streak, streak), lang)
    Column(
        modifier.clip(shape)
            .background(if (running) gold.copy(alpha = 0.14f) else Noor.colors.cardSurface)
            .border(1.dp, if (running) gold.copy(alpha = 0.5f) else Noor.colors.cardBorder, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LocalFireDepartment, null, tint = if (running) gold else gold.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                TimeFmt.digits(streak.toString(), lang),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = if (running) gold else MaterialTheme.colorScheme.onSurface,
                maxLines = 1, softWrap = false,
            )
        }
        Text(stringResource(R.string.streak_badge_label), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** One quiet line under the chips: how to tick at first, then how many are left, then that the day is won. */
@Composable
fun TrackerNote(day: TrackerDay, now: ZonedDateTime, lang: String, modifier: Modifier = Modifier) {
    val left = day.times.size - day.done
    val text = when {
        day.date != now.toLocalDate() -> stringResource(R.string.tracker_yesterday)
        left <= 0 -> stringResource(R.string.streak_day_done)
        day.done == 0 -> stringResource(R.string.tracker_hint)
        left == 1 -> stringResource(R.string.streak_left_one)
        left == 2 -> TimeFmt.digits(stringResource(R.string.streak_left_two), lang)
        else -> TimeFmt.digits(stringResource(R.string.streak_left_few, left), lang)
    }
    Text(
        text, modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
        color = if (left <= 0) Noor.colors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** This style, made smaller (to no less than [min] of its size) until every one of [texts] fits [width] on one line. */
@Composable
private fun TextStyle.fitting(texts: List<String>, width: Dp, min: Float = 0.68f): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(this, texts, width, density) {
        val room = with(density) { width.toPx() }
        val widest = texts.maxOfOrNull { measurer.measure(it, this, softWrap = false, maxLines = 1, density = density).size.width } ?: 0
        if (widest <= room) this else copy(fontSize = fontSize * (room / widest * 0.97f).coerceAtLeast(min), letterSpacing = 0.sp)
    }
}
