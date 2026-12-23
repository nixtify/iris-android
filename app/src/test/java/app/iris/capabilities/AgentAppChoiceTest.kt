package app.iris.capabilities

import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.ui.say
import java.util.Locale
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** From the model's call through the real core to the capability and back; only the model is a [FakeModel]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentAppChoiceTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun begin() { Locale.setDefault(Locale.GERMAN); model.connect(); assistant = Assistant(context) }
    @After fun end() = model.disconnect()

    private fun opened(): String? = shadowOf(context).nextStartedActivity?.component?.packageName

    /** The core lets no dots, colons or brackets through in a name, and app names have them. What is offered must come back in one piece. */
    @Test fun everyChoiceOfferedToTheModelCanBeCalled() {
        val apps = mapOf("Reisen.example" to "example.travel.a", "Reisen: Bus & Bahn [Beta]" to "example.travel.b", "Reisen" to "example.travel.c", "REISEN" to "example.travel.d")
        apps.forEach { (label, pkg) -> context.install(label, pkg) }
        val found = app.iris.capabilities.app.InstalledApps(context).run { apps.keys.flatMap(::find) }.distinct()
        assertEquals(apps.values.toSet(), found.map { it.packageName }.toSet())
        for (app in found) {
            model.calls("app_open" to JSONObject().put("app", app.choice)); model.says("Ist offen.")
            val reply = assistant.say("Öffne bitte die Reise-App")
            assertEquals("${model.results()}", """{"ok":true,"app":${JSONObject.quote(app.label)}}""", model.results().last().toString())
            assertEquals(app.packageName, opened())
            assertEquals(ChatCard.OpenedApp(app.label, app.packageName, null), reply.card)
        }
    }

    @Test fun theModelAsksAndTheAnswerOpensTheApp() {
        context.install("Notizen Eins", "example.notes.one"); context.install("Notizen Zwei", "example.notes.two")
        model.calls("app_open" to JSONObject().put("app", "Notizen")); model.says("Notizen Eins oder Notizen Zwei?")
        assertEquals("Notizen Eins oder Notizen Zwei?", assistant.say("Öffne meine Notizen").text)
        val choices = model.results().last().getJSONArray("choices")
        assertNull(opened())
        model.calls("app_open" to JSONObject().put("app", choices.getString(1))); model.says("Ist offen.")
        assertEquals("Ist offen.", assistant.say("Die zweite").text)
        assertEquals("example.notes.two", opened())
    }
}
