package app.iris.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.CloudProviderId.CUSTOM
import org.stypox.dicio.iris.provider.CloudProviderId.LUMO
import org.stypox.dicio.iris.provider.CloudProviderId.OPENROUTER
import org.stypox.dicio.iris.provider.CloudProviderId.VENICE
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** What each provider is asked about a key, how its answers are read, and that nobody is asked before the user agreed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentKeyCheckTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val key = "example-0key0-4711-not-real"
    private val asked = mutableListOf<Request>()
    /** Status and body; null: there is no internet. */
    private var answer: Pair<Int, String>? = null

    @Before fun setUp() {
        TestKeystore.install()
        KeyCheck.clientForTests = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            asked += chain.request()
            val (code, body) = answer ?: throw IOException("no route")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("").body(body.toResponseBody()).build()
        }).build()
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setVeniceKey(context, key)
        IrisCloudPreferences.setApiKey(context, key)
        IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", key)
        listOf(VENICE, OPENROUTER, CUSTOM, LUMO).forEach { AiConsent.give(context, it) }
    }

    @After fun tearDown() {
        KeyCheck.clientForTests = null
        LumoPreferences.setEnabled(context, false); AiConsent.withdraw(context)
        IrisCloudPreferences.forget(context, "or-key", "venice-key", "custom-key", "custom-url", "custom-model")
    }

    private fun ask(provider: CloudProviderId): KeyState? = KeyCheck.question(context, provider)?.let { runBlocking { KeyCheck.run(it) } }
    private fun check(provider: CloudProviderId, code: Int, body: String = "") = run { answer = code to body; ask(provider) }

    @Test fun theQuestionCostsNothingAndCarriesNothingButTheKey() {
        listOf(VENICE to "https://api.venice.ai/api/v1/api_keys/rate_limits", OPENROUTER to "https://openrouter.ai/api/v1/key", CUSTOM to "https://llm.example.org/v1/models").forEach { (provider, url) ->
            asked.clear(); check(provider, 200)
            asked.single().let {
                assertEquals("GET", it.method); assertEquals(url, it.url.toString()); assertNull(it.body)
                assertEquals(listOf("Authorization" to "Bearer $key"), it.headers.toList())
            }
        }
    }

    @Test fun aGoodKeyAWrongOneAnEmptyAccountAndNoInternetAreFourAnswers() {
        assertEquals(KeyState.VALID, check(VENICE, 200, """{"data":{"accessPermitted":true}}"""))
        assertEquals(KeyState.NO_CREDIT, check(VENICE, 200, """{"data":{"accessPermitted":false}}"""))
        assertEquals(KeyState.VALID, check(OPENROUTER, 200, """{"data":{"limit":null,"limit_remaining":null}}"""))
        assertEquals(KeyState.NO_CREDIT, check(OPENROUTER, 200, """{"data":{"limit":5,"limit_remaining":0}}"""))
        listOf(VENICE, OPENROUTER, CUSTOM).forEach { provider ->
            assertEquals(KeyState.REFUSED, check(provider, 401)); assertEquals(KeyState.REFUSED, check(provider, 403)); assertEquals(KeyState.NO_CREDIT, check(provider, 402))
            answer = null
            assertEquals(KeyState.OFFLINE, ask(provider))
        }
    }

    @Test fun whatProvesNothingIsCalledNotChecked() {
        // many servers of one's own list their models for any key
        assertEquals(KeyState.UNCHECKED, check(CUSTOM, 200, """{"data":[]}"""))
        listOf(200 to "<html>", 200 to "{}", 302 to "", 429 to "", 500 to "").forEach { (code, body) -> assertEquals(KeyState.UNCHECKED, check(VENICE, code, body)) }
    }

    @Test fun nobodyIsAskedWithoutAYesAKeyOrTheSwitch() {
        assertNull(check(LUMO, 200))
        IrisCloudPreferences.clearApiKey(context); assertNull(check(OPENROUTER, 200))
        LumoPreferences.setEnabled(context, false); assertNull(check(VENICE, 200)); assertNull(KeyCheck.question(context, VENICE))
        LumoPreferences.setEnabled(context, true); assertNotNull(KeyCheck.question(context, VENICE))
        AiConsent.withdraw(context); AiConsent.give(context, OPENROUTER)
        assertNull("a yes to another provider", check(VENICE, 200))
        assertEquals(emptyList<Request>(), asked)
    }

    @Test fun theKeyIsNotInTheLog() {
        ShadowLog.clear()
        check(VENICE, 200, """{"data":{"accessPermitted":true}}"""); check(OPENROUTER, 401, key); answer = null; ask(CUSTOM)
        assertTrue(ShadowLog.getLogs().any { it.tag == "Iris.KeyCheck" })
        assertFalse(key in KeyCheck.question(context, VENICE).toString())
        assertFalse(ShadowLog.getLogs().any { key in it.msg.orEmpty() || key in it.throwable?.toString().orEmpty() })
    }
}
