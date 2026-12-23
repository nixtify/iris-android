package app.iris.local

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreBridge
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.closeChannel
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.loseAlarms
import app.iris.local.Phone.muteChannel
import app.iris.local.Phone.onAndroid
import app.iris.local.Phone.openChannel
import app.iris.local.Phone.receives
import app.iris.local.Phone.restrictBattery
import app.iris.local.Phone.shown
import app.iris.local.Phone.wait
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAlarmManager
import org.stypox.dicio.iris.classic.AlarmActions

/** Timers and reminders come, and come at their minute: which alarm is set, and that it is set again whenever Android drops it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RingPlanTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val scheduler = ReminderScheduler(context)
    private val zone = TimeZone.getDefault()
    private val soon = System.currentTimeMillis() + 600_000
    private val timer = LocalEntry(id = "t", kind = EntryKind.TIMER, title = "Timer", dueAt = soon, durationMs = 600_000)
    private val reminder = LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Beispiel", dueAt = soon)

    @Before fun setUp() { store.all().forEach { store.delete(it.id) }; allowNotifications(context); exactAlarms(true) }
    @After fun tearDown() { TimeZone.setDefault(zone); exactAlarms(true) }

    private fun planned(entry: LocalEntry): ShadowAlarmManager.ScheduledAlarm {
        store.put(entry)
        assertTrue(scheduler.schedule(entry))
        return alarms(context).single { it.triggerAtMs == entry.dueAt }
    }

    private fun exact(alarm: ShadowAlarmManager.ScheduledAlarm) = alarm.windowLengthMs == 0L && alarm.isAllowWhileIdle

    // --- which alarm ---

    @Test fun ringsAtTheMinuteAlsoWhileThePhoneSleeps() {
        for (entry in listOf(timer, reminder)) {
            val alarm = planned(entry)
            assertTrue("exact, and let through while the phone sleeps", exact(alarm))
            assertNull("not the phone's next alarm clock", alarm.alarmClockInfo)
            scheduler.cancel(entry)
        }
    }

    /** Android 13 and newer: held from installation on. Android 12: the setting. Never both on one device. */
    @Test fun theManifestAsksNobodyFromAndroid13On() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("""<uses-permission android:name="android.permission.USE_EXACT_ALARM" />"""))
        assertTrue(manifest.contains("""<uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" android:maxSdkVersion="32" />"""))
    }

    @Test fun withoutExactAlarmsOnAndroid12TheUserLearnsItMayBeLate() = onAndroid(31) {
        exactAlarms(false)
        val alarm = planned(reminder)
        assertFalse(exact(alarm))
        assertTrue("it still comes while the phone sleeps", alarm.isAllowWhileIdle)
        val access = RingAccess(context)
        assertFalse(access.onTime())
        val late = listOf(RingFinding(EntryKind.REMINDER, RingOutcome.LATE))
        assertEquals(RingObstacle.EXACT_ALARMS, access.obstacle(late))
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, access.settings(RingObstacle.EXACT_ALARMS, setOf(EntryKind.REMINDER)).action)
        exactAlarms(true)
        assertNull(access.obstacle(late))
    }

    /** Android may hold them back then, and Iris says so. As the alarm of a clock they would come, but hide the user's own from "when is my alarm". */
    @Test fun withRestrictedBatteryUseTheUsersNextAlarmStaysVisible() {
        restrictBattery(context)
        for (entry in listOf(timer, reminder)) {
            val alarm = planned(entry)
            assertTrue(exact(alarm)); assertNull(alarm.alarmClockInfo)
            assertFalse(AlarmActions(context).nextHidden)
            scheduler.cancel(entry)
        }
        val access = RingAccess(context)
        assertEquals(RingObstacle.BATTERY, access.obstacle(listOf(RingFinding(EntryKind.TIMER, RingOutcome.LATE))))
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, access.settings(RingObstacle.BATTERY, setOf(EntryKind.TIMER)).action)
    }

    /** Up to Android 11 an app may ring once in nine minutes while the phone sleeps: three timers would get in each other's way. */
    @Test fun timersRingLikeAClockUpToAndroid11() = onAndroid(30) {
        assertNotNull(planned(timer).alarmClockInfo)
        assertNull(planned(reminder.copy(dueAt = soon + 1)).alarmClockInfo)
    }

    @Test fun anOwnTimerIsNotTheUsersNextAlarm() = onAndroid(30) {
        val alarms = AlarmActions(context)
        planned(timer)
        assertNull(alarms.nextAlarm())
        assertTrue(alarms.nextHidden)
        assertFalse("nothing is claimed about the alarms after it", alarms.describeNext().ok)
        scheduler.cancel(timer)
        val clock = PendingIntent.getActivity(context, 0, Intent("example"), PendingIntent.FLAG_IMMUTABLE)
        shadowOf(clock).setCreatorPackage("com.example.clock")
        context.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(soon, clock), clock)
        assertEquals(soon, alarms.nextAlarm()?.toInstant()?.toEpochMilli())
        assertFalse(alarms.nextHidden)
    }

    @Test @Config(shadows = [RefusingAlarms::class])
    fun anAlarmAndroidDoesNotTakeIsNotReportedAsPlanned() {
        for (entry in listOf(timer, reminder)) {
            store.put(entry)
            assertFalse(scheduler.scheduleHeard(entry))
        }
        assertTrue(shown(context).isEmpty())
    }

    /** As Android does when an app has 500 alarms. */
    @Implements(AlarmManager::class)
    class RefusingAlarms : ShadowAlarmManager() {
        @Implementation override fun setExactAndAllowWhileIdle(type: Int, at: Long, operation: PendingIntent) = throw IllegalStateException("Maximum limit of concurrent alarms 500 reached")
    }

    // --- planned again ---

    @Test fun whateverDropsOrChangesAlarmsPlansThemAnew() {
        store.put(timer); store.put(reminder)
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED, NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED,
            NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED)) {
            loseAlarms(context)
            assertTrue(alarms(context).isEmpty())
            assertTrue(action, receives(context, action) { alarms(context).size == 2 })
            assertEquals(action, setOf(soon), alarms(context).map { it.triggerAtMs }.toSet())
        }
    }

    /** The update that brings exact alarms: what was planned inexactly before is exact after it. */
    @Test fun afterAnUpdateOldAlarmsBecomeExact() {
        exactAlarms(false)
        assertFalse(exact(planned(reminder)))
        exactAlarms(true)
        assertTrue(receives(context, Intent.ACTION_MY_PACKAGE_REPLACED) { alarms(context).singleOrNull()?.let(::exact) == true })
    }

    /** After "force stop" nothing rings until Iris runs again, by whichever way she is opened. */
    @Test fun theStartOfTheAppPlansWhatIsOpen() {
        planned(reminder); loseAlarms(context)
        ReminderScheduler.replanSoon(context)
        assertTrue(wait { alarms(context).size == 1 })
        assertTrue(File("src/main/java/com/anisync/android/IrisApplication.kt").readText().contains("ReminderScheduler.replanSoon(this)"))
    }

    @Test fun whatCameDueWhileThePhoneWasOffComesAtOnce() {
        store.put(reminder.copy(dueAt = System.currentTimeMillis() - 3_600_000))
        assertTrue(receives(context, Intent.ACTION_BOOT_COMPLETED) { alarms(context).size == 1 })
        assertTrue(alarms(context).single().triggerAtMs <= System.currentTimeMillis() + 1000)
    }

    /** "8 Uhr" is the moment that was eight o'clock where it was said; travelling does not move it. */
    @Test fun aReminderKeepsItsMomentInAnotherTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        val eight = ZonedDateTime.now(ZoneId.of("Europe/Berlin")).plusDays(1).withHour(8).withMinute(0).withSecond(0).withNano(0)
        val daily = LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Beispiel", dueAt = eight.toInstant().toEpochMilli(), repeat = "daily")
        planned(daily); loseAlarms(context)
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        assertTrue(receives(context, Intent.ACTION_TIMEZONE_CHANGED) { alarms(context).size == 1 })
        assertEquals(daily.dueAt, alarms(context).single().triggerAtMs)
        val next = store.get("r")!!.nextAfter(daily.dueAt!! + 1000)!!
        assertEquals(eight.plusDays(1).toInstant().toEpochMilli(), next.dueAt)
    }

    /** The clock was set back after the alarm was planned: it went off by the old time, so the entry waits for its moment. */
    @Test fun anAlarmThatIsTooEarlyIsPlannedAgain() {
        store.put(reminder)
        scheduler.deliver("r", soon)
        assertTrue(shown(context).isEmpty())
        assertEquals(soon, alarms(context).single().triggerAtMs)
        assertTrue(store.get("r")!!.pending)
    }

    // --- heard ---

    @Test fun whatWasBlockedComesOnceTheUserAllowsIt() {
        val due = reminder.copy(dueAt = System.currentTimeMillis() - 1000)
        store.put(due)
        allowNotifications(context, false)
        scheduler.deliver("r", due.dueAt!!)
        assertTrue("nothing is lost", shown(context).isEmpty() && store.get("r")!!.pending)
        allowNotifications(context)
        assertTrue(receives(context, NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED) { alarms(context).size == 1 })
        scheduler.deliver("r", due.dueAt)
        assertEquals(listOf("iris-reminders"), shown(context))
        assertFalse(store.get("r")!!.pending)
    }

    /** A timer that ended while Iris was blocked is over: it does not ring days later, when the user allows notifications again. */
    @Test fun aTimerThatEndedUnheardDoesNotRingLater() {
        store.put(timer); scheduler.schedule(timer)
        assertEquals("the countdown", listOf("iris-timer-running"), shown(context))
        closeChannel(context, "iris-timer-alarm")
        val ended = timer.copy(dueAt = System.currentTimeMillis() - 1000)
        store.put(ended)
        scheduler.deliver("t", ended.dueAt!!)
        assertTrue("nothing rang and no countdown stays", shown(context).isEmpty())
        assertNull(store.get("t"))
    }

    /** Allowed again is not yet on time: only when nothing at all is in the way any more may the card say so. */
    @Test fun allowedIsNotYetOnTime() {
        val access = RingAccess(context)
        val silent = listOf(RingFinding(EntryKind.REMINDER, RingOutcome.SILENT))
        restrictBattery(context)
        assertEquals(RingObstacle.BATTERY, access.obstacle(silent))
        assertNull("no setting helps when Android refused the alarm", access.obstacle(silent.map { it.copy(refused = true) }))
        restrictBattery(context, false)
        onAndroid(31) { exactAlarms(false); assertEquals(RingObstacle.EXACT_ALARMS, access.obstacle(silent)); exactAlarms(true) }
        assertNull(access.obstacle(silent))
        allowNotifications(context, false)
        assertEquals("what was only late is silent by now", RingObstacle.NOTIFICATIONS, access.obstacle(listOf(RingFinding(EntryKind.TIMER, RingOutcome.LATE))))
    }

    /** Muted is neither "will not ring" nor "on time". */
    @Test fun aMutedChannelIsAnObstacleOfItsOwn() {
        val access = RingAccess(context)
        val both = setOf(EntryKind.TIMER, EntryKind.REMINDER)
        val silent = both.map { RingFinding(it, RingOutcome.SILENT) }
        val late = both.map { RingFinding(it, RingOutcome.LATE) }
        for (id in listOf("iris-timer-alarm", "iris-reminders")) openChannel(context, id)
        assertNull(access.obstacle(silent))
        muteChannel(context, "iris-timer-alarm")
        assertTrue("it is not switched off", access.notificationsAllowed(EntryKind.TIMER) && access.soundless(EntryKind.TIMER) && !access.soundless(EntryKind.REMINDER))
        assertEquals(RingObstacle.SOUND, access.obstacle(silent))
        assertEquals("also here nothing is on time", RingObstacle.SOUND, access.obstacle(late))
        assertNull(access.obstacle(silent.filter { it.kind == EntryKind.REMINDER }))
        val page = access.settings(RingObstacle.SOUND, both)
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS to "iris-timer-alarm", page.action to page.getStringExtra(Settings.EXTRA_CHANNEL_ID))
        restrictBattery(context)
        assertEquals(RingObstacle.SOUND to RingObstacle.BATTERY, access.obstacle(silent) to access.obstacle(late))
        closeChannel(context, "iris-reminders")
        assertEquals(RingObstacle.CHANNEL, access.obstacle(silent))
    }

    /** What happens after a restart is documented from Android 13 on; before that Iris does not claim it. */
    @Test fun theBatteryTextClaimsOnlyWhatIsCertain() {
        fun text(api: Int) = onAndroid(api) { context.getString(RingAccess(context).batteryReason()) }
        assertTrue(text(33).contains("restart"))
        assertFalse(text(32).contains("restart"))
        assertTrue(text(32).contains("until you open Iris"))
    }

    @Test fun theWayToTheSettingIsTheShortestOne() {
        val access = RingAccess(context)
        val both = setOf(EntryKind.TIMER, EntryKind.REMINDER)
        val silent = both.map { RingFinding(it, RingOutcome.SILENT) }
        assertNull(access.obstacle(silent))
        closeChannel(context, "iris-timer-alarm")
        assertEquals(RingObstacle.CHANNEL, access.obstacle(silent))
        val page = access.settings(RingObstacle.CHANNEL, both)
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS to "iris-timer-alarm", page.action to page.getStringExtra(Settings.EXTRA_CHANNEL_ID))
        closeChannel(context, "iris-reminders")
        assertEquals("both are off: the page that lists them", Settings.ACTION_APP_NOTIFICATION_SETTINGS, access.settings(RingObstacle.CHANNEL, both).action)
        allowNotifications(context, false)
        assertEquals(RingObstacle.NOTIFICATIONS, access.obstacle(silent))
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, access.settings(RingObstacle.NOTIFICATIONS, both).action)
    }

    /**
     * A sentence the core works on holds the core and then writes to the store; a reminder that rings writes to the store and tells the
     * core. If each held its part while waiting for the other, nothing would ring or answer any more until the app is started again.
     */
    @Test fun aReminderThatRingsKeepsTheStoreFreeWhileTheCoreIsBusy() {
        val due = reminder.copy(dueAt = System.currentTimeMillis() - 1000)
        store.put(due)
        fun aside(work: () -> Unit) = Thread(work).apply { isDaemon = true; start() }
        val coreBusy = CountDownLatch(1); val sentenceDone = CountDownLatch(1); val stored = CountDownLatch(1)
        val sentence = aside { synchronized(CoreBridge) { coreBusy.countDown(); sentenceDone.await(20, TimeUnit.SECONDS) } }
        coreBusy.await()
        val ring = aside { scheduler.deliver("r", due.dueAt!!) }
        val seen = wait { shown(context) == listOf("iris-reminders") }
        // what the sentence would write now, from a thread of its own: were it kept waiting, the test could still end
        aside { store.put(timer); stored.countDown() }
        val free = stored.await(3, TimeUnit.SECONDS)
        sentenceDone.countDown()
        sentence.join(5000); ring.join(5000)
        assertTrue("on screen without waiting for the core", seen)
        assertTrue("the store was held while waiting for the core", free)
        assertFalse(store.get("r")!!.pending)
    }

    /** The entries move to a new phone, and its time zone data can be older. One reminder it cannot place must not silence all others. */
    @Test fun anUnknownTimeZoneStopsNothingElse() {
        val past = System.currentTimeMillis() - 1000
        val daily = reminder.copy(dueAt = past, repeat = "daily", zone = "Beispiel/Unbekannt")
        store.put(daily)
        val timer = scheduler.startTimer(600, "Nudeln")
        scheduler.replan()
        assertEquals(setOf("r", timer.id), alarms(context).map { Phone.idOf(it) }.toSet())
        assertEquals(setOf("r", timer.id), RingPlan(context).read().map { it.id }.toSet())
        scheduler.deliver("r", past)
        assertTrue("iris-reminders" in shown(context))
        val next = store.get("r")!!
        assertTrue("it rings once and goes on by the clock of this phone", next.pending && next.dueAt!! > System.currentTimeMillis())
        assertEquals("the zone is kept, the phone may know it one day", "Beispiel/Unbekannt", next.zone)
        assertEquals("the core hands it back without its time of day", past, CoreBridge.entryOf(CoreBridge.json(daily)).dueAt)
        assertNotNull("a time that cannot be read is no reason either", daily.copy(atTime = "25:99").nextAfter(past))
    }

    /** All that rings shares one thread. It must not wait for a sentence that is on the network. */
    @Test fun theNextTimerRingsWhileTheCoreIsBusy() {
        val past = System.currentTimeMillis() - 1000
        store.put(reminder.copy(dueAt = past)); store.put(timer.copy(dueAt = past))
        val coreBusy = CountDownLatch(1); val sentenceDone = CountDownLatch(1)
        val sentence = Thread { synchronized(CoreBridge) { coreBusy.countDown(); sentenceDone.await(20, TimeUnit.SECONDS) } }.apply { isDaemon = true; start() }
        coreBusy.await()
        ReminderScheduler.inBackground(context) { deliver("r", past) }
        ReminderScheduler.inBackground(context) { deliver("t", past) }
        val both = wait { shown(context).toSet() == setOf("iris-reminders", "iris-timer-alarm") }
        sentenceDone.countDown(); sentence.join(5000)
        assertTrue(both)
    }
}
