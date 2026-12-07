package app.noor.notifications

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.noor.MainActivity
import app.noor.data.prayer.PrayerLogRepository
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import app.noor.domain.prayer.PrayerStreak
import app.noor.domain.prayer.StreakNudge
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZonedDateTime

/** What the prayer alert and the evening streak reminder show, and what their buttons carry. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class PrayerNotificationsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val date = LocalDate.of(2026, 12, 6)

    @Before fun allowNotifications() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun shown(id: Int): Notification? = manager.activeNotifications.firstOrNull { it.id == id }?.notification
    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun nudge(streak: Int, vararg missing: PrayerName) =
        StreakNudge(date, missing.map { PrayerTime(it, ZonedDateTime.now().minusHours(1)) }, streak)

    @Test fun thePrayerAlert_hasAPrayedButtonForItsOwnDay_andOpensThePrayerScreen() {
        PrayerNotifications.post(context, PrayerName.ASR, System.currentTimeMillis(), date)
        val n = shown(PrayerNotifications.ID_PRAYER + PrayerName.ASR.ordinal)!!
        assertEquals("Asr time", n.title())
        assertEquals(NotificationChannels.PRAYER, n.channelId)
        // Each prayer has a line of its own; opened out, the time (or the day's tally) follows it.
        assertEquals("The afternoon is passing. Make time for Asr.", n.text())
        assertTrue(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().startsWith("The afternoon is passing. Make time for Asr.\nCalculated time: "))
        PrayerNotifications.post(context, PrayerName.MAGHRIB, System.currentTimeMillis(), date, detail = "Until 6:58 PM · 3 of 5 prayed · 12-day streak", fasting = true)
        val maghrib = shown(PrayerNotifications.ID_PRAYER + PrayerName.MAGHRIB.ordinal)!!
        assertEquals("It is time to open your fast, and then to pray Maghrib.", maghrib.text())
        assertEquals("It is time to open your fast, and then to pray Maghrib.\nUntil 6:58 PM · 3 of 5 prayed · 12-day streak", maghrib.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
        assertEquals(PrayerName.entries.size, PrayerName.entries.map { PrayerNotifications.message(context, it) }.toSet().size)

        val open = shadowOf(n.contentIntent)
        assertTrue(open.isActivityIntent)
        assertEquals(MainActivity::class.java.name, open.savedIntent.component?.className)
        assertEquals("noor://open/prayer", open.savedIntent.dataString)

        assertEquals(1, n.actions.size)
        assertEquals("Prayed", n.actions[0].title.toString())
        val mark = shadowOf(n.actions[0].actionIntent)
        assertTrue(mark.isBroadcastIntent)
        assertEquals(PrayerAlarmReceiver::class.java.name, mark.savedIntent.component?.className)
        assertEquals(PrayerReminderScheduler.ACTION_MARK, mark.savedIntent.action)
        assertEquals("ASR", mark.savedIntent.getStringExtra(PrayerReminderScheduler.EXTRA_PRAYER))
        assertEquals("2026-12-06", mark.savedIntent.getStringExtra(PrayerReminderScheduler.EXTRA_DATE))

        // Each prayer of each day has a button of its own: a later one does not overwrite it.
        PrayerNotifications.post(context, PrayerName.MAGHRIB, System.currentTimeMillis(), date.plusDays(1))
        assertEquals("2026-12-06", shadowOf(n.actions[0].actionIntent).savedIntent.getStringExtra(PrayerReminderScheduler.EXTRA_DATE))

        // Ticking Asr anywhere answers its alert.
        PrayerNotifications.cancelPrayer(context, PrayerName.ASR)
        assertNull(shown(PrayerNotifications.ID_PRAYER + PrayerName.ASR.ordinal))
    }

    @Test fun theTestAlert_hasNoButton() {
        PrayerNotifications.post(context, PrayerName.DHUHR, System.currentTimeMillis(), test = true)
        assertNull(shown(PrayerNotifications.ID_TEST)!!.actions)
    }

    @Test fun theStreakReminder_namesWhatIsLeft_andIsQuiet() {
        // Isha alone: its time is still running, and one tap finishes the day.
        PrayerNotifications.postStreak(context, nudge(12, PrayerName.ISHA), endsIn = 60_000)
        var n = shown(PrayerNotifications.ID_STREAK)!!
        assertEquals("Isha is still open", n.title())
        assertEquals("12-day streak. Keep it going: mark them before Fajr", n.text())
        assertEquals(NotificationChannels.STREAK, n.channelId)
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(NotificationChannels.STREAK).importance)
        assertEquals(60_000, n.timeoutAfter)
        assertEquals("noor://open/prayer", shadowOf(n.contentIntent).savedIntent.dataString)
        assertEquals(1, n.actions.size)
        val mark = shadowOf(n.actions[0].actionIntent).savedIntent
        assertEquals("ISHA", mark.getStringExtra(PrayerReminderScheduler.EXTRA_PRAYER))
        assertEquals("2026-12-06", mark.getStringExtra(PrayerReminderScheduler.EXTRA_DATE))
        assertTrue(PrayerNotifications.streakShowing(context))

        // An earlier prayer alone: its time has ended, so it is only "not marked".
        PrayerNotifications.postStreak(context, nudge(0, PrayerName.ASR))
        n = shown(PrayerNotifications.ID_STREAK)!!
        assertEquals("Asr is not marked yet", n.title())
        assertEquals("Mark all five today and your streak begins", n.text())
        assertEquals(1, n.actions.size)

        // Several: no single button; the tap opens the tracker.
        PrayerNotifications.postStreak(context, nudge(3, PrayerName.MAGHRIB, PrayerName.ISHA))
        n = shown(PrayerNotifications.ID_STREAK)!!
        assertEquals("2 prayers are not marked yet", n.title())
        assertNull(n.actions)
        PrayerNotifications.postStreak(context, nudge(3, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA))
        assertEquals("4 prayers are not marked yet", shown(PrayerNotifications.ID_STREAK)!!.title())

        PrayerNotifications.cancelStreak(context)
        assertFalse(PrayerNotifications.streakShowing(context))
    }

    @Test fun withoutPermission_nothingIsShown() {
        shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        PrayerNotifications.post(context, PrayerName.ASR, System.currentTimeMillis(), date)
        PrayerNotifications.postStreak(context, nudge(5, PrayerName.ISHA))
        assertEquals(0, manager.activeNotifications.size)
    }

    /** The "Prayed" button can be tapped twice, or after a tick made elsewhere, and never unticks. */
    @Test fun marking_isOneWay_andTheLogCanBeErased() = runBlocking {
        val log = PrayerLogRepository(context)
        log.clear()
        log.mark(date, PrayerName.ASR)
        log.mark(date, PrayerName.ASR)
        assertEquals(setOf(PrayerName.ASR), log.current()[date])
        assertFalse(log.toggle(date, PrayerName.ASR))
        assertNull(log.current()[date])
        PrayerStreak.FIVE.forEach { log.mark(date, it) }
        assertEquals(1, PrayerStreak.days(log.current(), date))
        log.clear()
        assertTrue(log.current().isEmpty())
    }
}
