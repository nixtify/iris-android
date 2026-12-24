package app.iris.local

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.database.sqlite.SQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.loseAlarms
import app.iris.local.Phone.rings
import app.iris.local.Phone.setClock
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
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

/**
 * A sequence of timers over a restart of the phone. Until it is unlocked only the step that ran can ring; what became of the others the
 * user must hear afterwards, and nothing twice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de")
class RingSequenceLockedTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val store = LocalStore(context)
    private val scheduler = ReminderScheduler(context)
    private val now get() = System.currentTimeMillis()

    @Before fun setUp() { clear(); manager.cancelAll(); loseAlarms(context); allowNotifications(context); exactAlarms(true); setClock() }
    @After fun clear() { Phone.lock(context, false); store.all().forEach { store.delete(it.id) } }

    private val pasta = SequenceStep("Nudeln", 600_000)
    private val rest = SequenceStep("ziehen lassen", 300_000)

    private fun due(vararg steps: SequenceStep, rounds: Int = 1, at: Int = 0): LocalEntry {
        val sequence = TimerSequence(steps.toList(), rounds, at)
        return LocalEntry(id = "s", kind = EntryKind.TIMER, title = "Kochen", dueAt = now - 1000, durationMs = sequence.step.durationMs, sequence = sequence)
            .also { store.put(it); scheduler.schedule(it) }
    }

    private fun shown(slot: Int): Notification? = manager.activeNotifications.singleOrNull { it.tag == "s" && it.id == slot }?.notification
    private val signal get() = shown(RingNotice.SIGNAL)
    private val countdown get() = shown(RingNotice.NOTIFICATION)
    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private val Notification.insistent get() = flags and Notification.FLAG_INSISTENT != 0
    private val planned get() = alarms(context).filter { Phone.idOf(it) == "s" }

    private fun ringLocked() { Phone.restart(context); rings(context, "s"); assertNotNull(countdown) }

    /** [millis] go by, seen from what is stored: the entry, and what is noted for the time before the unlocking. */
    private fun pass(millis: Long) {
        store.get("s")!!.let { store.put(it.copy(dueAt = it.dueAt!! - millis)) }
        val rings = JSONArray(Phone.plan(context).readText())
        for (i in 0 until rings.length()) rings.getJSONObject(i).let { ring ->
            ring.put("times", ring.getJSONArray("times").let { times -> JSONArray(List(times.length()) { times.getLong(it) - millis }) })
            if (ring.has("shown")) ring.put("shown", ring.getLong("shown") - millis)
        }
        Phone.plan(context).writeText(rings.toString())
    }

    @Test fun anEndNobodyHeardIsReportedWithItsTime() {
        due(pasta, rest)
        ringLocked()
        Phone.swipes(context, "s")
        pass(3_600_000)
        Phone.unlock(context)
        assertTrue(countdown!!.title.startsWith("Timer abgelaufen: "))
        assertTrue("an hour later it does not ring for minutes", !countdown!!.insistent)
        assertNull(store.get("s"))
    }

    @Test fun anEndThatJustCameStillRings() {
        due(pasta, rest)
        ringLocked()
        Phone.swipes(context, "s")
        pass(330_000)
        Phone.unlock(context)
        assertTrue(countdown!!.insistent)
        assertNotNull("it can be started again", store.get("s"))
    }

    @Test fun aStepThatWaitsNowRings() {
        due(pasta, rest.copy(wait = true), pasta)
        ringLocked()
        Phone.swipes(context, "s")
        pass(330_000)
        Phone.unlock(context)
        assertTrue(store.get("s")!!.waits)
        assertEquals("ziehen lassen: fertig", signal!!.title)
        assertTrue(signal!!.insistent)
    }

    @Test fun whatRangAndWasStoppedIsNotSignalledAgain() {
        due(pasta.copy(wait = true), rest)
        ringLocked()
        Phone.presses(context, "s", "Stopp")
        Phone.unlock(context)
        assertTrue(store.get("s")!!.waits)
        assertNull(signal)
        assertNotNull("it says that it waits", countdown)
        scheduler.done("s")

        due(pasta, rest, at = 1)
        ringLocked()
        Phone.presses(context, "s", "Stopp")
        Phone.unlock(context)
        assertTrue("the last step was over and stopped", store.get("s") == null && countdown == null && signal == null)
    }

    /** The phone was unlocked and Iris has not heard of it yet: the notification without a title is still there, and it says only "Stop". */
    private fun afterTheUnlocking(reaction: () -> Unit, vararg steps: SequenceStep, at: Int = 0) {
        due(*steps, at = at)
        ringLocked()
        Phone.lock(context, false)
        reaction()
        Phone.sends(context, Intent.ACTION_BOOT_COMPLETED)
    }

    @Test fun stopWithoutATitleStopsTheStepAndNotTheSequence() {
        for (reaction in listOf({ Phone.presses(context, "s", "Stopp") }, { Phone.swipes(context, "s") })) {
            afterTheUnlocking(reaction, pasta, rest)
            assertEquals(1, store.get("s")!!.sequence!!.at)
            assertEquals("Kochen: ziehen lassen · Schritt 2 von 2", countdown!!.title)
            assertEquals(store.get("s")!!.dueAt, planned.single().triggerAtMs)
            scheduler.done("s")

            afterTheUnlocking(reaction, pasta.copy(wait = true), rest)
            assertTrue(store.get("s")!!.waits)
            assertNull("stopped is stopped", signal)
            scheduler.done("s")

            afterTheUnlocking(reaction, pasta, rest, at = 1)
            assertTrue("nothing was left of it", store.get("s") == null && countdown == null)
        }
    }

    @Test fun aLateStopLeavesTheCountdownThatStandsInItsPlace() {
        due(pasta, rest)
        ringLocked()
        val stop = countdown!!.actions.single().actionIntent
        Phone.unlock(context)
        stop.send()
        Phone.sends(context, Intent.ACTION_BOOT_COMPLETED)
        assertEquals(1, store.get("s")!!.sequence!!.at)
        assertEquals("Kochen: ziehen lassen · Schritt 2 von 2", countdown!!.title)
    }

    @Test fun aSecondStopLeavesTheReportOfTheEnd() {
        due(pasta, rest)
        ringLocked()
        val stop = countdown!!.actions.single().actionIntent
        pass(3_600_000)
        Phone.lock(context, false)
        repeat(2) { stop.send(); Phone.sends(context, Intent.ACTION_BOOT_COMPLETED) }
        assertNull(store.get("s"))
        assertTrue(countdown!!.title.startsWith("Timer abgelaufen: "))
    }

    @Test fun setBackTheClockDoesNotRepeatAStepThatRang() {
        for (stopped in listOf(true, false)) {
            due(pasta, rest)
            ringLocked()
            if (stopped) Phone.swipes(context, "s")
            pass(-300_000)
            Phone.unlock(context)
            assertEquals(1, store.get("s")!!.sequence!!.at)
            assertEquals(store.get("s")!!.dueAt, planned.single().triggerAtMs)
            scheduler.done("s")
        }
    }

    @Test fun aSingleTimerBringsNoSettingForSequences() {
        manager.deleteNotificationChannel("iris-timer-step")
        scheduler.startTimer(600, "Tee")
        scheduler.ringProblem()
        assertNull(manager.getNotificationChannel("iris-timer-step"))
        due(pasta, rest)
        assertNotNull(manager.getNotificationChannel("iris-timer-step"))
    }

    @Test fun whatWaitedAndCannotBeReadAnyMoreDoesNotStay() {
        due(pasta.copy(wait = true), rest)
        rings(context, "s")
        assertTrue(store.get("s")!!.waits)
        LocalStore::class.java.getDeclaredField("db").apply { isAccessible = true }.get(store)
            .let { it as SQLiteOpenHelper }.writableDatabase.execSQL("UPDATE entries SET sequence = 'broken'")
        scheduler.replan()
        assertTrue(store.get("s") == null && countdown == null && signal == null)
    }

    /** 600 lives of a sequence that rings before the unlocking, by chance but always the same ones. */
    @Test fun whateverHappensBeforeTheUnlockingTheUserHearsOfIt() {
        val chance = Random(2111)
        val seen = mutableMapOf<Moved, Int>()
        repeat(600) { life ->
            val steps = List(chance.nextInt(2, 5)) { SequenceStep("Schritt $it", chance.nextLong(10, 400) * 1000, wait = chance.nextInt(4) == 0) }
            val rounds = chance.nextInt(1, 3)
            due(*steps.toTypedArray(), rounds = rounds, at = chance.nextInt(steps.size * rounds))
            ringLocked()
            // 0: still on screen, 1: stopped while locked, 2: stopped after the unlocking, before Iris took over
            val stopped = chance.nextInt(3)
            if (stopped == 1) Phone.swipes(context, "s")
            val rang = store.get("s")!!.dueAt!!
            val later = chance.nextLong(0, 1500) * 1000
            pass(later)
            val (expected, moved, since) = store.get("s")!!.caughtUp(now)
            seen.merge(moved, 1, Int::plus)
            if (stopped == 2) { Phone.lock(context, false); Phone.swipes(context, "s"); Phone.sends(context, Intent.ACTION_BOOT_COMPLETED) } else Phone.unlock(context)

            val left = store.get("s")
            val what = "life $life: $moved, stopped $stopped, ${later / 1000} s later, $steps"
            val silent = stopped != 0 && since == rang - later
            when (moved) {
                Moved.ENDED -> {
                    assertEquals(what, silent, countdown == null)
                    assertEquals(what, silent || RingNotice.longOver(since, now), left == null)
                }
                Moved.WAITS -> { assertTrue(what, left!!.waits && countdown != null); assertEquals(what, silent, signal == null) }
                else -> { assertTrue(what, countdown != null); assertEquals(what, silent, signal == null) }
            }
            if (moved != Moved.ENDED) assertEquals(what, expected, left)
            assertEquals(what, if (left?.rings == true) 1 else 0, planned.size)
            scheduler.done("s")
            assertTrue(what, planned.isEmpty() && countdown == null && signal == null)
        }
        assertTrue("every end comes often enough: $seen", Moved.entries.filter { it != Moved.NOT }.all { seen.getOrDefault(it, 0) > 50 })
    }
}
