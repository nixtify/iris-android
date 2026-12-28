package app.iris.agent

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings.Mode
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
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VenicePrivacy

/** What the core is told about the user's choice under "AI assistant". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)

    @Before fun setUp() { TestKeystore.install(); model.connect() }
    @After fun tearDown() {
        IrisCloudPreferences.clearApiKey(context); IrisCloudPreferences.clearVeniceKey(context); IrisCloudPreferences.setVeniceConsent(context, false)
        model.disconnect()
    }

    private fun mode(chosen: Mode): Mode { AiMode.choose(context, chosen); return AgentSettings.mode(context) }
    private fun sent(chosen: Mode): String { AiMode.choose(context, chosen); return AgentSettings.settings(context).getString("mode") }
    private fun use(provider: CloudProviderId) { IrisCloudPreferences.setProvider(context, provider); AiConsent.give(context, provider) }

    @Test fun theCoreIsToldTheChosenMode() {
        assertEquals("only_ai", sent(Mode.ONLY_AI))
        assertEquals("mostly_ai", sent(Mode.MOSTLY_AI))
        assertEquals("ai_first", sent(Mode.AI_FIRST))
        assertEquals("balanced", sent(Mode.BALANCED))
        assertEquals(listOf(Mode.ONLY_AI, Mode.MOSTLY_AI, Mode.AI_FIRST, Mode.BALANCED), AiMode.choices)
    }

    @Test fun beforeAnybodyChoosesItIsOnlyAi() {
        IrisCloudPreferences.forget(context, "ai-mode")
        assertEquals(Mode.ONLY_AI, AiMode.chosen(context))
        assertEquals("only_ai", AgentSettings.settings(context).getString("mode"))
    }

    /** Only the user knows what the model on their server can do. */
    @Test fun aServersModelWithoutToolsIsTreatedLikeAnyOther() {
        assertNull(AgentSettings.limit(context))
        IrisCloudPreferences.setCustomTools(context, false)
        assertEquals(NoModel.NO_TOOLS, AgentSettings.noModel(context))
        for (chosen in AiMode.choices) assertEquals(Mode.LOCAL, mode(chosen))
    }

    @Test fun withoutAYesToThisProviderEveryModeIsLocal() {
        AiConsent.withdraw(context)
        // the yes of an earlier version, and one to somebody else, are no yes to this provider
        context.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE).edit().putBoolean("or-consent", true).commit()
        AiConsent.give(context, CloudProviderId.VENICE)
        for (chosen in AiMode.choices) assertEquals(Mode.LOCAL, mode(chosen))
        assertEquals(NoModel.OFF, AgentSettings.noModel(context))
        assertEquals("local", AgentSettings.settings(context).getString("mode"))
        assertTrue(AgentSettings.settings(context).isNull("model"))
    }

    @Test fun theSwitchTurnsEveryModeLocal() {
        LumoPreferences.setEnabled(context, false)
        for (chosen in AiMode.choices) assertEquals(Mode.LOCAL, mode(chosen))
    }

    @Test fun aProviderWithoutKeyOrModelIsNotSetUp() {
        use(CloudProviderId.OPENROUTER)
        assertEquals(NoModel.SETUP, AgentSettings.noModel(context))
        IrisCloudPreferences.setApiKey(context, "openrouter-example-key")
        assertEquals(NoModel.SETUP, AgentSettings.noModel(context))
        IrisCloudPreferences.setModel(context, "example/model", tools = true)
        assertNull(AgentSettings.noModel(context))
        use(CloudProviderId.VENICE)
        IrisCloudPreferences.setVeniceModel(context, VeniceModel("example-model", "Beispiel", VenicePrivacy.PRIVATE))
        assertEquals(NoModel.SETUP, AgentSettings.noModel(context))
        IrisCloudPreferences.setVeniceKey(context, "venice-example-key"); IrisCloudPreferences.setVeniceConsent(context, true)
        assertNull(AgentSettings.noModel(context))
    }

    @Test fun modelsThatCannotCallToolsStayOutOfEveryTurn() {
        use(CloudProviderId.LUMO)
        assertEquals(NoModel.LUMO, AgentSettings.noModel(context))
        use(CloudProviderId.OPENROUTER)
        IrisCloudPreferences.setApiKey(context, "openrouter-example-key"); IrisCloudPreferences.setModel(context, "example/model", tools = false)
        assertEquals(NoModel.NO_TOOLS, AgentSettings.noModel(context))
        use(CloudProviderId.VENICE)
        IrisCloudPreferences.setVeniceKey(context, "venice-example-key"); IrisCloudPreferences.setVeniceConsent(context, true)
        IrisCloudPreferences.setVeniceModel(context, VeniceModel("e2ee-example-model", "Beispiel"))
        assertEquals(NoModel.E2EE, AgentSettings.noModel(context))
        for (reason in listOf(NoModel.LUMO, NoModel.NO_TOOLS, NoModel.E2EE)) assertTrue(reason.talksOnly)
        for (chosen in AiMode.choices) assertEquals(Mode.LOCAL, mode(chosen))
    }

    @Test fun theCoreIsToldTheOneModelAndNothingItNoLongerKnows() {
        IrisCloudPreferences.forget(context, "thinking")
        val settings = AgentSettings.settings(context)
        assertEquals("""{"mode":"ai_first","model":{"provider":{"kind":"custom","base_url":"https://llm.example.org/v1"},"model":"example-model"},"thinking":"off"}""",
            settings.toString().replace("\\/", "/"))
        assertEquals("""{"deny_data_collection":true,"max_tokens":0}""", AgentSettings.options(context).toString())
    }

    /** The core does not guess from a name what a model can do. */
    @Test fun whatTheCatalogSaysAboutThinkingGoesAlong() {
        use(CloudProviderId.VENICE)
        IrisCloudPreferences.setVeniceKey(context, "venice-example-key"); IrisCloudPreferences.setVeniceConsent(context, true)
        fun sent(model: VeniceModel): JSONObject { IrisCloudPreferences.setVeniceModel(context, model); return AgentSettings.settings(context).getJSONObject("model") }
        val levels = sent(VeniceModel("example-model", "Beispiel", VenicePrivacy.PRIVATE, reasoning = true, effortOptions = listOf("high", "low", "turbo")))
        assertEquals("""{"provider":{"kind":"venice"},"model":"example-model","thinks":true,"levels":["high","low"]}""", levels.toString())
        assertEquals("""{"provider":{"kind":"venice"},"model":"plain-model","thinks":false,"levels":[]}""", sent(VeniceModel("plain-model", "Beispiel", VenicePrivacy.PRIVATE)).toString())
    }

    /** New levels in the catalog are no new model: the conversation goes on. */
    @Test fun aConversationBelongsToTheModelNotToItsLevels() {
        val one = JSONObject("""{"model":{"provider":{"kind":"venice"},"model":"example-model","thinks":true,"levels":[]},"thinking":"off"}""")
        val same = JSONObject("""{"model":{"provider":{"kind":"venice"},"model":"example-model","thinks":true,"levels":["low"]},"thinking":"low"}""")
        val other = JSONObject("""{"model":{"provider":{"kind":"custom","base_url":"https://llm.example.org/v1"},"model":"example-model"},"thinking":"off"}""")
        assertEquals(AgentSettings.modelId(one), AgentSettings.modelId(same))
        assertFalse(AgentSettings.modelId(one) == AgentSettings.modelId(other))
        assertEquals("", AgentSettings.modelId(JSONObject("""{"mode":"local","model":null}""")))
    }

    @Test fun openRoutersDataSettingGoesAlongAndTheKeyDoesNot() {
        use(CloudProviderId.OPENROUTER)
        IrisCloudPreferences.setApiKey(context, "openrouter-example-key"); IrisCloudPreferences.setModel(context, "example/model", tools = true)
        assertEquals("open_router", AgentSettings.settings(context).getJSONObject("model").getJSONObject("provider").getString("kind"))
        IrisCloudPreferences.setDenyDataCollection(context, false)
        assertFalse(AgentSettings.options(context).getBoolean("deny_data_collection"))
        IrisCloudPreferences.setDenyDataCollection(context, true)
        assertTrue(AgentSettings.options(context).getBoolean("deny_data_collection"))
        assertFalse((AgentSettings.settings(context).toString() + AgentSettings.options(context)).contains("example-key"))
    }
}
