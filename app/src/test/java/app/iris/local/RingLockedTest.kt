package app.iris.local

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ComponentInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreBridge
import app.iris.lists.ListFixtures
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.idOf
import app.iris.local.Phone.lock
import app.iris.local.Phone.loseAlarms
import app.iris.local.Phone.notification
import app.iris.local.Phone.plan
import app.iris.local.Phone.presses
import app.iris.local.Phone.restart
import app.iris.local.Phone.rings
import app.iris.local.Phone.sends
import app.iris.local.Phone.setClock
import app.iris.local.Phone.swipes
import app.iris.local.Phone.unlock
import app.iris.local.Phone.wait
import app.iris.local.Phone.words
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From a restart to the first unlocking and right after it: everything rings, once, and nobody reads what it is about before. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [ClosedStorage::class])
class RingLockedTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = Phone.freshDatabase().let { LocalStore(context) }
    private val now = System.currentTimeMillis()
    private val soon = now + 600_000
    private val timer = LocalEntry(id = "t", kind = EntryKind.TIMER, title = "Nudeln", dueAt = soon, zone = "UTC", durationMs = 600_000)
    private val reminder = LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Beispiel anrufen", dueAt = soon + 1, zone = "UTC")
    /** Due while the phone restarts: they ring as soon as it is on. */
    private val timerNow = timer.copy(dueAt = now - 2000)
    private val reminderNow = reminder.copy(dueAt = now - 1000)
    private val dailyNow = LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Beispiel anrufen", dueAt = now - 1000, zone = "UTC", repeat = "daily")
    private val locked = "The title appears once the phone is unlocked."

    private fun planned() = alarms(context).associate { idOf(it) to it.triggerAtMs }
    private fun shown(id: String) = notification(context, id)!!
    private fun title(id: String) = shown(id).extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun text(id: String) = shown(id).extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private fun has(id: String, flag: Int) = shown(id).flags and flag != 0

    @Before fun setUp() {
        setClock()
        lock(context, false)
        store.all().forEach { store.delete(it.id) }
        allowNotifications(context)
    }
    @After fun tearDown() { lock(context, false) }

    // --- the plan ---

    @Test fun whatEverybodyCouldReadHoldsNoTitle() {
        store.put(timer); ListFixtures(context).old("n", "Eine Notiz"); store.put(reminder.copy(collection = "Privat"))
        val file = plan(context).readText()
        assertTrue(file.contains("\"r\"") && file.contains("\"t\""))
        for (secret in listOf("Nudeln", "Beispiel", "Privat", "Notiz", "\"n\"")) assertFalse(secret, file.contains(secret))
        assertEquals(setOf("id", "kind", "times"), org.json.JSONArray(file).getJSONObject(0).keys().asSequence().toSet())
        assertFalse("nothing of it in the ordinary storage", File(context.filesDir, RingPlan.FILE).exists())
        val open = context.createDeviceProtectedStorageContext().dataDir.walk().filter(File::isFile).toList()
        assertTrue("nothing else in the open storage: $open", open.all { it.name == RingPlan.FILE })
    }

    @Test fun thePlanFollowsEveryChange() {
        fun times() = RingPlan(context).read().associate { it.id to it.times.first() }
        listOf(timer, reminder).forEach(store::put)
        assertEquals(mapOf("t" to timer.dueAt, "r" to reminder.dueAt), times())
        store.put(reminder.copy(dueAt = timer.dueAt))
        assertEquals(timer.dueAt, times()["r"])
        ReminderScheduler(context).pause("t")
        assertEquals("a paused timer does not ring", setOf("r"), times().keys)
        ReminderScheduler(context).resume("t")
        assertEquals(setOf("r", "t"), times().keys)
        store.delete("r"); store.put(timer.copy(pending = false))
        assertTrue(times().isEmpty())
    }

    // --- before the unlocking ---

    /** Without this in the manifest Android starts nothing of Iris before the unlocking, and no other test would notice. */
    @Test fun onlyTheReceiverRunsBeforeTheUnlocking() {
        val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or PackageManager.MATCH_DISABLED_COMPONENTS
        val iris = context.packageManager.getPackageInfo(context.packageName, flags)
        val all = listOf<Array<out ComponentInfo>?>(iris.activities, iris.services, iris.receivers, iris.providers).flatMap { it.orEmpty().toList() }
        assertEquals(listOf(ReminderReceiver::class.java.name), all.filter { it.directBootAware }.map { it.name })
    }

    @Test fun afterARestartEverythingIsPlannedWithoutUnlocking() {
        store.put(timer); store.put(reminder)
        restart(context)
        assertEquals(mapOf("t" to timer.dueAt, "r" to reminder.dueAt), planned())
    }

    @Test fun bothRingWithoutUnlocking() {
        store.put(timerNow); store.put(reminderNow)
        restart(context)
        rings(context, "t"); rings(context, "r")
        assertEquals("Timer finished" to locked, title("t") to text("t"))
        assertEquals("Reminder" to locked, title("r") to text("r"))
        assertTrue("a timer rings until it is stopped", has("t", Notification.FLAG_INSISTENT))
        assertEquals("iris-timer-alarm" to "iris-reminders", shown("t").channelId to shown("r").channelId)
        assertEquals("the page of a finished timer cannot open yet", null, shown("t").fullScreenIntent)
        for (id in listOf("t", "r")) {
            assertEquals("it can be read and stopped on the lock screen", Notification.VISIBILITY_PUBLIC, shown(id).visibility)
            assertEquals(listOf("Stop"), shown(id).actions.map { it.title })
            for (secret in listOf("Nudeln", "Beispiel")) assertFalse(words(shown(id)).contains(secret))
        }
        assertTrue("nothing rings a second time", planned().isEmpty())
    }

    /** What the phone knows before the unlocking comes from the plan alone. */
    @Test fun theDatabaseIsNotAskedBeforeTheUnlocking() {
        RingPlan(context).replace(listOf(timerNow))
        restart(context)
        rings(context, "t")
        assertEquals("Timer finished", title("t"))
    }

    @Test fun aRestartWhileLockedDoesNotRingAgain() {
        store.put(timerNow); store.put(reminder)
        restart(context)
        rings(context, "t")
        restart(context)
        assertEquals(setOf("r"), planned().keys)
    }

    @Test fun aDailyReminderAlsoComesOnTheNextDays() {
        val day = 86_400_000L
        store.put(dailyNow)
        restart(context)
        rings(context, "r")
        assertEquals(dailyNow.dueAt!! + day, planned()["r"])
        // a day goes by: everything lies a day further back
        RingPlan(context).run { read().single().let { note(it.copy(times = it.times.map { t -> t - day }, shown = it.shown!! - day)) } }
        lock(context, false); store.put(dailyNow.copy(dueAt = dailyNow.dueAt - day)); lock(context)
        restart(context)
        rings(context, "r")
        assertEquals("Reminder", title("r"))
        assertEquals(dailyNow.dueAt + day, planned()["r"])
        unlock(context)
        assertEquals("Beispiel anrufen", text("r"))
        assertEquals(dailyNow.dueAt + day, planned()["r"])
        assertEquals(dailyNow.dueAt + day, store.get("r")!!.dueAt)
    }

    @Test fun whatMayNotBeShownStaysOpen() {
        store.put(reminderNow)
        restart(context)
        allowNotifications(context, false)
        rings(context, "r")
        assertNull(notification(context, "r"))
        allowNotifications(context)
        unlock(context)
        rings(context, "r")
        assertEquals("Beispiel anrufen", text("r"))
    }

    /** Before the unlocking the database cannot be changed; after it a timer that nobody could hear is over, as it is without a restart. */
    @Test fun aBlockedTimerIsOverAfterTheUnlocking() {
        store.put(timerNow)
        restart(context)
        allowNotifications(context, false)
        rings(context, "t")
        assertNull(notification(context, "t"))
        unlock(context)
        rings(context, "t")
        assertNull(store.get("t"))
        allowNotifications(context)
        ReminderScheduler(context).replan()
        assertTrue("it does not ring once notifications are allowed", planned().isEmpty() && RingPlan(context).read().isEmpty())
        assertNull(notification(context, "t"))
    }

    /** The clock can be wrong right after a restart, until the phone has the time from the network. */
    @Test fun anAlarmThatIsTooEarlyIsPlannedAgain() {
        store.put(reminder)
        restart(context)
        rings(context, "r")
        assertNull("not before its time", notification(context, "r"))
        assertEquals(reminder.dueAt, planned()["r"])
        loseAlarms(context)
        sends(context, Intent.ACTION_TIME_CHANGED)
        assertEquals(reminder.dueAt, planned()["r"])
    }

    // --- after the unlocking ---

    @Test fun theTitleIsAddedWithoutRingingAgain() {
        store.put(timerNow); store.put(reminderNow)
        restart(context)
        rings(context, "r"); rings(context, "t")
        unlock(context)
        assertEquals("Nudeln" to "Beispiel anrufen", text("t") to text("r"))
        for (id in listOf("t", "r")) {
            assertTrue("no second sound", has(id, Notification.FLAG_ONLY_ALERT_ONCE))
            assertFalse("Android would end or start the ringing", has(id, Notification.FLAG_INSISTENT))
            assertEquals(Notification.VISIBILITY_PRIVATE, shown(id).visibility)
        }
        assertTrue("it rings five minutes in all: ${shown("t").timeoutAfter}", shown("t").timeoutAfter in 200_000L..299_999L)
        assertEquals(listOf("Stop", "Start again"), shown("t").actions.map { it.title })
        assertEquals(listOf("Done", "In 10 minutes"), shown("r").actions.map { it.title })
        assertTrue(planned().isEmpty())
        assertFalse(store.get("t")!!.pending || store.get("r")!!.pending)
        assertTrue(RingPlan(context).read().isEmpty())
    }

    @Test fun whatWasStoppedStaysQuiet() {
        store.put(timerNow); store.put(reminderNow)
        restart(context)
        for (id in listOf("t", "r")) { rings(context, id); presses(context, id, "Stop"); assertNull(notification(context, id)) }
        unlock(context)
        assertTrue(planned().isEmpty())
        assertNull("a stopped timer is over", store.get("t"))
        assertNull(notification(context, "t"))
        // nobody could read yet what the reminder was about: it says so without a sound
        assertEquals("Beispiel anrufen", text("r"))
        assertTrue(shown("r").group != null && shown("r").groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY)
        assertFalse(store.get("r")!!.pending)
    }

    /** The user is faster than Iris: the phone is unlocked, but the notification does not say yet what it is about. */
    @Test fun whatIsStoppedRightAfterTheUnlockingStillShowsItsTitle() {
        for (stop in listOf<(String) -> Unit>({ presses(context, it, "Stop") }, { swipes(context, it) })) {
            store.put(timerNow); store.put(reminderNow)
            restart(context)
            rings(context, "r"); rings(context, "t")
            lock(context, false)
            stop("r"); stop("t")
            repeat(2) {
                assertEquals("Beispiel anrufen", text("r"))
                assertTrue("without a sound", has("r", Notification.FLAG_ONLY_ALERT_ONCE))
                assertNull("the timer is over", notification(context, "t"))
                assertNull(store.get("t"))
                unlock(context)
            }
            presses(context, "r", "Done")
            assertNull("now it was read", notification(context, "r"))
        }
    }

    /** The same when Iris hears of the unlocking first and of the button only then. */
    @Test fun aStopThatArrivesLateDoesNotTakeTheTitleAway() {
        store.put(timerNow); store.put(reminderNow)
        restart(context)
        rings(context, "r"); rings(context, "t")
        val stops = listOf("r", "t").flatMap { id -> shown(id).run { listOf(actions.single().actionIntent, deleteIntent) } }
        unlock(context)
        stops.forEach { it.send() }
        // the next broadcast is worked on after these
        unlock(context)
        assertEquals("Beispiel anrufen", text("r"))
        assertNull("the timer stops", notification(context, "t"))
        assertNull(store.get("t"))
    }

    @Test fun aStoppedDailyReminderComesAgainTheNextDay() {
        store.put(dailyNow)
        restart(context)
        rings(context, "r"); presses(context, "r", "Stop")
        unlock(context)
        assertEquals(dailyNow.dueAt!! + 86_400_000L, planned()["r"])
        assertEquals(dailyNow.dueAt!! + 86_400_000L, store.get("r")!!.dueAt)
    }

    /** The alarm was set before the unlocking and goes off after it, whether Iris has compared plan and database by then or not. */
    @Test fun anAlarmFromBeforeRingsOnceAfterTheUnlocking() {
        store.put(reminderNow)
        restart(context)
        lock(context, false)
        rings(context, "r")
        assertEquals("Beispiel anrufen", text("r"))
        context.getSystemService(NotificationManager::class.java).cancelAll()
        unlock(context)
        assertTrue(planned().isEmpty())
        assertNull(notification(context, "r"))
    }

    /** The core hears what rang before the unlocking. A sentence that is on the network holds it, and the next timer must not wait for that. */
    @Test fun aTimerRingsWhileTheCoreIsStillBusyAfterTheUnlocking() {
        store.put(reminderNow); store.put(timerNow)
        restart(context)
        rings(context, "r")
        val coreBusy = CountDownLatch(1); val sentenceDone = CountDownLatch(1)
        val sentence = Thread { synchronized(CoreBridge) { coreBusy.countDown(); sentenceDone.await(20, TimeUnit.SECONDS) } }.apply { isDaemon = true; start() }
        coreBusy.await()
        lock(context, false)
        ReminderScheduler.replanSoon(context)
        ReminderScheduler.inBackground(context) { deliver("t", timerNow.dueAt!!) }
        val rang = wait { notification(context, "t")?.channelId == "iris-timer-alarm" }
        sentenceDone.countDown(); sentence.join(5000)
        assertTrue(rang)
        assertEquals("Beispiel anrufen", text("r"))
    }

    // --- plan and database differ ---

    @Test fun whatIsOnlyInThePlanIsGoneAfterTheUnlocking() {
        RingPlan(context).replace(listOf(timerNow, reminder))
        restart(context)
        rings(context, "t")
        assertNotNull(notification(context, "t"))
        unlock(context)
        assertNull(notification(context, "t"))
        assertTrue(planned().isEmpty())
        assertTrue(RingPlan(context).read().isEmpty())
    }

    @Test fun whatIsOnlyInTheDatabaseIsPlannedAfterTheUnlocking() {
        store.put(reminder)
        for (lost in listOf<() -> Unit>({ plan(context).delete() }, { plan(context).writeText("[{\"id\":") })) {
            lost()
            restart(context)
            assertTrue(planned().isEmpty())
            unlock(context)
            assertEquals(mapOf("r" to reminder.dueAt), planned())
            assertEquals(listOf("r"), RingPlan(context).read().map { it.id })
        }
    }

    /** A change is made right after the unlocking, before Iris has compared the two. */
    @Test fun aMovedReminderRingsAtItsNewTime() {
        store.put(reminderNow); store.put(timer)
        restart(context)
        rings(context, "r")
        lock(context, false)
        val later = reminder.copy(dueAt = soon + 3_600_000)
        store.put(later)
        unlock(context)
        assertEquals(later.dueAt, planned()["r"])
        assertNull("the old notification is gone", notification(context, "r"))
        assertTrue(store.get("r")!!.pending)
    }
}
