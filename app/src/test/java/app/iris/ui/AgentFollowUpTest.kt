package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.AiMode
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.history.KeptHistory
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.weather.WeatherStore
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** "Und übermorgen?": in "Balanced" whoever answered last answers this too. The model never saw what the phone said. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentFollowUpTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        val zone = ZoneId.systemDefault(); val today = LocalDate.now()
        fun sunrise(day: LocalDate) = day.atTime(7, 0).atZone(zone).toEpochSecond()
        val days = JSONArray((1L..6L).map { JSONObject().put("sunRise", sunrise(today.plusDays(it))).put("minTemp", 274.15 + it).put("maxTemp", 280.15 + it).put("conditionCode", 501).put("precipProbability", 70) })
        WeatherStore.setEnabled(context, true)
        WeatherStore.prefs(context).edit().putString("payload", JSONArray().put(JSONObject().put("location", "Musterstadt").put("timestamp", System.currentTimeMillis() / 1000)
            .put("currentTemp", 278.15).put("currentConditionCode", 800).put("sunRise", sunrise(today)).put("todayMinTemp", 273.15).put("todayMaxTemp", 279.15).put("forecasts", days)).toString()).commit()
        model.connect(Mode.BALANCED)
        assistant = Assistant(context)
    }
    @After fun tearDown() { WeatherStore.prefs(context).edit().clear().commit(); model.disconnect() }

    private fun asked() = model.asked.size

    @Test fun aFollowUpToThePhonesAnswerStaysOnThePhone() {
        val tomorrow = assistant.say("Wie wird das Wetter morgen?")
        assertTrue(tomorrow.text, tomorrow.text.contains("8"))
        val after = assistant.say("Und übermorgen?")
        assertTrue(after.text + assistant.lastLogNote(), after.ok && after.text.contains("9"))
        assertEquals(after.text, assistant.say("Sag das nochmal").text)
        // done again, which may choose other words
        assertTrue(assistant.say("Nochmal").text.contains("9"))
        assertEquals(0, asked())
    }

    @Test fun aFollowUpToTheModelsAnswerGoesToTheModel() {
        assistant.say("Wie wird das Wetter morgen?")
        model.says("Paris."); model.says("Übermorgen auch.")
        assistant.say("Was ist die Hauptstadt von Frankreich?")
        assertEquals("Übermorgen auch.", assistant.say("Und übermorgen?").text)
        assertEquals(2, asked())
    }

    /** With nothing to point back to, the phone could only ask back; and a thank-you points at nothing. */
    @Test fun whatDoesNotPointBackGoesToTheModel() {
        model.says("Übermorgen ist Donnerstag."); model.says("Gern.")
        assertEquals("Übermorgen ist Donnerstag.", assistant.say("Und übermorgen?").text)
        assistant.say("Wie wird das Wetter morgen?")
        assertEquals("Gern.", assistant.say("Danke").text)
    }

    /** The model is told that the phone answered and with what it can look for itself, and nothing of what the phone found. */
    @Test fun inTheOtherModesTheModelLooksForItself() {
        for (mode in listOf(Mode.ONLY_AI, Mode.MOSTLY_AI, Mode.AI_FIRST)) {
            assistant = Assistant(context)
            // what an earlier round said would be told as well
            runBlocking { KeptHistory.of(context).deleteAll() }
            AiMode.choose(context, Mode.BALANCED)
            val tomorrow = assistant.say("Wie wird das Wetter morgen?")
            assertEquals("$mode", 0, asked())
            AiMode.choose(context, mode)
            model.says("Auch Regen.")
            assertEquals("$mode", "Auch Regen.", assistant.say("Und übermorgen?").text)
            val told = model.messages()
            assertTrue(told, told.contains("Wie wird das Wetter morgen?") && told.contains("Auf dem Handy beantwortet: weather.show."))
            assertFalse(told, told.contains("Musterstadt") || told.contains("Regen") || told.contains(tomorrow.text))
            assertFalse(told, Regex("\\d+ ?(°|Grad)").containsMatchIn(told.substringAfter("Auf dem Handy beantwortet")))
            model.asked.clear()
        }
    }
}
