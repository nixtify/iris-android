package app.iris.ui

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentHttp
import app.iris.agent.AgentSettings
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.AgentSettings.Notice
import app.iris.agent.AgentSettings.Tier
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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

/** The update from the old "AI use" level to the modes, and how requests to the model leave the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Before fun clean() {
        listOf("iris-agent", "iris-cloud").forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun old(enabled: Boolean, consent: Boolean, provider: CloudProviderId, level: Int?) {
        LumoPreferences.setEnabled(context, enabled)
        IrisCloudPreferences.setOpenRouterConsent(context, consent)
        IrisCloudPreferences.setProvider(context, provider)
        if (level != null) IrisCloudPreferences.setAiLevel(context, level)
    }

    @Test fun aNewInstallStartsLocal() {
        old(enabled = false, consent = false, provider = CloudProviderId.OPENROUTER, level = null)
        assertEquals(Mode.LOCAL, AgentSettings.mode(context))
        assertNull(AgentSettings.notice(context))
        assertEquals("local", AgentSettings.settingsJson(context).getString("mode"))
    }

    @Test fun theOldLevelsBecomeModesAndTheModelFillsEveryTier() {
        for ((level, mode) in listOf(1 to Mode.BALANCED, 2 to Mode.BALANCED, 3 to Mode.AI_FIRST, 4 to Mode.MOSTLY_AI)) {
            clean()
            old(enabled = true, consent = true, provider = CloudProviderId.OPENROUTER, level = level)
            IrisCloudPreferences.setModel(context, "vendor/example-model", tools = true)
            assertEquals("level $level", mode, AgentSettings.mode(context))
            assertEquals(if (level == 1) Notice.LEVEL_ONE else null, AgentSettings.notice(context))
            for (t in listOf(Tier.BLITZ, Tier.STANDARD, Tier.MAX)) assertEquals("vendor/example-model", AgentSettings.model(context, t)?.model)
            // a model that keeps prompts is never the private tier
            assertNull(AgentSettings.model(context, Tier.PRIVATE))
        }
    }

    @Test fun lumoAsTheAssistantMovesToLocalWithANotice() {
        old(enabled = true, consent = true, provider = CloudProviderId.LUMO, level = 4)
        assertEquals(Mode.LOCAL, AgentSettings.mode(context))
        assertEquals(Notice.LUMO_ASSISTANT, AgentSettings.notice(context))
        AgentSettings.clearNotice(context)
        assertNull(AgentSettings.notice(context))
    }

    @Test fun withoutConsentTheModeStaysLocalAndNothingIsOffered() {
        old(enabled = true, consent = false, provider = CloudProviderId.CUSTOM, level = 4)
        assertEquals(Mode.LOCAL, AgentSettings.mode(context))
        AgentSettings.setMode(context, Mode.ONLY_AI)
        AgentSettings.setModel(context, Tier.STANDARD, AgentSettings.Model(CloudProviderId.CUSTOM, "example-model", false, "https://llm.example.org/v1"))
        val s = AgentSettings.settingsJson(context)
        assertEquals("local", s.getString("mode"))
        assertEquals(0, s.getJSONObject("models").length())
    }

    @Test fun onlyUsableModelsReachTheRouterAndTheMigrationRunsOnce() {
        old(enabled = true, consent = true, provider = CloudProviderId.CUSTOM, level = 2)
        AgentSettings.setMode(context, Mode.ONLY_AI)
        AgentSettings.setTier(context, Tier.MAX)
        AgentSettings.setModel(context, Tier.STANDARD, AgentSettings.Model(CloudProviderId.CUSTOM, "example-model", true, "https://llm.example.org/v1"))
        // plain http to a public address is not a valid own server; OpenRouter without a key is not usable either
        AgentSettings.setModel(context, Tier.BLITZ, AgentSettings.Model(CloudProviderId.CUSTOM, "example-model", false, "http://llm.example.org/v1"))
        AgentSettings.setModel(context, Tier.MAX, AgentSettings.Model(CloudProviderId.OPENROUTER, "vendor/example-model", false))
        val s = AgentSettings.settingsJson(context)
        assertEquals("only_ai", s.getString("mode"))
        assertEquals("max", s.getJSONObject("tier").getString("fixed"))
        assertEquals(listOf("standard"), s.getJSONObject("models").keys().asSequence().toList())
        val m = s.getJSONObject("models").getJSONObject("standard")
        assertEquals("custom", m.getJSONObject("provider").getString("kind"))
        assertEquals("https://llm.example.org/v1", m.getJSONObject("provider").getString("base_url"))
        assertTrue(m.getBoolean("private"))
        AgentSettings.setTier(context, null)
        assertEquals("auto", AgentSettings.settingsJson(context).getString("tier"))
    }

    /** A client that answers locally and keeps what was sent. */
    private class Recorder(val status: Int = 200, val body: ByteArray = "{}".toByteArray()) : Interceptor {
        val seen = mutableListOf<Request>()
        override fun intercept(chain: Interceptor.Chain): Response {
            seen += chain.request()
            return Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }
    }

    private fun post(url: String) = HttpRequest("POST", url, listOf(HttpHeader("Content-Type", "application/json"), HttpHeader("Authorization", "Bearer from-core")), "{}".toByteArray())

    @Test fun aKeyFromTheCoreIsDroppedAndNoKeyGoesToAForeignHost() {
        val rec = Recorder()
        val http = AgentHttp(context, OkHttpClient.Builder().addInterceptor(rec).build())
        val r = http.execute(post("https://elsewhere.example.net/v1/chat/completions"))
        assertEquals(200, r.status.toInt())
        assertNull(rec.seen.single().header("Authorization"))
        assertEquals("application/json; charset=utf-8", rec.seen.single().body?.contentType().toString())
        // no stored key anywhere: nothing is added, not even for the providers' own hosts
        assertNull(AgentHttp.keyFor(context, "https://openrouter.ai/api/v1/chat/completions".toHttpUrl()))
        assertNull(AgentHttp.keyFor(context, "https://api.venice.ai/api/v1/chat/completions".toHttpUrl()))
        // a key is only ever looked up for the providers' hosts over https, or the user's own server exactly
        IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", null)
        assertNull(AgentHttp.keyFor(context, "http://openrouter.ai/api/v1/chat/completions".toHttpUrl()))
        assertNull(AgentHttp.keyFor(context, "https://llm.example.org:8443/v1/chat/completions".toHttpUrl()))
    }

    @Test fun aTooLongAnswerIsNotRead() {
        val long = Recorder(body = ByteArray((AgentHttp.LIMIT + 1).toInt()))
        assertEquals(0, AgentHttp(context, OkHttpClient.Builder().addInterceptor(long).build()).execute(post("https://llm.example.org/v1/chat/completions")).status.toInt())
        val fits = Recorder(body = ByteArray(1024))
        assertEquals(1024, AgentHttp(context, OkHttpClient.Builder().addInterceptor(fits).build()).execute(post("https://llm.example.org/v1/chat/completions")).body.size)
    }
}
