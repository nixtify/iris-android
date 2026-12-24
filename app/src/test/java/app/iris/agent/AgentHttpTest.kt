package app.iris.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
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
import uniffi.iris_ffi.HttpHeader
import uniffi.iris_ffi.HttpRequest

/** Who the core's requests reach, which key goes along, and how a request ends. No request leaves the test: an interceptor answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentHttpTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val sent = mutableListOf<Request>()
    private var answer: (Request) -> Response = { reply(it, 200, "ok") }
    private val http = AgentHttp(context, OkHttpClient.Builder().addInterceptor(Interceptor { chain -> sent += chain.request(); answer(chain.request()) }).build())

    private fun reply(request: Request, code: Int, body: String) =
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("").body(body.toResponseBody()).build()

    private fun post(url: String, vararg headers: HttpHeader) = HttpRequest("POST", url, headers.toList() + HttpHeader("Content-Type", "application/json"), "{}".toByteArray())

    @Before fun setUp() {
        TestKeystore.install()
        LumoPreferences.setEnabled(context, true)
        CloudProviderId.entries.forEach { AiConsent.give(context, it) }
        IrisCloudPreferences.setApiKey(context, "openrouter-example-key")
        IrisCloudPreferences.setVeniceKey(context, "venice-example-key")
        IrisCloudPreferences.setVeniceConsent(context, true)
        IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", "own-example-key")
    }

    @After fun tearDown() {
        IrisCloudPreferences.clearApiKey(context); IrisCloudPreferences.clearVeniceKey(context); IrisCloudPreferences.clearCustomKey(context)
        IrisCloudPreferences.setVeniceConsent(context, false); AiConsent.withdraw(context)
        IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        LumoPreferences.setEnabled(context, false)
    }

    @Test fun eachKeyGoesToItsOwnHostAndNowhereElse() {
        val hosts = mapOf(
            CloudProviderId.OPENROUTER to ("https://openrouter.ai/api/v1/chat/completions" to "Bearer openrouter-example-key"),
            CloudProviderId.VENICE to ("https://api.venice.ai/api/v1/chat/completions" to "Bearer venice-example-key"),
            CloudProviderId.CUSTOM to ("https://llm.example.org/v1/chat/completions" to "Bearer own-example-key"),
        )
        for ((provider, own) in hosts) {
            IrisCloudPreferences.setProvider(context, provider)
            for ((url, _) in hosts.values) {
                sent.clear()
                val r = http.execute(post(url))
                if (url == own.first) { assertEquals(200u.toUShort(), r.status); assertEquals(own.second, sent.single().header("Authorization")) }
                else { assertEquals("$provider must not reach $url", 0u.toUShort(), r.status); assertTrue(sent.isEmpty()) }
            }
        }
    }

    @Test fun addressesThatOnlyLookLikeTheProviderAreNotReached() {
        IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        for (url in listOf("http://openrouter.ai/api/v1/x", "https://openrouter.ai:8443/x", "https://openrouter.ai.example.org/x", "https://user@openrouter.ai/x", "not an address"))
            assertEquals(url, 0u.toUShort(), http.execute(post(url)).status)
        IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
        for (url in listOf("http://llm.example.org/v1/x", "https://llm.example.org:444/v1/x", "https://other.example.org/v1/x"))
            assertEquals(url, 0u.toUShort(), http.execute(post(url)).status)
        assertTrue(sent.isEmpty())
    }

    @Test fun aKeyInTheRequestIsReplacedByTheStoredOne() {
        http.execute(post("https://openrouter.ai/api/v1/x", HttpHeader("authorization", "Bearer from-elsewhere"), HttpHeader("Accept", "text/event-stream")))
        assertEquals(listOf("Bearer openrouter-example-key"), sent.single().headers("Authorization"))
        assertEquals("text/event-stream", sent.single().header("Accept"))
    }

    @Test fun nothingIsSentWithoutConsentOrWithTheOnlineAiOff() {
        AiConsent.withdraw(context)
        assertEquals(499u.toUShort(), http.execute(post("https://openrouter.ai/api/v1/x")).status)
        AiConsent.give(context, CloudProviderId.CUSTOM)
        assertEquals("a yes to another provider", 499u.toUShort(), http.execute(post("https://openrouter.ai/api/v1/x")).status)
        CloudProviderId.entries.forEach { AiConsent.give(context, it) }; LumoPreferences.setEnabled(context, false)
        assertEquals(499u.toUShort(), http.execute(post("https://openrouter.ai/api/v1/x")).status)
        LumoPreferences.setEnabled(context, true); IrisCloudPreferences.setProvider(context, CloudProviderId.VENICE); IrisCloudPreferences.setVeniceConsent(context, false)
        assertEquals("Venice has a consent of its own", 0u.toUShort(), http.execute(post("https://api.venice.ai/api/v1/x")).status)
        assertTrue(sent.isEmpty())
    }

    @Test fun aRedirectIsReturnedAndNotFollowed() {
        answer = { reply(it, 302, "").newBuilder().header("Location", "https://other.example.org/").build() }
        assertEquals(302u.toUShort(), http.execute(post("https://openrouter.ai/api/v1/x")).status)
        assertEquals(1, sent.size)
    }

    @Test fun aStreamArrivesInOrderAndStopsWhenTheCoreHasEnough() {
        val body = (1..5000).joinToString(" ")
        answer = { reply(it, 200, body) }
        val got = StringBuilder()
        val r = http.stream(post("https://openrouter.ai/api/v1/x")) { got.append(String(it)); true }
        assertEquals(body, got.toString())
        assertEquals("the body went to the sink", 0, r.body.size)
        assertEquals(200u.toUShort(), r.status)
        var pieces = 0
        http.stream(post("https://openrouter.ai/api/v1/x")) { pieces++; false }
        assertEquals(1, pieces)
    }

    @Test fun anAnswerThatIsTooLongIsAFailure() {
        answer = { reply(it, 200, "x".repeat(AgentHttp.LIMIT.toInt() + 1)) }
        assertEquals(0u.toUShort(), http.execute(post("https://openrouter.ai/api/v1/x")).status)
        assertEquals(0u.toUShort(), http.stream(post("https://openrouter.ai/api/v1/x")) { true }.status)
    }

    @Test fun noConnectionIsStatusZero() {
        answer = { throw IOException("no route") }
        assertEquals(0u.toUShort(), http.execute(post("https://openrouter.ai/api/v1/x")).status)
    }

    /** An exception would reach the core as a panic and leave its turns locked until the app starts again. */
    @Test fun aRequestThatCannotBeBuiltIsAFailureAndNoException() {
        assertEquals(0u.toUShort(), http.execute(post("https://openrouter.ai/api/v1/x", HttpHeader("X-Example", "schlüssel"))).status)
        for (key in listOf("schlüssel-beispiel", "example\nkey")) {
            IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", key)
            IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
            assertEquals(0u.toUShort(), http.execute(post("https://llm.example.org/v1/x")).status)
            assertEquals(0u.toUShort(), http.stream(post("https://llm.example.org/v1/x")) { true }.status)
            IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        }
        assertTrue(sent.isEmpty())
        answer = { error("not an IOException") }
        assertEquals(0u.toUShort(), http.execute(post("https://openrouter.ai/api/v1/x")).status)
    }

    @Test fun stoppingATurnEndsItsRunningRequestAndItsNextOnesOnly() {
        val waiting = CountDownLatch(1); val released = CountDownLatch(1)
        answer = { waiting.countDown(); released.await(5, TimeUnit.SECONDS); throw IOException("Canceled") }
        var status: UShort? = null
        val sending = AgentHttp.Sending {}
        fun ask() = http.execute(post("https://openrouter.ai/api/v1/x")).status
        val turn = thread { http.during(sending) { status = ask() } }
        waiting.await(5, TimeUnit.SECONDS)
        sending.stop(); released.countDown(); turn.join(5000)
        assertEquals(499u.toUShort(), status)
        answer = { reply(it, 200, "ok") }
        assertEquals("the stopped turn sends nothing more", 499u.toUShort(), http.during(sending) { ask() })
        assertEquals(1, sent.size)
        assertEquals("a tick that waited behind it goes on", 200u.toUShort(), http.during(AgentHttp.Sending {}) { ask() })
    }

    @Test fun lumoHasNoAddressForTheAgent() {
        IrisCloudPreferences.setProvider(context, CloudProviderId.LUMO)
        assertNull(AgentHttp.access(context, sentUrl("https://lumo.proton.me/")))
    }

    private fun sentUrl(url: String) = Request.Builder().url(url).build().url
}
