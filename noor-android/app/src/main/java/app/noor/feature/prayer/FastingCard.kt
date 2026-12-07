package app.noor.feature.prayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.noor.R
import app.noor.domain.prayer.FastTimes
import app.noor.ui.components.FitText
import app.noor.ui.components.GlassCard
import app.noor.ui.theme.Noor
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.currentLocale
import app.noor.ui.util.is24Hour
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Ramadan mode's card: the countdown to iftar while fasting (to the end of suhoor at night), both
 * times, and the days of the Hijri month to tick once fasted.
 *
 * @param title the Hijri month's name ("Ramadan").
 * @param days every day of that month, first to last; days still to come cannot be ticked.
 */
@Composable
fun FastingCard(
    times: FastTimes, now: ZonedDateTime, lang: String, title: String,
    days: List<LocalDate>, fasted: Set<LocalDate>, onToggle: (LocalDate) -> Unit,
) {
    val gold = Noor.colors.gold
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val use24 = is24Hour(null)
    val locale = currentLocale()
    val today = now.toLocalDate()
    val done = days.count { it in fasted }
    fun digits(x: String) = TimeFmt.digits(x, lang)
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.NightsStay, null, tint = gold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            FitText(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = gold, minScale = 0.75f)
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.fast_count, digits(done.toString()), digits(days.size.toString())),
                style = MaterialTheme.typography.labelLarge, color = muted,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (times.fasting) R.string.fast_iftar_in else R.string.fast_suhoor_in), style = MaterialTheme.typography.bodyMedium, color = muted)
                val left = Duration.between(now, times.next).let { if (it.isNegative) Duration.ZERO else it }
                FitText(
                    TimeFmt.countdown(left, lang),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MaterialTheme.typography.titleLarge.fontFamily, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                // The one that comes next is the brighter of the two.
                Text(
                    stringResource(R.string.fast_suhoor_at, TimeFmt.shortTime(times.suhoorEnds, use24, lang, locale)),
                    style = MaterialTheme.typography.labelLarge, color = if (times.fasting) muted else ink,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.fast_iftar_at, TimeFmt.shortTime(times.iftar, use24, lang, locale)),
                    style = MaterialTheme.typography.labelLarge, color = if (times.fasting) ink else muted,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        // The month, a week to a row.
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            days.chunked(7).forEachIndexed { row, week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEachIndexed { i, date ->
                        val ticked = date in fasted
                        val open = !date.isAfter(today)
                        Box(
                            Modifier.weight(1f).clip(CircleShape)
                                .toggleable(value = ticked, enabled = open, role = Role.Checkbox, onValueChange = { onToggle(date) })
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(30.dp).clip(CircleShape).then(
                                    when {
                                        ticked -> Modifier.background(gold)
                                        date == today -> Modifier.border(1.5.dp, gold, CircleShape)
                                        else -> Modifier
                                    },
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    digits((row * 7 + i + 1).toString()),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (ticked || date == today) FontWeight.Bold else FontWeight.Medium),
                                    color = when {
                                        ticked -> MaterialTheme.colorScheme.surface
                                        open -> ink
                                        else -> muted.copy(alpha = 0.45f)
                                    },
                                )
                            }
                        }
                    }
                    // A short last week keeps its days under the same columns.
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (done == 0) {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.fast_hint), style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}
