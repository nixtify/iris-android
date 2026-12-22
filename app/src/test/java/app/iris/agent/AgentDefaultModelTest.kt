package app.iris.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceClient
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VenicePrivacy

/** The model at Venice as long as the user picked none. The catalog is the test's; nothing leaves it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentDefaultModelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val default = VeniceModel(VeniceClient.DEFAULT_MODEL, "Beispiel", VenicePrivacy.PRIVATE, reasoning = true)
    private val other = VeniceModel("example-model", "Anderes Beispiel", VenicePrivacy.PRIVATE)
    private var asked = 0

    private fun forget() = IrisCloudPreferences.forget(context, "venice-model", "venice-default-listed")
    private fun lists(vararg models: VeniceModel) { DefaultModel.catalogForTests = { asked++; models.toList() } }
    private fun lookUp() = runBlocking { DefaultModel.lookUp(context) }

    @Before fun setUp() {
        TestKeystore.install(); forget()
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setProvider(context, CloudProviderId.VENICE); AiConsent.give(context, CloudProviderId.VENICE)
        IrisCloudPreferences.setVeniceKey(context, "venice-example-key"); IrisCloudPreferences.setVeniceConsent(context, true)
    }
    @After fun tearDown() {
        DefaultModel.resetForTests(); forget(); AiConsent.withdraw(context); LumoPreferences.setEnabled(context, false)
        IrisCloudPreferences.clearVeniceKey(context); IrisCloudPreferences.setVeniceConsent(context, false); IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
    }

    @Test fun itIsUsedWhenTheCatalogListsIt() {
        assertEquals("unknown until the catalog was read", NoModel.SETUP, AgentSettings.noModel(context))
        lists(other, default); lookUp()
        assertEquals("qwen-4-35b-a3b", IrisCloudPreferences.veniceModel(context))
        assertNull(AgentSettings.noModel(context))
        assertEquals("only_ai", AgentSettings.settings(context).getString("mode"))
        lookUp()
        assertEquals("known now", 1, asked)
    }

    @Test fun irisTakesNoOtherWhenItIsMissing() {
        lists(other); lookUp(); lookUp()
        assertEquals("", IrisCloudPreferences.veniceModel(context))
        assertEquals(NoModel.SETUP, AgentSettings.noModel(context))
        assertEquals("not with every request", 1, asked)
        // listed once and gone later is missing as well
        DefaultModel.learn(context, listOf(default)); DefaultModel.learn(context, listOf(other))
        assertEquals("", IrisCloudPreferences.veniceModel(context))
    }

    @Test fun theUsersOwnChoiceStays() {
        IrisCloudPreferences.setVeniceModel(context, other)
        lists(default); lookUp()
        DefaultModel.learn(context, listOf(default))
        assertEquals("example-model", IrisCloudPreferences.veniceModel(context))
        assertEquals(0, asked)
    }

    @Test fun veniceIsNotAskedWithoutAYesTheSwitchAndAKey() {
        lists(default)
        AiConsent.withdraw(context); lookUp()
        AiConsent.give(context, CloudProviderId.VENICE); LumoPreferences.setEnabled(context, false); lookUp()
        LumoPreferences.setEnabled(context, true); IrisCloudPreferences.clearVeniceKey(context); lookUp()
        assertEquals(0, asked)
        IrisCloudPreferences.setVeniceKey(context, "venice-example-key"); lookUp()
        assertEquals("what kept it from asking before does not count as asked", 1, asked)
    }
}
