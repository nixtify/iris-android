package app.iris.local

import android.app.Application
import android.app.Notification
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.lock
import app.iris.local.Phone.notification
import app.iris.local.Phone.restart
import app.iris.local.Phone.rings
import app.iris.local.Phone.setClock
import app.iris.local.Phone.unlock
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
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

/** What came due while the phone was off says when it was meant for, before the unlocking and after it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [ClosedStorage::class])
class RingLateTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = Phone.freshDatabase().let { LocalStore(context) }
    private val day = 86_400_000L

    private fun title(id: String) = notification(context, id)!!.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun text(id: String) = notification(context, id)!!.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private fun keepsRinging(id: String) = notification(context, id)!!.flags and Notification.FLAG_INSISTENT != 0

    /** The time as it is written on screen; the day depends on when the test runs. */
    private fun time(at: Long, locale: Locale = Locale.US) =
        LocalFormat.whenLabel(at, ZoneId.systemDefault().id, locale, timeFormatter = DateTimeFormatter.ofPattern("HH:mm"))

    @Before fun setUp() {
        setClock()
        lock(context, false)
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
        store.all().forEach { store.delete(it.id) }
        allowNotifications(context)
    }
    @After fun tearDown() = lock(context, false)

    private fun timer(late: Long) = LocalEntry(id = "t", kind = EntryKind.TIMER, title = "Nudeln", dueAt = System.currentTimeMillis() - late, durationMs = 600_000)
    private fun reminder(late: Long, repeat: String = "") = LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Beispiel anrufen", dueAt = System.currentTimeMillis() - late, repeat = repeat)

    /** The phone is on again and what was missed comes, with or without unlocking. */
    private fun onAgain(unlocked: Boolean, vararg entries: LocalEntry) {
        store.all().forEach { store.delete(it.id) }
        entries.forEach(store::put)
        restart(context)
        if (unlocked) unlock(context)
        entries.forEach { rings(context, it.id) }
    }

    @Test fun halfAMinuteIsNotLate() {
        for (unlocked in listOf(false, true)) {
            onAgain(unlocked, timer(30_000), reminder(30_000))
            assertEquals("Timer finished" to "Reminder", title("t") to title("r"))
        }
    }

    @Test fun fromAMinuteOnTheTimeIsNamed() {
        for (unlocked in listOf(false, true)) {
            val timer = timer(65_000); val reminder = reminder(65_000)
            onAgain(unlocked, timer, reminder)
            assertEquals("Timer finished: ${time(timer.dueAt!!)}" to "Reminder was due: ${time(reminder.dueAt!!)}", title("t") to title("r"))
            assertTrue("the timer still rings", keepsRinging("t"))
        }
    }

    @Test @Config(qualifiers = "de") fun inGermanToo() {
        val timer = timer(day); val reminder = reminder(day)
        onAgain(false, timer, reminder)
        assertEquals("Timer abgelaufen: ${time(timer.dueAt!!, Locale.GERMAN)}" to "Erinnerung war fällig: ${time(reminder.dueAt!!, Locale.GERMAN)}", title("t") to title("r"))
        assertTrue(title("t").contains("gestern"))
        assertEquals("Der Titel erscheint, sobald das Handy entsperrt ist.", text("r"))
    }

    @Test fun aTimerThatIsLongOverIsReportedOnce() {
        for (unlocked in listOf(false, true)) {
            val timer = timer(3 * 3_600_000L); val reminder = reminder(3 * 3_600_000L)
            onAgain(unlocked, timer, reminder)
            repeat(2) {
                assertEquals("Timer finished: ${time(timer.dueAt!!)}" to "Reminder was due: ${time(reminder.dueAt!!)}", title("t") to title("r"))
                assertFalse("one sound, not five minutes", keepsRinging("t"))
                assertEquals("it stays until it was seen", 0L, notification(context, "t")!!.timeoutAfter)
                assertNull(notification(context, "t")!!.fullScreenIntent)
                unlock(context)
            }
            assertEquals("Nudeln" to "Beispiel anrufen", text("t") to text("r"))
            assertNull("nothing is left that could be stopped or started again", store.get("t"))
            assertTrue(notification(context, "t")!!.actions.isNullOrEmpty())
            assertTrue(alarms(context).isEmpty())
        }
    }

    @Test fun ofThreeMissedTimesOnlyTheLastOneComes() {
        for (unlocked in listOf(false, true)) {
            val daily = reminder(2 * day + 3_600_000, repeat = "daily")
            // across a clock change a day has 23 or 25 hours, so the times are asked of the entry itself
            val times = daily.times().take(4).toList()
            onAgain(unlocked, daily)
            assertEquals("Reminder was due: ${time(times[2])}", title("r"))
            unlock(context)
            assertEquals("Beispiel anrufen", text("r"))
            assertEquals("the next one is still to come", listOf(times[3]), alarms(context).map { it.triggerAtMs })
            assertEquals(times[3], store.get("r")!!.dueAt)
        }
    }

    /** The plan holds seven times. After ten missed ones the phone names the seventh while locked, and the last one once it is unlocked. */
    @Test fun alsoOfMoreMissedTimesThanThePlanHoldsOnlyOneComes() {
        val daily = reminder(9 * day + 3_600_000, repeat = "daily")
        val times = daily.times().take(11).toList()
        onAgain(false, daily)
        assertEquals("Reminder was due: ${time(times[6])}", title("r"))
        unlock(context)
        assertEquals("Reminder was due: ${time(times[9])}", title("r"))
        assertEquals("nothing rings a second time", listOf(times[10]), alarms(context).map { it.triggerAtMs })
    }

    /** A timer that began to ring eight minutes late keeps its entry while it rings: its page and "Stop" need it. */
    @Test fun aLateTimerIsKeptWhileItRings() {
        onAgain(true, timer(8 * 60_000L))
        assertTrue(keepsRinging("t"))
        ReminderScheduler(context).replan()
        assertNotNull(store.get("t"))
    }
}
