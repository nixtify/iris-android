package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.AiConsent
import app.iris.agent.FakeModel
import app.iris.agent.TestKeystore
import app.iris.agent.Thinking
import app.iris.assistant.Assistant
import java.util.Locale
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VenicePrivacy

/** From the setting to the request: the assistant, the real core with its network, and a model at Venice that is a [FakeModel]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentThinkingTurnTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        TestKeystore.install(); model.connect(Mode.ONLY_AI)
        IrisCloudPreferences.setProvider(context, CloudProviderId.VENICE); AiConsent.give(context, CloudProviderId.VENICE)
        IrisCloudPreferences.setVeniceKey(context, "venice-example-key"); IrisCloudPreferences.setVeniceConsent(context, true)
        assistant = Assistant(context)
    }
    @After fun tearDown() {
        IrisCloudPreferences.clearVeniceKey(context); IrisCloudPreferences.setVeniceConsent(context, false)
        IrisCloudPreferences.forget(context, "thinking", "thinking-lost", "venice-model")
        model.disconnect()
    }

    private fun use(thinks: Boolean, vararg levels: String) = IrisCloudPreferences.setVeniceModel(context, VeniceModel("example-model", "Beispiel", VenicePrivacy.PRIVATE, thinks, levels.toList()))
    /** What the request for [text] said about thinking. */
    private fun thinking(text: String): JSONObject? { model.says("Alles klar."); assistant.say(text); return model.asked.last().optJSONObject("reasoning") }
    private val easy = "Taschenlampe an"
    private val hard = "Zeig mir den Stundenplan für die Woche und ob ich Hausaufgaben habe"

    @Test fun onAutomaticOnlyAHardRequestThinks() {
        use(thinks = true, "high", "low"); Thinking.choose(context, Thinking.AUTO)
        assertEquals("""{"enabled":false}""", thinking(easy).toString())
        assertEquals("""{"effort":"low"}""", thinking(hard).toString())
        // without levels the model is left to it
        use(thinks = true)
        assertEquals("""{"enabled":false}""", thinking(easy).toString())
        assertNull(thinking(hard))
    }

    @Test fun offIsOffAndALevelIsThatLevel() {
        use(thinks = true, "high", "low")
        assertEquals("as it comes", """{"enabled":false}""", thinking(hard).toString())
        Thinking.choose(context, "high")
        assertEquals("""{"effort":"high"}""", thinking(easy).toString())
        assertEquals("""{"effort":"high"}""", thinking(hard).toString())
    }

    @Test fun aModelThatCannotThinkIsToldNothing() {
        use(thinks = false)
        assertNull(thinking(easy)); assertNull(thinking(hard))
        assertEquals(false, model.asked.last().getJSONObject("venice_parameters").has("disable_thinking"))
    }

    /** It cannot come to this through the settings; if it does, the core says so and the page shows it. */
    @Test fun aLevelTheCoreRefusesIsShownAsLost() {
        use(thinks = true, "low"); IrisCloudPreferences.setThinking(context, "max", lost = "")
        assertEquals("""{"enabled":false}""", thinking(hard).toString())
        assertEquals("off" to "max", Thinking.chosen(context) to Thinking.lost(context))
    }
}
