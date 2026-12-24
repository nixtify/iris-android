package app.iris.local

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.media.AudioAttributes
import androidx.test.core.app.ApplicationProvider
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.loseAlarms
import app.iris.local.Phone.onAndroid
import app.iris.local.Phone.presses
import app.iris.local.Phone.rings
import app.iris.local.Phone.setClock
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.classic.AlarmActions

/** A sequence of timers goes on by itself: what is planned, what is stored, and what the user hears at each step. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de")
class RingSequenceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val store = LocalStore(context)
    private val scheduler = ReminderScheduler(context)
    private val now get() = System.currentTimeMillis()

    @Before fun setUp() { store.all().forEach { store.delete(it.id) }; manager.cancelAll(); loseAlarms(context); allowNotifications(context); exactAlarms(true); setClock() }

    /** The store is one for all tests of the app: what is left in it would ring in the next one. */
    @After fun tearDown() { store.all().forEach { store.delete(it.id) } }

    private val pasta = SequenceStep("Nudeln", 600_000)
    private val rest = SequenceStep("ziehen lassen", 300_000)

    /** A sequence whose step [at] is over since [ago] milliseconds, stored and planned. */
    private fun due(vararg steps: SequenceStep, rounds: Int = 1, at: Int = 0, ago: Long = 0): LocalEntry {
        val sequence = TimerSequence(steps.toList(), rounds, at)
        return LocalEntry(id = "s", kind = EntryKind.TIMER, title = "Kochen", dueAt = now - ago, durationMs = sequence.step.durationMs, sequence = sequence)
            .also { store.put(it); scheduler.schedule(it) }
    }

    private fun shown(slot: Int): Notification? = manager.activeNotifications.singleOrNull { it.tag == "s" && it.id == slot }?.notification
    private val signal get() = shown(RingNotice.SIGNAL)
    private val countdown get() = shown(RingNotice.NOTIFICATION)
    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.buttons() = actions.orEmpty().map { it.title.toString() }
    private val planned get() = alarms(context).filter { Phone.idOf(it) == "s" }

    @Test fun theNextStepBeginsWhenTheOneBeforeWasToEnd() {
        val before = due(pasta, rest, ago = 700)
        rings(context, "s")
        val after = store.get("s")!!
        assertEquals("nothing drifts", before.dueAt!! + rest.durationMs, after.dueAt)
        assertEquals(1 to rest.durationMs, after.sequence!!.at to after.durationMs)
        assertEquals(after.dueAt, planned.single().triggerAtMs)
        assertEquals("ziehen lassen", signal!!.title())
        assertEquals("iris-timer-step", signal!!.channelId)
        assertEquals("one sound, not until somebody comes", 0, signal!!.flags and Notification.FLAG_INSISTENT)
        assertEquals("Kochen: ziehen lassen · Schritt 2 von 2", countdown!!.title())
        assertEquals("the last step has no next one", listOf("Pause", "+1 Min", "Stopp"), countdown!!.buttons())
    }

    @Test fun theSignalOfAStepIsAsLoudAsAnAlarm() {
        RingNotice(context, RingAlarms(context)).ensureChannels(steps = true)
        assertEquals(AudioAttributes.USAGE_ALARM, manager.getNotificationChannel("iris-timer-step").audioAttributes.usage)
    }

    @Test fun anAlarmThatComesTwiceSignalsOnce() {
        val before = due(pasta, rest)
        scheduler.deliver("s", before.dueAt!!)
        val after = store.get("s")
        manager.cancel("s", RingNotice.SIGNAL)
        scheduler.deliver("s", before.dueAt)
        assertEquals(after, store.get("s"))
        assertNull(signal)
    }

    @Test fun lateByStepsOnlyTheOneThatRunsIsSignalled() {
        val work = SequenceStep("Übung", 20_000); val pause = SequenceStep("Pause", 10_000)
        // 20 seconds over: the pause has passed and the second round runs
        val before = due(work, pause, rounds = 8, ago = 15_000)
        rings(context, "s")
        assertEquals(2, store.get("s")!!.sequence!!.at)
        assertEquals(before.dueAt!! + 30_000, store.get("s")!!.dueAt)
        assertEquals("Übung", signal!!.title())
        assertEquals("Kochen: Übung · Runde 2 von 8", countdown!!.title())
    }

    @Test fun aStepThatWaitsRingsUntilTheUserGoesOn() {
        due(pasta.copy(wait = true), rest)
        rings(context, "s")
        assertTrue(store.get("s")!!.waits)
        assertTrue("nothing is planned while it waits", planned.isEmpty())
        assertEquals("Nudeln: fertig", signal!!.title())
        assertTrue(signal!!.flags and Notification.FLAG_INSISTENT != 0)
        assertEquals("quiet after five minutes", RingNotice.RING_MILLIS, signal!!.timeoutAfter)
        assertEquals(listOf("Weiter", "Stopp"), signal!!.buttons())
        // then only the quiet notification is left, and the sequence still waits
        manager.cancel("s", RingNotice.SIGNAL)
        scheduler.replan()
        assertTrue(store.get("s")!!.waits)
        assertEquals(listOf("Weiter", "Stopp"), countdown!!.buttons())
        val before = now
        presses(context, "s", "Weiter")
        assertTrue("it counts from now", store.get("s")!!.dueAt!! in before + rest.durationMs..now + rest.durationMs)
        assertNull(signal)
        assertEquals(1, planned.size)
    }

    @Test fun afterARestartOfThePhoneItStillWaits() {
        due(pasta.copy(wait = true), rest)
        rings(context, "s")
        Phone.restart(context); Phone.unlock(context)
        assertTrue(store.get("s")!!.waits)
        assertNotNull(countdown)
        assertTrue(planned.isEmpty())
    }

    @Test fun theLastStepRingsLikeATimer() {
        due(pasta, rest, at = 1)
        rings(context, "s")
        assertEquals("Timer abgelaufen", countdown!!.title())
        assertTrue(countdown!!.flags and Notification.FLAG_INSISTENT != 0)
        assertNull(signal)
        presses(context, "s", "Neu starten")
        assertEquals("from the first step", 0 to pasta.durationMs, store.get("s")!!.let { it.sequence!!.at to it.durationMs })
        assertEquals(1, planned.size)
        presses(context, "s", "Stopp")
        assertTrue(store.get("s") == null && planned.isEmpty() && countdown == null)
    }

    @Test fun longOverItIsReportedWithTheTimeItEnded() {
        due(pasta, rest, ago = 3_600_000)
        rings(context, "s")
        assertTrue(countdown!!.title().startsWith("Timer abgelaufen: "))
        assertEquals(0, countdown!!.flags and Notification.FLAG_INSISTENT)
        assertNull("nothing to start again", store.get("s"))
    }

    @Test fun whileThePhoneIsLockedTheStepRingsAndTheSequenceGoesOnAfterwards() {
        val before = due(pasta, rest, ago = 1000)
        Phone.restart(context)
        rings(context, "s")
        assertNotNull(countdown)
        Phone.unlock(context)
        val after = store.get("s")!!
        assertEquals(1 to before.dueAt!! + rest.durationMs, after.sequence!!.at to after.dueAt)
        assertEquals(after.dueAt, planned.single().triggerAtMs)
        assertEquals("Kochen: ziehen lassen · Schritt 2 von 2", countdown!!.title())
    }

    /** Android lets ordinary exact alarms of an app through about once a minute. */
    @Test fun shortStepsArePlannedLikeAClockAndAreNotTheUsersNextAlarm() {
        due(SequenceStep("Übung", 20_000), SequenceStep("Pause", 10_000), rounds = 8, ago = -20_000)
        assertNotNull(planned.single().alarmClockInfo)
        assertNull(AlarmActions(context).nextAlarm())
        scheduler.cancel(store.get("s")!!)
        due(pasta, rest, ago = -20_000)
        assertNull("a long one is not", planned.single().alarmClockInfo)
        scheduler.cancel(store.get("s")!!)
        onAndroid(30) { due(pasta, rest, ago = -20_000); assertNotNull(planned.single().alarmClockInfo) }
    }

    @Test fun theButtonsOfTheCountdown() {
        due(pasta, rest, ago = -400_000)
        assertEquals(listOf("Pause", "Nächster Schritt", "Stopp"), countdown!!.buttons())
        presses(context, "s", "Pause")
        assertTrue(store.get("s")!!.paused && planned.isEmpty())
        presses(context, "s", "Weiter")
        assertEquals(0, store.get("s")!!.sequence!!.at)
        presses(context, "s", "Nächster Schritt")
        assertEquals(1, store.get("s")!!.sequence!!.at)
        assertNull("the last step was skipped: it is over", scheduler.skip("s"))
        assertTrue(store.get("s") == null && planned.isEmpty() && countdown == null)
    }

    /** Whoever turned the notifications off meanwhile: it goes on without a sound, and nothing of it is left when it is over. */
    @Test fun withoutNotificationsItGoesOnAndEndsQuietly() {
        due(pasta, rest)
        allowNotifications(context, false)
        rings(context, "s")
        assertEquals(1, store.get("s")!!.sequence!!.at)
        val last = store.get("s")!!.let { it.copy(dueAt = now) }.also { store.put(it); scheduler.schedule(it) }
        scheduler.deliver("s", last.dueAt!!)
        assertNull(store.get("s"))
        assertTrue(planned.isEmpty())
    }

    /** 1,000 lives of a sequence, by chance but always the same ones. Time passes by moving what is stored into the past. */
    @Test fun whateverHappensOneAlarmFitsWhatIsStored() {
        val chance = Random(211)
        repeat(1000) { life ->
            val steps = List(chance.nextInt(2, 5)) { SequenceStep("Schritt $it", chance.nextLong(10, 120) * 1000, wait = chance.nextInt(4) == 0) }
            due(*steps.toTypedArray(), rounds = chance.nextInt(1, 4), ago = -chance.nextLong(1, 60_000))
            val done = mutableListOf<String>()
            while (done.size < 12) {
                val entry = store.get("s") ?: break
                val what = chance.nextInt(9); done += "$what at ${entry.sequence!!.at}"
                when (what) {
                    0 -> scheduler.pause("s")
                    1 -> scheduler.resume("s")
                    2 -> scheduler.skip("s")
                    3 -> scheduler.extend("s", 60_000)
                    4 -> { loseAlarms(context); scheduler.replan() }
                    5 -> if (entry.pending) scheduler.restart("s")
                    // the clock is set back: the alarm comes too early and is planned again
                    6 -> entry.dueAt?.takeIf { entry.rings }?.let { later -> store.put(entry.copy(dueAt = later + 90_000)); scheduler.replan(); scheduler.deliver("s", later + 90_000) }
                    else -> if (entry.rings) {
                        val passed = entry.copy(dueAt = now - chance.nextLong(0, 200_000))
                        store.put(passed)
                        manager.cancel("s", RingNotice.SIGNAL)
                        scheduler.deliver("s", passed.dueAt!!)
                        val after = store.get("s")
                        if (after?.pending == true) assertTrue("life $life: $done", (signal != null) && (after.waits || after.sequence!!.at > entry.sequence!!.at))
                        manager.cancel("s", RingNotice.SIGNAL)
                        scheduler.deliver("s", passed.dueAt)
                        assertNull("life $life, signalled twice: $done", signal)
                        assertEquals(after, store.get("s"))
                    }
                }
                val left = store.get("s")
                val expected = left?.takeIf { it.rings }?.dueAt
                assertEquals("life $life: $done", listOfNotNull(expected).size, planned.size)
                // what is due within a second is planned for the next one
                planned.firstOrNull()?.let { assertTrue("life $life: $done", it.triggerAtMs == expected || expected!! < it.triggerAtMs && it.triggerAtMs <= now + 1000) }
                assertTrue("life $life: $done", left == null || left.sequence!!.at < left.sequence.played)
            }
            store.get("s")?.let { scheduler.done("s") }
            assertTrue("life $life leaves nothing: $done", planned.isEmpty() && countdown == null && signal == null)
        }
    }
}
