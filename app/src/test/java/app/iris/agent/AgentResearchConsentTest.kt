package app.iris.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.capabilities.HiltTestApp
import kotlinx.coroutines.runBlocking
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
import org.stypox.dicio.iris.lumo.LumoSession
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudException
import org.stypox.dicio.iris.provider.CloudFailure
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** The research AI is another receiver than the assistant AI: a question goes there only when the user agreed to that one too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentResearchConsentTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)

    /** OpenRouter is the assistant, with the user's yes; the user's own server is the research AI, without one. */
    @Before fun setUp() {
        TestKeystore.install()
        model.connect(); AiConsent.withdraw(context)
        IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER); AiConsent.give(context, CloudProviderId.OPENROUTER)
        IrisCloudPreferences.setResearch(context, CloudProviderId.CUSTOM, "")
    }

    @After fun tearDown() { IrisCloudPreferences.setResearch(context, null, ""); model.disconnect() }

    private fun research(): String = runBlocking { CloudBrain.research(context, "Wie hoch ist der höchste Berg der Erde?", "de") }

    private fun refused() {
        val failure = runCatching(::research).exceptionOrNull()
        assertEquals(CloudFailure.SETUP, (failure as? CloudException)?.failure)
        val actions = HostActions(context).apply { turn = HostTurn(context, "de") }
        assertFalse(JSONObject(actions.call("research.ask", """{"question":"Wie tief ist der tiefste See?"}""")).getBoolean("ok"))
        assertTrue(model.asked.toString(), model.asked.isEmpty())
    }

    @Test fun theAssistantsYesDoesNotCoverIt() = refused()

    @Test fun withItsOwnYesItGetsTheBareQuestion() {
        AiConsent.give(context, CloudProviderId.CUSTOM, AiConsent.Use.RESEARCH)
        model.saysAtOnce("8.849 Meter.")
        assertEquals("8.849 Meter.", research())
        assertFalse("the yes covers questions only, not the conversation", AiConsent.given(context, CloudProviderId.CUSTOM))
        // the server moved: a yes names an address
        IrisCloudPreferences.setCustom(context, "https://other.example.org/v1", "example-model", null)
        model.asked.clear(); refused()
    }

    /** Without the assistant's yes the settings show the online AI as off, so nothing is sent at all. */
    @Test fun itsYesAloneIsNotEnough() {
        AiConsent.withdraw(context); AiConsent.give(context, CloudProviderId.CUSTOM, AiConsent.Use.RESEARCH)
        refused()
    }

    @Test fun theQuestionAboutTheAssistantNamesTheResearchAiToo() {
        AiConsent.withdraw(context); AiConsent.giveWithResearch(context, CloudProviderId.OPENROUTER)
        assertTrue(AiConsent.givenForResearch(context, CloudProviderId.CUSTOM))
        // one chosen later was not named
        assertFalse(AiConsent.givenForResearch(context, CloudProviderId.VENICE))
    }

    /** Lumo is a page of its own, which checks for itself. */
    @Test fun lumoNeedsItToo() {
        IrisCloudPreferences.setResearch(context, CloudProviderId.LUMO, "")
        assertFalse(LumoSession.allowed(context))
        assertEquals(CloudFailure.SETUP, (runCatching(::research).exceptionOrNull() as? CloudException)?.failure)
        AiConsent.give(context, CloudProviderId.LUMO, AiConsent.Use.RESEARCH)
        assertTrue(LumoSession.allowed(context))
        // as the assistant it would get the conversation, which this yes does not cover
        IrisCloudPreferences.setProvider(context, CloudProviderId.LUMO)
        assertFalse(LumoSession.allowed(context))
    }
}
