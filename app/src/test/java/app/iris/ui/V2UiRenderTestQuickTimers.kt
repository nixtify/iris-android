package app.iris.ui

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.os.SystemClock
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.Phone
import app.iris.local.ReminderScheduler
import app.iris.ui.library.QuickMinutes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAlarmManager

/** The quick timers: one tap starts one, the bar at the bottom takes back exactly that one or says why there is none. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestQuickTimers {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val stage by lazy { MenuStage(compose, context) }
    @After fun clear() = stage.clear()

    private val timers get() = stage.store.all(EntryKind.TIMER)
    private fun chip(minutes: Int) = compose.onNodeWithTag("quick-timer-$minutes")
    private fun bar(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun alarms() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.map { it.triggerAtMs }
    private fun undo() = compose.onNodeWithText("Rückgängig").performClick()

    @Test fun aTapStartsATimerAndSaysSo() {
        stage.show(EntryKind.TIMER)
        val before = System.currentTimeMillis()
        chip(5).performClick()
        bar("Timer mit 5 Minuten gestartet")
        val timer = timers.single()
        assertEquals(300_000L, timer.durationMs)
        assertTrue(timer.pending && timer.dueAt!! - before in 299_000L..310_000L)
        compose.waitUntil(5_000) { stage.has("timer-${timer.id}") }
        stage.settle()
        compose.onNodeWithTag("timer-${timer.id}").assertIsDisplayed()
        // The message and the add button do not cover each other.
        assertTrue(compose.onNodeWithText("Rückgängig").getUnclippedBoundsInRoot().bottom.value <= stage.top("library-add"))
    }

    @Test fun everyLengthCanBeReachedAndSaysWhatItDoes() {
        stage.show(EntryKind.TIMER)
        QuickMinutes.forEach { minutes ->
            chip(minutes).performScrollTo().assertIsDisplayed().assertTouchHeightIsEqualTo(48.dp)
                .assertContentDescriptionEquals(if (minutes == 1) "Timer mit 1 Minute starten" else "Timer mit $minutes Minuten starten")
        }
    }

    @Test fun aDoubleTapStartsOneTimer() {
        stage.show(EntryKind.TIMER)
        chip(5).performClick(); chip(5).performClick()
        bar("gestartet")
        assertEquals(1, timers.size)
        // Another length is another wish, and so is the same one a moment later.
        chip(3).performClick()
        compose.waitUntil(5_000) { timers.size == 2 }
        SystemClock.sleep(1100)
        chip(3).performClick()
        compose.waitUntil(5_000) { timers.size == 3 }
        assertEquals(listOf(180_000L, 180_000L, 300_000L), timers.map { it.durationMs }.sorted())
    }

    @Test fun undoStopsExactlyTheTimerItSpeaksOf() {
        stage.show(EntryKind.TIMER)
        chip(10).performClick(); bar("Timer mit 10 Minuten gestartet")
        chip(3).performClick(); bar("Timer mit 3 Minuten gestartet")
        val short = timers.single { it.durationMs == 180_000L }
        assertTrue(alarms().any { it == short.dueAt })
        undo()
        compose.waitUntil(5_000) { timers.size == 1 }
        assertEquals(600_000L, timers.single().durationMs)
        assertTrue("Its alarm is gone too", alarms().none { it == short.dueAt })
    }

    /** What was done to it in the meantime does not matter, and one that is gone already stays gone. */
    @Test fun undoAlsoStopsAPausedTimerAndLeavesAStoppedOneAlone() {
        stage.show(EntryKind.TIMER)
        chip(10).performClick(); bar("gestartet")
        ReminderScheduler(context).pause(timers.single().id)
        undo()
        compose.waitUntil(5_000) { timers.isEmpty() }
        chip(3).performClick(); bar("Timer mit 3 Minuten gestartet")
        val other = LocalEntry(kind = EntryKind.TIMER, title = "Tee", dueAt = System.currentTimeMillis() + 60_000, durationMs = 60_000)
        stage.store.put(other)
        ReminderScheduler(context).done(timers.single { it.id != other.id }.id)
        undo(); stage.settle()
        assertEquals(listOf(other.id), timers.map { it.id })
    }

    @Test fun withoutNotificationsNothingStartsAndItSaysWhy() {
        stage.show(EntryKind.TIMER)
        Phone.allowNotifications(context, false)
        chip(5).performClick()
        bar("Der Timer wurde nicht gestellt. Iris darf keine Benachrichtigungen zeigen.")
        assertTrue(timers.isEmpty())
        assertTrue(compose.onAllNodesWithText("gestartet", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun withItsChannelSwitchedOffItSaysThat() {
        stage.show(EntryKind.TIMER)
        Phone.closeChannel(context, "iris-timer-alarm")
        chip(5).performClick()
        bar("Der Timer wurde nicht gestellt. Diese Art von Benachrichtigung ist für Iris ausgeschaltet.")
        assertTrue(timers.isEmpty())
    }

    @Test @Config(shadows = [FullOfAlarms::class]) fun anAlarmAndroidDoesNotTakeLeavesNoTimerBehind() {
        stage.show(EntryKind.TIMER)
        chip(5).performClick()
        bar("Der Timer wurde nicht gestellt. Android hat den Alarm nicht angenommen.")
        assertTrue(timers.isEmpty())
    }

    /** Android takes no more than 500 alarms from one app. */
    @Implements(AlarmManager::class) class FullOfAlarms : ShadowAlarmManager() {
        @Implementation override fun setExactAndAllowWhileIdle(type: Int, triggerAtMs: Long, operation: PendingIntent?): Unit =
            throw IllegalStateException("Maximum limit of concurrent alarms 500 reached")
    }
}
