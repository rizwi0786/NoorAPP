package app.noor.feature.prayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.noor.R
import app.noor.domain.model.CurrentPrayer
import app.noor.domain.model.PrayerName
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
 * The prayer tracker, on Home and on the Prayer screen: the run of complete days first, then the
 * day's five prayers as circles to tick once prayed, each with its time. It is the same list as the
 * home-screen widget's. Before Fajr it is still yesterday's, so Isha can be ticked.
 *
 * [current] is the ongoing prayer, whose column is framed.
 */
@Composable
fun PrayerTrackerCard(day: TrackerDay, now: ZonedDateTime, lang: String, current: CurrentPrayer?, onToggle: (PrayerName) -> Unit) {
    val gold = Noor.colors.gold
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val running = day.streak > 0
    val use24 = is24Hour(null)
    val locale = currentLocale()
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        // The streak leads: it is what the ticks below are for.
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (running) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = gold, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(6.dp))
            }
            FitText(
                if (running) TimeFmt.digits(stringResource(R.string.widget_streak, day.streak), lang) else stringResource(R.string.widget_streak_start),
                modifier = Modifier.weight(1f),
                style = if (running) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleMedium,
                color = if (running) gold else ink,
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
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).then(
                            if (prayed) Modifier.background(gold)
                            else Modifier.border(if (started) 2.dp else 1.5.dp, if (started) ink.copy(alpha = 0.7f) else muted.copy(alpha = 0.35f), CircleShape),
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (prayed) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(20.dp))
                    }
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
