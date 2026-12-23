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
    private fun JSONObject.model(tier: String) = getJSONObject("models").getJSONObject(tier)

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
        assertEquals(0, AgentSettings.settings(context).getJSONObject("models").length())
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

    @Test fun theOneModelIsUsedForEveryDifficulty() {
        val settings = AgentSettings.settings(context)
        assertEquals("auto", settings.getString("tier"))
        assertFalse(settings.getBoolean("private_only"))
        for (tier in listOf("blitz", "standard", "max")) {
            assertEquals("example-model", settings.model(tier).getString("model"))
            assertEquals("custom", settings.model(tier).getJSONObject("provider").getString("kind"))
            assertEquals("https://llm.example.org/v1", settings.model(tier).getJSONObject("provider").getString("base_url"))
        }
        assertFalse(settings.toString(), settings.getJSONObject("models").has("private"))
    }

    @Test fun openRoutersDataSettingGoesAlongAndTheKeyDoesNot() {
        use(CloudProviderId.OPENROUTER)
        IrisCloudPreferences.setApiKey(context, "openrouter-example-key"); IrisCloudPreferences.setModel(context, "example/model", tools = true)
        assertEquals("open_router", AgentSettings.settings(context).model("standard").getJSONObject("provider").getString("kind"))
        IrisCloudPreferences.setDenyDataCollection(context, false)
        assertFalse(AgentSettings.options(context).getBoolean("deny_data_collection"))
        IrisCloudPreferences.setDenyDataCollection(context, true)
        assertTrue(AgentSettings.options(context).getBoolean("deny_data_collection"))
        assertFalse((AgentSettings.settings(context).toString() + AgentSettings.options(context)).contains("example-key"))
    }
}
