package app.iris.ui

import android.app.Application
import android.content.Intent
import android.media.AudioAttributes.USAGE_ALARM
import android.provider.AlarmClock
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentTexts
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.local.Clocks
import app.iris.local.Phone.exactAlarms
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Switching an alarm off, from the sentence to the clock app: a yes never takes an alarm the question was not about. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentAlarmTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant
    private val tomorrow = LocalDate.now().plusDays(1)

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
        exactAlarms(true)
        Clocks.install(context, Clocks.ONE)
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() = model.disconnect()

    private fun millis(date: LocalDate, hour: Int) = date.atTime(LocalTime.of(hour, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    /** What was sent to a clock app; null when nothing was. */
    private fun sent(): Intent? = shadowOf(context).nextStartedActivity
    private fun asks(time: String? = null): String {
        model.calls("alarm_dismiss" to JSONObject().apply { time?.let { put("time", it) } })
        return assistant.say("Mach den Wecker aus").text
    }
    private fun yes() { model.says("Gut."); assistant.say("Ja") }

    @Test fun theNextAlarmGoesOffAfterAYes() {
        Clocks.setNext(context, millis(tomorrow, 7), Clocks.ONE)
        assertEquals("Soll ich den nächsten Wecker morgen um 07:00 ausschalten?", asks())
        assertNull("nothing happens before the yes", sent())
        yes()
        val request = sent()!!
        assertEquals(AlarmClock.ACTION_DISMISS_ALARM to Clocks.ONE, request.action to request.`package`)
        assertEquals(AlarmClock.ALARM_SEARCH_MODE_NEXT, request.getStringExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE))
        assertTrue(model.results().single().getBoolean("ok"))
    }

    /** Switched off by hand before the yes: the phone names the next day's alarm, and that one was not meant. */
    @Test fun theOneAfterItStaysOn() {
        Clocks.setNext(context, millis(tomorrow, 7), Clocks.ONE)
        asks()
        Clocks.setNext(context, millis(tomorrow.plusDays(1), 7), Clocks.ONE)
        yes()
        assertNull(sent())
        assertEquals("not_found", model.results().single().getString("error"))
    }

    @Test fun theRingingAlarmGoesOffWhileItRings() {
        Clocks.setNext(context, millis(tomorrow, 7), Clocks.ONE); Clocks.sound(context, USAGE_ALARM)
        assertEquals("Soll ich den Wecker ausschalten? Falls gerade etwas anderes klingelt, trifft es den nächsten: morgen um 07:00.", asks())
        yes()
        assertEquals(AlarmClock.ACTION_DISMISS_ALARM, sent()?.action)
    }

    @Test fun onceItIsSilentTheNextOneStaysOn() {
        Clocks.setNext(context, millis(tomorrow, 7), Clocks.ONE); Clocks.sound(context, USAGE_ALARM)
        asks()
        Clocks.sound(context)
        yes()
        assertNull(sent())
        assertTrue(model.results().single().getBoolean("ringing_stopped"))
    }

    /** The clock app would switch off its own next alarm instead. Nobody is asked, and the model learns why. */
    @Test fun anotherAppsAlarmIsNotSwitchedOff() {
        Clocks.setNext(context, millis(tomorrow, 6), "com.example.sleep")
        model.calls("alarm_dismiss" to JSONObject())
        model.says("Der gehört einer anderen App.")
        assertEquals("Der gehört einer anderen App.", assistant.say("Mach den Wecker aus").text)
        assertFalse(assistant.awaitingAnswer)
        assertNull(sent())
        assertTrue(model.results().single().getBoolean("other_app"))
    }

    @Test fun aNamedTimeGoesToTheSameClockApp() {
        Clocks.install(context, Clocks.TWO); Clocks.choose(context, Clocks.TWO)
        Clocks.setNext(context, millis(tomorrow, 7), Clocks.TWO)
        assertEquals("Soll ich den Wecker morgen um 07:00 ausschalten?", asks("07:00"))
        yes()
        val request = sent()!!
        assertEquals(Clocks.TWO to 7, request.`package` to request.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
    }

    /** Set, repeated and shown by the app that also switches off, or the alarm would be out of reach afterwards. */
    @Test fun everyRequestGoesToTheSameClockApp() {
        Clocks.install(context, Clocks.TWO); Clocks.choose(context, Clocks.TWO)
        for ((tool, args) in listOf(
            "alarm_set" to JSONObject().put("time", "07:00"),
            "alarm_set" to JSONObject().put("time", "07:00").put("repeat", "weekdays"),
            "alarm_show" to JSONObject(),
        )) {
            model.calls(tool to args); model.says("Gut.")
            assistant.say("Stell den Wecker")
            assertEquals("$tool $args", Clocks.TWO, sent()?.`package`)
        }
    }

    // --- the words ---

    private fun question(lang: String, vararg values: Pair<String, Any>) = AgentTexts(context, lang).question("alarm.dismiss", JSONObject(mapOf(*values)))

    @Test fun theQuestionNamesTheDayUnlessItIsToday() {
        val today = LocalDate.now()
        assertEquals("Soll ich den nächsten Wecker um 07:00 ausschalten?", question("de", "at" to "${today}T07:00"))
        assertEquals("Soll ich den nächsten Wecker morgen um 07:00 ausschalten?", question("de", "at" to "${tomorrow}T07:00"))
        val later = today.plusDays(3)
        val weekday = later.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.GERMAN)
        assertEquals("Soll ich den nächsten Wecker am $weekday um 07:00 ausschalten?", question("de", "at" to "${later}T07:00"))
        val farther = question("de", "at" to "${today.plusDays(7)}T07:00")
        assertTrue("in a week the weekday alone would be today's: $farther", farther.contains("${today.plusDays(7).dayOfMonth}. ") && farther.endsWith(" um 07:00 ausschalten?"))
        assertEquals("Soll ich den Wecker um 07:00 ausschalten?", question("de", "time" to "07:00"))
        assertEquals("Soll ich den Wecker morgen um 07:00 ausschalten?", question("de", "time" to "07:00", "at" to "${tomorrow}T07:00"))
        assertEquals("Shall I switch off the next alarm tomorrow at 07:00?", question("en", "at" to "${tomorrow}T07:00"))
    }

    @Test fun whileSomethingRingsTheQuestionSaysWhatElseItCouldHit() {
        val ringing = "ringing" to true
        assertEquals("Soll ich den Wecker ausschalten?", question("de", ringing))
        val unknown = "Soll ich den Wecker ausschalten? Falls gerade etwas anderes klingelt, trifft es den nächsten in deiner Uhr-App. Wann der klingelt, weiß ich nicht."
        assertEquals(unknown, question("de", ringing, "other_app" to true))
        assertEquals(unknown, question("de", ringing, "app_unknown" to true))
        assertEquals(unknown, question("de", ringing, "hidden_by_timer" to true))
        assertEquals("Soll ich den Wecker um 07:00 ausschalten? Falls gerade etwas anderes klingelt, trifft es den nächsten: morgen um 07:00.",
            question("de", ringing, "time" to "07:00", "next" to "${tomorrow}T07:00"))
        assertEquals("Soll ich den Wecker um 07:00 ausschalten? Falls gerade etwas anderes klingelt, trifft es den nächsten um diese Uhrzeit.", question("de", ringing, "time" to "07:00"))
        assertEquals("Shall I switch off the alarm? If something else is ringing right now, it hits the next one: tomorrow at 07:00.", question("en", ringing, "next" to "${tomorrow}T07:00"))
    }
}
