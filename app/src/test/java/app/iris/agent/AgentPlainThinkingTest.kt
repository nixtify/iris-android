package app.iris.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.util.Collections
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceClient
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VenicePrivacy

/** What Venice is told about thinking in a request outside a conversation: tidying up entries, and research. Venice is played by an interceptor. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentPlainThinkingTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = VeniceModel("levels-model", "Beispiel", VenicePrivacy.PRIVATE, true, listOf("none", "low", "medium", "high"))
    private val sent = Collections.synchronizedList(mutableListOf<JSONObject>())

    /** The model has levels, and as a research model of its own it would think at "medium". */
    @Before fun setUp() {
        TestKeystore.install()
        VeniceClient.clientForTests = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            sent += JSONObject(Buffer().also { chain.request().body!!.writeTo(it) }.readUtf8())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("")
                .body("""{"choices":[{"message":{"role":"assistant","content":"Gut."},"finish_reason":"stop"}]}""".toResponseBody()).build()
        }).build()
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setProvider(context, CloudProviderId.VENICE)
        IrisCloudPreferences.setVeniceKey(context, "example-key"); IrisCloudPreferences.setVeniceConsent(context, true)
        IrisCloudPreferences.setVeniceModel(context, model)
        IrisCloudPreferences.setResearchReasoning(context, model.id, "medium")
        IrisCloudPreferences.setResearch(context, CloudProviderId.VENICE, "")
        AiConsent.giveWithResearch(context, CloudProviderId.VENICE)
    }

    @After fun tearDown() {
        VeniceClient.clientForTests = null
        IrisCloudPreferences.setResearch(context, null, ""); AiConsent.withdraw(context)
        LumoPreferences.setEnabled(context, false); IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        IrisCloudPreferences.forget(context, "thinking", "thinking-lost", "venice-model", "venice-default-listed", "venice-key", "venice-consent", "venice-reasoning-${model.id}")
    }

    /** What the one request of [ask] said: a level, "off", or null when it left that to the model. */
    private fun told(ask: suspend () -> String): String? {
        sent.clear(); assertEquals("Gut.", runBlocking { ask() })
        return sent.single().optJSONObject("reasoning")?.let { if (it.optBoolean("enabled", true)) it.getString("effort") else "off" }
    }
    private fun tidying() = told { CloudBrain.completeText(context, "Ordne die Liste.", "Milch, Brot") }
    private fun research() = told { CloudBrain.research(context, "Wie hoch ist der höchste Berg der Erde?", "de") }

    @Test fun onAutomaticOnlyResearchIsWorthThinkingAbout() {
        Thinking.choose(context, "auto")
        assertEquals("off" to "low", tidying() to research())
    }

    @Test fun theAssistantsSettingCountsForItsModel() {
        Thinking.choose(context, "high"); assertEquals("high" to "high", tidying() to research())
        Thinking.choose(context, "off"); assertEquals("off" to "off", tidying() to research())
    }

    @Test fun aResearchModelOfItsOwnFollowsItsOwn() {
        Thinking.choose(context, "high"); IrisCloudPreferences.setResearch(context, CloudProviderId.VENICE, model.id)
        assertEquals("high" to "medium", tidying() to research())
    }
}
