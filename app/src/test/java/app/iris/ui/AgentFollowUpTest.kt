package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.weather.WeatherStore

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
        model.connect(2)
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

    @Test fun theOtherLevelsAskTheModelFirst() {
        assistant.say("Wie wird das Wetter morgen?")
        IrisCloudPreferences.setAiLevel(context, 3)
        model.says("Auch Regen.")
        assertEquals("Auch Regen.", assistant.say("Und übermorgen?").text)
    }
}
