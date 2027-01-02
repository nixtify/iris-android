package app.iris.usage

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import app.iris.agent.DefaultModel
import app.iris.agent.TestKeystore
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

/** Prices and token counts of Venice, which the core does not hand on for requests without its agent. Venice is played by an interceptor. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UsageVeniceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val source = Source(Use.TIDYING, CloudProviderId.VENICE, "example-model")
    private val model = VeniceModel("example-model", "Beispiel", VenicePrivacy.PRIVATE)
    @Volatile private var answer = ""
    private var catalogs = 0

    @Before fun setUp() {
        TestKeystore.install()
        VeniceClient.clientForTests = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("").body(answer.toResponseBody()).build()
        }.build()
        LumoPreferences.setEnabled(context, true); IrisCloudPreferences.setProvider(context, CloudProviderId.VENICE)
        IrisCloudPreferences.setVeniceKey(context, "example-key"); IrisCloudPreferences.setVeniceConsent(context, true); IrisCloudPreferences.setVeniceModel(context, model)
        AiConsent.giveWithResearch(context, CloudProviderId.VENICE)
        runBlocking { UsageMeter.settled(); UsageMeter.clear(context) }; ModelPrices.resetForTests(context)
    }
    @After fun tearDown() {
        VeniceClient.clientForTests = null; DefaultModel.resetForTests(); AiConsent.withdraw(context)
        LumoPreferences.setEnabled(context, false); IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        IrisCloudPreferences.forget(context, "venice-model", "venice-default-listed", "venice-key", "venice-consent")
    }

    private fun catalog(list: () -> List<VeniceModel>) { DefaultModel.catalogForTests = { catalogs++; list() } }
    private fun tidy(cost: String = ""): Sums {
        answer = """{"choices":[{"message":{"role":"assistant","content":"Gut."},"finish_reason":"stop"}],"usage":{"prompt_tokens":1000000,"completion_tokens":100000}$cost}"""
        runBlocking { CloudBrain.completeText(context, "Ordne die Liste.", "Milch, Brot"); UsageMeter.settled() }
        return UsageMeter.overview(context).today.lines.single { it.first == source }.second
    }

    @Test fun thePriceVeniceNamesCounts() {
        catalog { error("not needed") }
        assertEquals(Sums(1, 1_000_000, 100_000, named = 0.5), tidy(""","cost":{"usd":0.5,"diem":0}"""))
        assertEquals(0, catalogs)
    }

    @Test fun withoutOneTheCatalogIsReadOnceADay() {
        catalog { listOf(model.copy(price = ModelPrice(0.5, 5.0))) }
        // a million tokens at 0.50 dollars and a tenth of a million at 5 dollars
        assertEquals(Sums(1, 1_000_000, 100_000, listed = 1.0), tidy())
        assertEquals(2.0, tidy().listed, 1e-9)
        assertEquals(1, catalogs)
        ModelPrices.learn(context, CloudProviderId.VENICE, "example-model", ModelPrice(1.0, 10.0), now = System.currentTimeMillis() - 25 * 60 * 60_000L)
        assertEquals("the price known before counts while the catalog is left alone", 4.0, tidy().listed, 1e-9)
    }

    @Test fun withoutACatalogTheCostIsUnknown() {
        catalog { throw IOException("no route") }
        assertEquals(Sums(1, 1_000_000, 100_000, noCost = 1), tidy())
    }

    @Test fun theCatalogsPrices() {
        val catalog = """{"data":[
            {"id":"one","model_spec":{"pricing":{"input":{"usd":0.04,"diem":0.04},"output":{"usd":0.3,"diem":0.3}}}},
            {"id":"two","model_spec":{"pricing":{"input":{"usd":10},"cache_input":{"usd":1},"output":{"usd":50},"extended":{"input":{"usd":20}}}}},
            {"id":"half","model_spec":{"pricing":{"input":{"usd":1}}}},{"id":"none","model_spec":{}}]}"""
        assertEquals(mapOf("one" to ModelPrice(0.04, 0.3), "two" to ModelPrice(10.0, 50.0, 1.0)), VeniceClient.prices(catalog.toByteArray()))
        assertTrue(VeniceClient.prices(null).isEmpty() && VeniceClient.prices("<html>".toByteArray()).isEmpty())
    }
}
