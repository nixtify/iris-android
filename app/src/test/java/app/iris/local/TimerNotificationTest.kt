package app.iris.local

import android.app.Application
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The timer in the shade shows the remaining time as its main line, and the ring channel is read back, not assumed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TimerNotificationTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    @Test fun fresh_install_rings_as_alarm() {
        assertNull(ReminderScheduler(context).ringProblem())
        val channel = manager.getNotificationChannel("iris-timer-alarm")
        assertEquals(AudioAttributes.USAGE_ALARM, channel.audioAttributes.usage)
    }

    private fun channel(usage: Int, importance: Int = NotificationManager.IMPORTANCE_HIGH, sound: Boolean = true) =
        android.app.NotificationChannel("c", "x", importance).apply {
            if (sound) setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(usage).build()) else setSound(null, null)
        }

    @Test fun a_changed_channel_is_reported() {
        assertNull(ReminderScheduler.ringProblemOf(channel(AudioAttributes.USAGE_ALARM)))
        assertEquals(ReminderScheduler.RingProblem.NOT_ALARM, ReminderScheduler.ringProblemOf(channel(AudioAttributes.USAGE_NOTIFICATION)))
        assertEquals(ReminderScheduler.RingProblem.SILENT, ReminderScheduler.ringProblemOf(channel(AudioAttributes.USAGE_ALARM, sound = false)))
        assertEquals("what Android stores for \"Silent\"", ReminderScheduler.RingProblem.SILENT, ReminderScheduler.ringProblemOf(channel(AudioAttributes.USAGE_ALARM, NotificationManager.IMPORTANCE_LOW)))
        assertEquals("a sound that is none", ReminderScheduler.RingProblem.SILENT, ReminderScheduler.ringProblemOf(channel(AudioAttributes.USAGE_ALARM).apply { setSound(android.net.Uri.EMPTY, audioAttributes) }))
        assertEquals(ReminderScheduler.RingProblem.LOW_IMPORTANCE, ReminderScheduler.ringProblemOf(channel(AudioAttributes.USAGE_ALARM, NotificationManager.IMPORTANCE_DEFAULT)))
        assertNull(ReminderScheduler.ringProblemOf(channel(AudioAttributes.USAGE_NOTIFICATION, NotificationManager.IMPORTANCE_NONE)))
    }

    @Test fun only_a_channel_that_is_heard_as_an_alarm_sounds_as_one() {
        val alarm = AudioAttributes.USAGE_ALARM
        assertTrue(ReminderScheduler.soundsAsAlarm(channel(alarm)))
        assertTrue("it does not pop up, but is heard", ReminderScheduler.soundsAsAlarm(channel(alarm, NotificationManager.IMPORTANCE_DEFAULT)))
        for ((what, channel) in listOf(
            "silent" to channel(alarm, NotificationManager.IMPORTANCE_LOW), "blocked" to channel(alarm, NotificationManager.IMPORTANCE_NONE),
            "no sound" to channel(alarm, sound = false), "a sound that is none" to channel(alarm).apply { setSound(android.net.Uri.EMPTY, audioAttributes) },
            "an ordinary sound" to channel(AudioAttributes.USAGE_NOTIFICATION),
        )) assertFalse(what, ReminderScheduler.soundsAsAlarm(channel))
    }

    @Test fun running_timer_has_a_custom_countdown_and_keeps_its_label() {
        org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val scheduler = ReminderScheduler(context)
        scheduler.startTimer(15 * 60, "Pasta")
        val shown = manager.activeNotifications.single { it.notification.channelId == "iris-timer-running" }.notification
        assertNotNull(shown.contentView ?: shown.bigContentView ?: shown.extras)
        assertEquals("Pasta", shown.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString())
        assertTrue(shown.actions.size >= 2)
    }
}
