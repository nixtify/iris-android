package app.iris.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.iris.agent.AiConsent
import app.iris.agent.KeyCheck
import app.iris.agent.KeyState
import app.iris.ui.SetupStage.Companion.KEY
import com.anisync.android.R
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VenicePrivacy

/** What setup says about the key and the online AI is true, also after another page changed something: "works" stands only over what was proven. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestSetupKey {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var stage: SetupStage
    private val app get() = stage.app

    @Before fun setUp() { stage = SetupStage(compose).also { it.setUp() } }
    @After fun tearDown() = stage.tearDown()

    private fun next() = stage.tap(R.string.onboarding_continue)
    private fun toTheEnd() { repeat(3) { next() }; assertEquals(stage.text(R.string.setup_done_title), stage.page()) }
    private fun connectVenice() {
        stage.tap(R.string.onb_welcome_cta); next()
        stage.type(R.string.ai_key_label, KEY); stage.tap(R.string.ai_key_save); stage.tap(R.string.ai_consent_allow)
    }
    private fun ownServer(url: String, key: String) {
        stage.type(R.string.ai_custom_url, url); stage.type(R.string.ai_model, "example-model")
        if (key.isNotEmpty()) stage.type(R.string.ai_key_label, key)
    }

    /** The last page lists the online AI among what works; otherwise it stands under "off or open" with [reason]. */
    private fun worksAtTheEnd(): Boolean {
        fun y(id: Int) = compose.onAllNodes(hasText(stage.text(id))).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y
        val open = y(R.string.setup_done_open)
        return open == null || y(R.string.onb_done_ai)!! < open
    }
    private fun openAtTheEnd(reason: Int) {
        stage.waitFor(reason)
        val row = compose.onAllNodes(hasText(stage.text(R.string.onb_done_ai))).fetchSemanticsNodes().single().config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        assertTrue("$row", stage.text(reason) in row); assertFalse("$row", worksAtTheEnd())
    }

    @Test fun aNewAddressOfTheOwnServerLosesTheKeyAndThePageAsksForAnother() {
        stage.open(); stage.tap(R.string.onb_welcome_cta)
        stage.tap(R.string.ai_provider); stage.tap(R.string.ai_provider_custom)
        ownServer("https://llm.example.org/v1", KEY); stage.tap(R.string.ai_key_save); stage.tap(R.string.ai_consent_allow)
        stage.waitFor(R.string.setup_key_unchecked)
        assertEquals("GET https://llm.example.org/v1/models", stage.online.last()); assertTrue(KEY in stage.headers.last())

        stage.online.clear(); stage.headers.clear()
        stage.tap(R.string.ai_custom_server); assertTrue(stage.shows(R.string.ai_custom_key_kept))
        ownServer("https://other.example.org/v1", ""); assertTrue(stage.shows(R.string.ai_custom_key_other, "llm.example.org"))
        stage.picture("setup-own-server-new-address")
        stage.tap(R.string.ai_key_save); assertTrue("a new receiver needs a new yes", stage.shows(R.string.ai_consent_title, stage.text(R.string.ai_consent_own_server_at, "other.example.org")))
        stage.tap(R.string.ai_consent_allow); stage.switchAppAndReturn()
        assertTrue(stage.shows(R.string.ai_custom_key_missing)); assertNull(IrisCloudPreferences.customKey(app, "https://other.example.org/v1"))
        assertFalse(stage.headers.any { KEY in it }); assertEquals(emptyList<String>(), stage.online)
        toTheEnd(); openAtTheEnd(R.string.setup_server_unchecked)
    }

    @Test fun aRefusedKeyOfTheOwnServerIsNamedOnThePage() {
        stage.answer = 401 to ""; stage.open(); stage.tap(R.string.onb_welcome_cta)
        stage.tap(R.string.ai_provider); stage.tap(R.string.ai_provider_custom)
        ownServer("https://llm.example.org/v1", KEY); stage.tap(R.string.ai_key_save); stage.tap(R.string.ai_consent_allow)
        stage.waitFor(R.string.setup_key_refused); toTheEnd(); openAtTheEnd(R.string.setup_key_refused)
    }

    @Test fun aKeyReplacedInTheSettingsIsCheckedAnewAtTheEnd() {
        stage.open(); connectVenice(); stage.waitFor(R.string.setup_key_valid); toTheEnd(); assertTrue(worksAtTheEnd())
        stage.answer = 401 to ""
        AiProviderViewModel(app).saveVeniceKey("$KEY-2") // the settings have a view model of their own
        stage.leaveAndReturn(); openAtTheEnd(R.string.setup_key_refused)
        stage.answer = 200 to """{"data":{"accessPermitted":true}}"""; stage.switchAppAndReturn()
        compose.waitUntil(10_000) { stage.settle(); worksAtTheEnd() }
    }

    @Test fun anEncryptedModelWithoutItsApprovalDoesNotWork() {
        val encrypted = VeniceModel("e2ee-example", "Verschlüsselt", VenicePrivacy.E2EE)
        stage.catalog = stage.catalog + encrypted
        stage.open(); connectVenice(); stage.waitFor(R.string.setup_key_valid)
        compose.runOnUiThread { stage.ai.selectVeniceModel(encrypted) }; stage.settle()
        toTheEnd(); openAtTheEnd(R.string.venice_trust_missing)
        compose.runOnUiThread { IrisCloudPreferences.trustVenice(app, encrypted.id, "a".repeat(64)) }; stage.switchAppAndReturn()
        assertTrue(worksAtTheEnd())
    }

    @Test fun aKeyNobodyCouldCheckIsNotSaidToWork() {
        stage.answer = 500 to ""; stage.open(); connectVenice(); stage.waitFor(R.string.setup_key_unchecked)
        toTheEnd(); openAtTheEnd(R.string.setup_key_unchecked)
    }

    /** Venice's answer comes after the user went over to OpenRouter in the settings. */
    @Test fun theAnswerOfOneProviderIsNotShownAtAnother() {
        stage.open(); connectVenice(); stage.waitFor(R.string.setup_key_valid); toTheEnd()
        val gate = CountDownLatch(1)
        KeyCheck.clientForTests = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val venice = "venice" in chain.request().url.host
            if (venice) gate.await(10, TimeUnit.SECONDS)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (venice) 401 else 200).message("").body("""{"data":{"limit_remaining":5}}""".toResponseBody()).build()
        }).build()
        compose.runOnUiThread {
            stage.ai.checkKey()
            AiConsent.give(app, CloudProviderId.OPENROUTER); IrisCloudPreferences.setApiKey(app, KEY); IrisCloudPreferences.setModel(app, "example/model", tools = true)
            IrisCloudPreferences.setProvider(app, CloudProviderId.OPENROUTER)
        }
        assertEquals(KeyState.CHECKING, stage.ai.state.value.checkOf(CloudProviderId.VENICE))
        gate.countDown(); compose.waitUntil(10_000) { shadowOf(app.mainLooper).idle(); stage.ai.state.value.keyCheck == KeyState.REFUSED }
        assertNull(stage.ai.state.value.checkOf(CloudProviderId.OPENROUTER))
        stage.switchAppAndReturn(); compose.waitUntil(10_000) { stage.settle(); worksAtTheEnd() }
        assertFalse(stage.shows(R.string.setup_key_refused))
    }

    /** Whoever picks the provider and says yes first is still led to the key. */
    @Test fun afterAnEarlyYesContinueStillAsksForTheKey() {
        stage.open(); stage.tap(R.string.onb_welcome_cta)
        for ((provider, key) in listOf(R.string.ai_provider_openrouter to R.string.ai_key_openrouter, R.string.ai_provider_venice to R.string.venice_key)) {
            stage.tap(R.string.ai_provider); stage.tap(provider); stage.tap(R.string.ai_consent_allow)
            next(); assertEquals(stage.text(R.string.setup_ai_title), stage.page())
            compose.onNode(hasText(stage.text(key)) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("iris-dialog"))).assertExists()
            stage.tap(android.R.string.cancel)
        }
        assertEquals("no key, nobody to ask", emptyList<String>(), stage.online - "catalog")
    }
}
