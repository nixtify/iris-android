package app.iris.ui

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings
import app.iris.agent.AiConsent
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.skills.localized
import com.anisync.android.R
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceModel

/** Lumo and other models without tools take no turn: the phone answers as before, and the user is told why, once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentTalkOnlyTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); model.connect(level = 4); assistant = Assistant(context) }
    @After fun tearDown() = model.disconnect()

    private fun use(provider: CloudProviderId) { IrisCloudPreferences.setProvider(context, provider); AiConsent.give(context, provider) }

    private fun saysOnce(hint: Int) {
        assertEquals(AgentSettings.Mode.LOCAL, AgentSettings.mode(context))
        val text = context.localized(Locale.GERMAN).getString(hint)
        val first = assistant.say("Stell einen Timer auf 5 Minuten")
        assertTrue(first.text, first.text.endsWith(text))
        assertFalse("the hint is for reading", first.spoken.orEmpty().contains(text))
        assertTrue(assistant.lastLogNote(), assistant.lastLogNote().contains("rust core"))
        assertFalse(assistant.say("Stell einen Timer auf 6 Minuten").text.contains(text))
        assertTrue(model.asked.isEmpty())
    }

    @Test fun lumo() { use(CloudProviderId.LUMO); saysOnce(R.string.agent_hint_lumo) }

    @Test fun anEncryptedVeniceModel() {
        use(CloudProviderId.VENICE); IrisCloudPreferences.setVeniceModel(context, VeniceModel("e2ee-example-model", "Beispiel"))
        saysOnce(R.string.agent_hint_e2ee)
    }

    @Test fun aModelWithoutTools() {
        use(CloudProviderId.OPENROUTER); IrisCloudPreferences.setModel(context, "example/model", tools = false)
        saysOnce(R.string.agent_hint_no_tools)
    }

    @Test fun whoAgreedInAnEarlierVersionLearnsWhyTheAiIsQuiet() {
        AiConsent.withdraw(context)
        context.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE).edit().remove("consent-providers").putBoolean("or-consent", true).commit()
        saysOnce(R.string.agent_hint_renewal)
    }

    @Test fun aModelThatCanActNeedsNoHint() {
        model.says("Läuft.")
        assertEquals("Läuft.", assistant.say("Stell einen Timer auf 5 Minuten und setz Milch auf die Liste").text)
    }
}
