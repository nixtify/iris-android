package app.iris.local

import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.closeChannel
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.loseAlarms
import app.iris.local.Phone.muteChannel
import app.iris.local.Phone.openChannel
import app.iris.local.Phone.setClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The change from one step of a sequence to the next has a channel of its own. Without it a sequence is not heard, a single timer is. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de")
class RingStepChannelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val scheduler = ReminderScheduler(context)
    private val access = RingAccess(context)
    private val muted = MutedRings(context)
    private val steps = "iris-timer-step"
    private val silent = RingFinding(EntryKind.TIMER, RingOutcome.SILENT, steps = true)

    @Before fun setUp() {
        clear(); loseAlarms(context); allowNotifications(context); exactAlarms(true); setClock()
        for (id in listOf("iris-timer-alarm", steps)) openChannel(context, id)
        muted.look()
    }
    @After fun clear() { store.all().forEach { store.delete(it.id) } }

    private fun timer(sequence: TimerSequence? = null) =
        LocalEntry(kind = EntryKind.TIMER, title = "Kochen", dueAt = System.currentTimeMillis() + 600_000, durationMs = 600_000, sequence = sequence)
    private val sequence = TimerSequence(listOf(SequenceStep("Nudeln", 600_000), SequenceStep("ziehen lassen", 300_000)))

    @Test fun aSequenceIsNotSetWhenItsStepsWouldNotBeNoticed() {
        assertTrue(scheduler.scheduleHeard(timer(sequence)))
        closeChannel(context, steps)
        assertFalse(scheduler.scheduleHeard(timer(sequence)))
        assertTrue("a single timer has no steps", scheduler.scheduleHeard(timer()))
        assertEquals(RingObstacle.CHANNEL, access.obstacle(setOf(silent)))
        assertNull(access.obstacle(setOf(silent.copy(steps = false))))
        assertEquals(steps, access.settings(RingObstacle.CHANNEL, setOf(EntryKind.TIMER), steps = true).getStringExtra(Settings.EXTRA_CHANNEL_ID))
    }

    @Test fun mutedStepsAreToldOnceAndOnlyWithASequence() {
        muteChannel(context, steps)
        assertTrue("it is shown, so it is set", scheduler.scheduleHeard(timer(sequence)))
        assertEquals(RingObstacle.SOUND, access.obstacle(setOf(silent)))
        assertEquals(steps, access.settings(RingObstacle.SOUND, setOf(EntryKind.TIMER), steps = true).getStringExtra(Settings.EXTRA_CHANNEL_ID))
        assertFalse(muted.untold(EntryKind.TIMER))
        assertTrue(muted.untold(EntryKind.TIMER, steps = true))
        muted.told(setOf(silent))
        assertFalse(muted.untold(EntryKind.TIMER, steps = true))
        muteChannel(context, "iris-timer-alarm")
        assertTrue("of the end the user was not told", muted.untold(EntryKind.TIMER, steps = true))
        openChannel(context, steps); muted.look(); muteChannel(context, steps)
        muted.told(setOf(silent.copy(steps = false)))
        assertTrue("the steps were heard in between", muted.untold(EntryKind.TIMER, steps = true))
    }
}
