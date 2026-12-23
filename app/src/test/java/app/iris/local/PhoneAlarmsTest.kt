package app.iris.local

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioAttributes.USAGE_ALARM
import android.media.AudioAttributes.USAGE_MEDIA
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.net.Uri
import android.provider.AlarmClock
import androidx.test.core.app.ApplicationProvider
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.onAndroid
import app.iris.local.Phone.shown
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioManager

/** What the core learns about the phone's alarms before Iris asks whether to switch one off, and again after the yes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PhoneAlarmsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val scheduler = ReminderScheduler(context)
    private val phone = PhoneAlarms(context)
    private val soon = System.currentTimeMillis() + 600_000

    @Before fun setUp() { store.all().forEach { store.delete(it.id) }; allowNotifications(context); exactAlarms(true) }

    private fun next(): Pair<Any, String> = phone.state().let { it.get("next") to it.getString("next_app") }
    private fun ringing() = phone.state().getBoolean("ringing")

    /** A timer of Iris' own has ended and rings, as the notification system plays it. */
    private fun endTimer(id: String) {
        val ended = LocalEntry(id = id, kind = EntryKind.TIMER, title = "Timer", dueAt = System.currentTimeMillis() - 1000, durationMs = 60_000)
        store.put(ended)
        scheduler.deliver(id, ended.dueAt!!)
        assertTrue("iris-timer-alarm" in shown(context))
    }

    // --- whose the next alarm is ---

    @Test fun aPhoneWithoutAlarms() {
        Clocks.install(context, Clocks.ONE)
        assertEquals(JSONObject.NULL to "unknown", next())
        assertFalse(ringing())
    }

    @Test fun theNextAlarmIsTheClockAppsOrAnothers() {
        Clocks.install(context, Clocks.ONE)
        Clocks.setNext(context, soon, Clocks.ONE)
        assertEquals(soon to "clock", next())
        Clocks.setNext(context, soon, "com.example.sleep")
        assertEquals(soon to "other", next())
    }

    /** The alarm names no page to open, or Android hides whose it is. */
    @Test fun anAlarmThatDoesNotSayWhoseItIs() {
        Clocks.install(context, Clocks.ONE)
        Clocks.setNext(context, soon, null)
        assertEquals(soon to "unknown", next())
    }

    @Test fun withoutAClockAppNoAlarmIsKnownToBeItsOwn() {
        Clocks.setNext(context, soon, Clocks.ONE)
        assertEquals(soon to "unknown", next())
    }

    @Test fun ofTwoClockAppsTheChosenOneCounts() {
        Clocks.install(context, Clocks.ONE); Clocks.install(context, Clocks.TWO)
        Clocks.setNext(context, soon, Clocks.TWO)
        assertEquals("none is chosen", soon to "unknown", next())
        Clocks.choose(context, Clocks.TWO)
        assertEquals(soon to "clock", next())
        Clocks.setNext(context, soon, Clocks.ONE)
        assertEquals(soon to "other", next())
    }

    @Test fun googlesClockComesFirst() {
        Clocks.install(context, Clocks.ONE); Clocks.install(context, Clocks.GOOGLE)
        Clocks.choose(context, Clocks.ONE)
        Clocks.setNext(context, soon, Clocks.GOOGLE)
        assertEquals(soon to "clock", next())
        Clocks.setNext(context, soon, Clocks.ONE)
        assertEquals(soon to "other", next())
    }

    /** It could not switch the alarm off, so the request goes to the other one and that is the one to compare with. */
    @Test fun aClockThatTakesNoDismissalDoesNotCount() {
        Clocks.install(context, Clocks.GOOGLE, listOf(AlarmClock.ACTION_SET_ALARM)); Clocks.install(context, Clocks.ONE)
        Clocks.setNext(context, soon, Clocks.ONE)
        assertEquals(soon to "clock", next())
    }

    /** The user's clock sets and shows alarms but takes no dismissal, a second app takes everything: new alarms stay in the user's clock. */
    @Test fun aNewAlarmGoesToTheClockTheUserChose() {
        Clocks.install(context, Clocks.ONE, listOf(AlarmClock.ACTION_SET_ALARM, AlarmClock.ACTION_SHOW_ALARMS)); Clocks.install(context, Clocks.TWO)
        val clock = ClockApp(context)
        fun aimed(action: String) = clock.aim(Intent(action)).`package`
        assertNull("nothing is chosen: Android asks", aimed(AlarmClock.ACTION_SET_ALARM))
        Clocks.choose(context, Clocks.ONE, AlarmClock.ACTION_SET_ALARM); Clocks.choose(context, Clocks.ONE, AlarmClock.ACTION_SHOW_ALARMS)
        assertEquals(Clocks.ONE to Clocks.ONE, aimed(AlarmClock.ACTION_SET_ALARM) to aimed(AlarmClock.ACTION_SHOW_ALARMS))
        assertEquals(Clocks.TWO, aimed(AlarmClock.ACTION_DISMISS_ALARM))
        Clocks.setNext(context, soon, Clocks.ONE)
        assertEquals("Iris cannot switch it off", soon to "other", next())
    }

    /** Up to Android 11 Iris plans her timers like alarms, and Android then names the timer. */
    @Test fun anOwnTimerIsNoAlarmOfTheUser() = onAndroid(30) {
        Clocks.install(context, Clocks.ONE)
        val timer = LocalEntry(id = "t", kind = EntryKind.TIMER, title = "Timer", dueAt = soon, durationMs = 600_000)
        store.put(timer)
        assertTrue(scheduler.schedule(timer))
        assertEquals(JSONObject.NULL to "unknown", next())
        assertTrue("what comes after it is not known", phone.state().getBoolean("hidden"))
        scheduler.cancel(timer)
        Clocks.setNext(context, soon, Clocks.ONE)
        assertFalse(phone.state().getBoolean("hidden"))
    }

    // --- whether something rings ---

    @Test fun anAlarmRingsAndMusicDoesNot() {
        Clocks.sound(context, USAGE_MEDIA)
        assertFalse(ringing())
        Clocks.sound(context, USAGE_MEDIA, USAGE_ALARM)
        assertTrue(ringing())
        Clocks.sound(context)
        assertFalse(ringing())
    }

    @Test fun onlyIrisOwnTimerRings() {
        endTimer("t")
        Clocks.sound(context, USAGE_ALARM)
        assertFalse(ringing())
    }

    @Test fun anOwnTimerAndAnAlarmRing() {
        endTimer("t")
        Clocks.sound(context, USAGE_ALARM, USAGE_ALARM)
        assertTrue(ringing())
    }

    /** Android plays the sound of one notification at a time: two finished timers are one sound, and a second one is somebody else's. */
    @Test fun twoFinishedTimersAreOneSound() {
        endTimer("t"); endTimer("u")
        Clocks.sound(context, USAGE_ALARM)
        assertFalse(ringing())
        Clocks.sound(context, USAGE_ALARM, USAGE_ALARM)
        assertTrue(ringing())
    }

    @Test fun aStoppedTimerRingsNoMore() {
        endTimer("t")
        scheduler.done("t")
        Clocks.sound(context, USAGE_ALARM)
        assertTrue("the sound is somebody else's", ringing())
    }

    /** A timer that runs shows its countdown and is silent. */
    @Test fun aRunningTimerIsNoSound() {
        val running = LocalEntry(id = "t", kind = EntryKind.TIMER, title = "Timer", dueAt = soon, durationMs = 600_000)
        store.put(running)
        assertTrue(scheduler.schedule(running))
        Clocks.sound(context, USAGE_ALARM)
        assertTrue(ringing())
    }

    /** The user made finished timers silent: Android plays nothing, though the channel still names its sound. */
    @Test fun aTimerMadeSilentIsNotTakenForASound() {
        endTimer("t")
        context.getSystemService(NotificationManager::class.java).getNotificationChannel("iris-timer-alarm").importance = NotificationManager.IMPORTANCE_LOW
        Clocks.sound(context, USAGE_ALARM)
        assertTrue(ringing())
    }

    /** A finished timer whose notification stays without ringing, as one that is only reported late. */
    @Test fun aTimerThatIsOnlyShownIsNoSound() {
        endTimer("t")
        val manager = context.getSystemService(NotificationManager::class.java)
        val shown = manager.activeNotifications.single { it.notification.channelId == "iris-timer-alarm" }
        manager.notify(shown.tag, shown.id, Notification.Builder.recoverBuilder(context, shown.notification).setTimeoutAfter(0).build())
        Clocks.sound(context, USAGE_ALARM)
        assertTrue(ringing())
    }

    /** The user chose no sound, or an ordinary one, for finished timers: what sounds as an alarm is then not Iris. */
    @Test fun aTimerWithoutAnAlarmSoundIsNotTakenForOne() {
        val manager = context.getSystemService(NotificationManager::class.java)
        val ordinary = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
        for (sound in listOf(null, Uri.parse("content://example/sound"))) {
            endTimer("t")
            // what the user changes in the settings stands in the channel; an app cannot do it once the channel is there
            manager.getNotificationChannel("iris-timer-alarm").setSound(sound, ordinary)
            Clocks.sound(context, USAGE_ALARM)
            assertTrue("$sound", ringing())
            store.delete("t")
        }
    }

    @Test @Config(shadows = [SilentAboutSounds::class])
    fun whatCannotBeAskedDoesNotRing() {
        Clocks.install(context, Clocks.ONE)
        Clocks.setNext(context, soon, Clocks.ONE)
        assertFalse(ringing())
        assertEquals("the rest is told all the same", soon to "clock", next())
    }

    @Implements(AudioManager::class)
    class SilentAboutSounds : ShadowAudioManager() {
        @Implementation override fun getActivePlaybackConfigurations(): List<AudioPlaybackConfiguration> = throw SecurityException("example")
    }
}
