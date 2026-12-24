package app.iris.core

import android.app.Application
import android.provider.AlarmClock
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.HostActions
import app.iris.local.Clocks
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.closeChannel
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.restrictBattery
import app.iris.local.Phone.shown
import java.io.File
import java.time.ZonedDateTime
import java.util.Calendar
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What the phone tells the core: what it can do, and whether the user will notice what the core planned. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AndroidPhoneTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val phone = AndroidPhone(context, HostActions(context))
    private val soon = System.currentTimeMillis() + 600_000
    private val timer = LocalEntry(id = "t", kind = EntryKind.TIMER, title = "Timer", dueAt = soon, durationMs = 600_000)
    private val reminder = LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Beispiel", dueAt = soon)

    @Before fun setUp() { store.all().forEach { store.delete(it.id) }; allowNotifications(context); exactAlarms(true) }

    private fun plan(entry: LocalEntry): Boolean { store.put(entry); return phone.schedule(CoreBridge.json(entry).toString()) }
    private fun rings() = phone.hasCapability("ring_timer") to phone.hasCapability("ring_reminder")

    /** The core asks by name, and a name this app does not know counts as "no". So each one the core has must be decided here. */
    @Test fun everyCapabilityOfTheCoreIsKnown() {
        val source = File("../core/crates/iris-core/src/host.rs").readText()
        val names = source.substringAfter("pub enum Capability {").substringBefore("\n}").lines().map { it.trim() }
            .mapNotNull { Regex("^([A-Z][A-Za-z]*),$").matchEntire(it)?.groupValues?.get(1) }
            .map { it.replace(Regex("(?<!^)([A-Z])"), "_$1").lowercase() }
        assertTrue("read from the core: $names", "ring_exact" in names && names.size > 15)
        assertEquals(names.toSortedSet(), phone.capabilities.keys.toSortedSet())
        assertFalse(phone.hasCapability("something_new"))
    }

    @Test fun whatIsHeardIsPlannedAndConfirmed() {
        assertTrue(plan(timer) && plan(reminder))
        assertEquals(setOf(soon), alarms(context).map { it.triggerAtMs }.toSet())
        assertEquals(2, alarms(context).size)
        assertEquals(true to true, rings())
        assertTrue(phone.hasCapability("ring_exact"))
    }

    @Test fun withoutNotificationsATimerIsRefusedAndLeavesNothingBehind() {
        allowNotifications(context, false)
        assertEquals(false to false, rings())
        assertFalse(plan(timer))
        assertTrue("no alarm and no countdown", alarms(context).isEmpty() && shown(context).isEmpty())
        // the core takes it back
        phone.unschedule("t"); phone.deleteEntry("t"); phone.unschedule("t")
        assertTrue(alarms(context).isEmpty() && shown(context).isEmpty())
    }

    @Test fun withoutNotificationsAReminderIsStillPlanned() {
        allowNotifications(context, false)
        assertFalse(plan(reminder))
        assertEquals("it comes once the user allows it", listOf(soon), alarms(context).map { it.triggerAtMs })
    }

    @Test fun onlyTheTimerNotificationsAreOff() {
        closeChannel(context, "iris-timer-alarm")
        assertEquals(false to true, rings())
        assertFalse(plan(timer))
        assertTrue(plan(reminder))
    }

    @Test fun onlyTheReminderNotificationsAreOff() {
        closeChannel(context, "iris-reminders")
        assertEquals(true to false, rings())
        assertTrue(plan(timer))
        assertFalse(plan(reminder))
    }

    @Test fun aPausedTimerRingsForNobodySoNothingIsMissing() {
        allowNotifications(context, false)
        assertTrue(plan(timer.copy(remainingMs = 300_000)))
        assertTrue(alarms(context).isEmpty())
    }

    /** The clock app gives no receipt. The phone's next alarm is one, when it has the time and belongs to the app that was asked. */
    @Test fun anAlarmIsConfirmedOnlyByTheClockAppThatWasAsked() {
        Clocks.install(context, Clocks.ONE)
        val at = ZonedDateTime.now().plusHours(2).withSecond(0).withNano(0)
        val alarm = JSONObject().put("hour", at.hour).put("minute", at.minute).toString()
        Clocks.setNext(context, at.toInstant().toEpochMilli(), Clocks.ONE)
        assertEquals(true, phone.setAlarm(alarm))
        for (app in listOf(Clocks.TWO, null)) {
            Clocks.setNext(context, at.toInstant().toEpochMilli(), app)
            assertEquals("$app", false, phone.setAlarm(alarm))
        }
    }

    /** The app that switches alarms off is another one: the new alarm is looked for where it was sent. */
    @Test fun anAlarmIsConfirmedByTheAppThatSetsIt() {
        val at = ZonedDateTime.now().plusHours(2).withSecond(0).withNano(0)
        val alarm = JSONObject().put("hour", at.hour).put("minute", at.minute).toString()
        Clocks.install(context, Clocks.ONE, listOf(AlarmClock.ACTION_DISMISS_ALARM)); Clocks.install(context, Clocks.TWO, listOf(AlarmClock.ACTION_SET_ALARM))
        for ((app, confirmed) in listOf(Clocks.TWO to true, Clocks.ONE to false)) {
            Clocks.setNext(context, at.toInstant().toEpochMilli(), app)
            assertEquals(app, confirmed, phone.setAlarm(alarm))
        }
    }

    /** Of two clock apps none is chosen, and the alarm does not say whose it is: two unknowns are no match. */
    @Test fun anAlarmOfAnUnknownAppIsNotConfirmed() {
        val at = ZonedDateTime.now().plusHours(2).withSecond(0).withNano(0)
        Clocks.install(context, Clocks.ONE); Clocks.install(context, Clocks.TWO)
        Clocks.setNext(context, at.toInstant().toEpochMilli(), null)
        assertEquals(false, phone.setAlarm(JSONObject().put("hour", at.hour).put("minute", at.minute).toString()))
    }

    @Test fun restrictedBatteryUseMeansMaybeLate() {
        restrictBattery(context)
        assertTrue(plan(timer))
        assertFalse(phone.hasCapability("ring_exact"))
        assertEquals("the user would notice them", true to true, rings())
    }

    /** The clock app counts from Sunday, the core from Monday. */
    @Test fun aRepeatingAlarmReachesTheClockAppWithItsDays() {
        for ((core, clock) in mapOf(
            listOf(1) to listOf(Calendar.MONDAY),
            listOf(1, 3) to listOf(Calendar.MONDAY, Calendar.WEDNESDAY),
            listOf(1, 2, 3, 4, 5, 6) to listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY),
            listOf(7) to listOf(Calendar.SUNDAY),
        )) {
            assertEquals("handed over, no receipt", false, phone.setAlarm("""{"at_ms":$soon,"hour":5,"minute":30,"days":$core}"""))
            val asked = shadowOf(context).nextStartedActivity
            assertEquals(AlarmClock.ACTION_SET_ALARM, asked.action)
            assertEquals(5 to 30, asked.getIntExtra(AlarmClock.EXTRA_HOUR, -1) to asked.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
            assertEquals("$core", clock, asked.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS))
        }
    }

    /** An alarm that rings once must not repeat. */
    /** The clock app takes no date and would ring tomorrow: none is asked for, and nothing is said to be set. */
    @Test fun aSingleAlarmForALaterDayIsNotHandedOver() {
        Clocks.install(context, Clocks.ONE)
        val next = ZonedDateTime.now().plusHours(2).withSecond(0).withNano(0)
        fun ask(at: ZonedDateTime) = phone.setAlarm(JSONObject().put("at_ms", at.toInstant().toEpochMilli()).put("hour", next.hour).put("minute", next.minute).toString())
        // the phone's next alarm is one at the same time of day: no confirmation for another day either
        Clocks.setNext(context, next.toInstant().toEpochMilli(), Clocks.ONE)
        for (days in listOf(1L, 7L, 30L)) {
            assertEquals("in $days days", null, ask(next.plusDays(days)))
            assertEquals("in $days days", null, shadowOf(context).nextStartedActivity)
        }
        assertEquals(true, ask(next))
        assertEquals(AlarmClock.ACTION_SET_ALARM, shadowOf(context).nextStartedActivity.action)
    }

    @Test fun aSingleAlarmReachesTheClockAppWithoutDays() {
        val at = ZonedDateTime.now().plusHours(2)
        phone.setAlarm("""{"at_ms":${at.toInstant().toEpochMilli()},"hour":${at.hour},"minute":${at.minute}}""")
        val asked = shadowOf(context).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, asked.action)
        assertFalse(asked.hasExtra(AlarmClock.EXTRA_DAYS))
    }
}
