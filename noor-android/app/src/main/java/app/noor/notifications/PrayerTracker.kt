package app.noor.notifications

import android.content.Context
import app.noor.data.prayer.PrayerLogRepository
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.PrayerName
import app.noor.domain.prayer.PrayerStreak
import app.noor.domain.repository.PrayerRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TrackerEntryPoint {
    fun settings(): SettingsRepository
    fun prayers(): PrayerRepository
    fun prayerLog(): PrayerLogRepository
}

private fun Context.tracker(): TrackerEntryPoint = EntryPointAccessors.fromApplication(applicationContext, TrackerEntryPoint::class.java)

/**
 * Ticking a prayer, wherever the tap came from (the Prayer screen, a widget, a notification's
 * "Prayed" button): the log first, then the notifications that speak about that prayer. The caller
 * refreshes the widgets, each in its own way.
 */
object PrayerTracker {
    /** Ticks or unticks [prayer] on [date]; returns true when it is now ticked. */
    suspend fun toggle(context: Context, date: LocalDate, prayer: PrayerName): Boolean {
        val on = context.tracker().prayerLog().toggle(date, prayer)
        changed(context, prayer, on)
        return on
    }

    /** Ticks [prayer] on [date]; a second time changes nothing. */
    suspend fun mark(context: Context, date: LocalDate, prayer: PrayerName) {
        context.tracker().prayerLog().mark(date, prayer)
        changed(context, prayer, true)
    }

    private suspend fun changed(context: Context, prayer: PrayerName, on: Boolean) {
        // Its alert has been answered.
        if (on) PrayerNotifications.cancelPrayer(context, prayer)
        runCatching { StreakReminder.refresh(context) }
    }
}

/** The evening streak reminder: whether there is one to show right now, and keeping it true. */
object StreakReminder {
    /** At its alarm: shows the reminder if it is due and has something to say. */
    suspend fun fire(context: Context) = update(context, onlyIfShowing = false)

    /** After a tick: a reminder already in the shade follows the tracker, and goes once the day is complete. */
    suspend fun refresh(context: Context) = update(context, onlyIfShowing = true)

    private suspend fun update(context: Context, onlyIfShowing: Boolean) {
        if (onlyIfShowing && !PrayerNotifications.streakShowing(context)) return
        val d = context.tracker()
        val s = d.settings().current()
        val now = ZonedDateTime.now()
        val date = now.toLocalDate()
        val today = if (s.prayer.streakReminder && s.location != null) d.prayers().schedule(date) else null
        if (today == null) {
            PrayerNotifications.cancelStreak(context); return
        }
        val yesterday = d.prayers().schedule(date.minusDays(1))
        val day = PrayerStreak.day(now, today, yesterday, d.prayerLog().current())
        // After midnight the tracker is still on yesterday: yesterday's evening, ending at today's Fajr.
        val late = day.date != date
        val due = PrayerStreak.nudgeTime(if (late) yesterday ?: today else today)
        // Not before its hour (a late alarm the next morning says nothing about the new day).
        val nudge = if (due != null && !now.isBefore(due)) PrayerStreak.nudge(day, now) else null
        if (nudge == null) {
            PrayerNotifications.cancelStreak(context); return
        }
        val next = if (late) today else d.prayers().schedule(date.plusDays(1))
        val fajr = next?.times?.firstOrNull { it.name == PrayerName.FAJR }?.time
        PrayerNotifications.postStreak(context, nudge, endsIn = fajr?.let { Duration.between(now, it).toMillis() }?.takeIf { it > 0 })
    }
}
