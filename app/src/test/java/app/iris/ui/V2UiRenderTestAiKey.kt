package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import app.iris.agent.KeyCheck
import app.iris.agent.TestKeystore
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.ai.AiProviderScreen
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.util.Collections
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.OpenRouterClient

/** The key in the AI settings: what is known about it when the page opens, and which server it goes to. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h3600dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestAiKey {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val key = "example-0key0-4711-not-real"
    private var answer = 200 to """{"data":[{"id":"example-model"}]}"""
    /** Where a request went, and with which key. */
    private val sent: MutableList<Pair<String, String?>> = Collections.synchronizedList(mutableListOf())

    @Before fun setUp() {
        TestKeystore.install()
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            sent += chain.request().url.toString() to chain.request().header("Authorization")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(answer.first).message("").body(answer.second.toResponseBody()).build()
        }).build()
        KeyCheck.clientForTests = client; CloudBrain.clientForTests = OpenRouterClient(client)
        LumoPreferences.setEnabled(context, true); IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
        IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", key); AiConsent.give(context, CloudProviderId.CUSTOM)
    }

    @After fun tearDown() {
        KeyCheck.clientForTests = null; CloudBrain.clientForTests = null
        LumoPreferences.setEnabled(context, false); AiConsent.withdraw(context); IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        IrisCloudPreferences.forget(context, "provider", "custom-url", "custom-model", "custom-key")
    }

    private fun open(dark: Boolean = false) {
        val settings = AppSettings(context); val viewModel = AiProviderViewModel(context)
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings) { AppTheme(darkTheme = dark, dynamicColor = false) { AiProviderScreen({}, {}, viewModel = viewModel) } }
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1000); compose.waitForIdle() }
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun waitFor(text: String) = compose.waitUntil(10_000) { shadowOf(context.mainLooper).idle(); compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(id: Int) { compose.onAllNodesWithText(text(id)).onLast().performClick(); settle() }
    private fun picture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir")).apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compose.onNodeWithTag("iris-dialog").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun aRefusedKeyIsNamedWhenThePageOpens() {
        answer = 401 to ""; open(); waitFor(text(R.string.setup_key_refused))
        assertEquals(listOf("https://llm.example.org/v1/models" to "Bearer $key"), sent)
    }

    @Test fun theTestOfTheConnectionGoesToTheOwnServer() {
        open(); waitFor(text(R.string.setup_key_unchecked)); sent.clear()
        tap(R.string.ai_check_connection); waitFor(text(R.string.ai_check_ok, 1))
        assertEquals(listOf("https://llm.example.org/v1/models" to "Bearer $key"), sent)
    }

    /** What was found out about the old server is gone with its key. */
    private fun anotherAddress(picture: String, dark: Boolean) {
        open(dark); waitFor(text(R.string.setup_key_unchecked)); tap(R.string.ai_check_connection); waitFor(text(R.string.ai_check_ok, 1)); sent.clear()
        tap(R.string.ai_custom_server)
        compose.onNode(hasSetTextAction() and hasText(text(R.string.ai_custom_url))).performTextReplacement("https://other.example.org/v1"); settle()
        compose.onNodeWithText(text(R.string.ai_custom_key_other, "llm.example.org")).assertExists()
        picture(picture)
        tap(R.string.ai_key_save); tap(R.string.ai_consent_allow)
        compose.onNodeWithText(text(R.string.ai_custom_key_missing)).assertExists()
        compose.onNodeWithText(text(R.string.ai_check_ok, 1)).assertDoesNotExist()
        tap(R.string.ai_check_connection); waitFor(text(R.string.ai_check_ok, 1))
        assertEquals(listOf<Pair<String, String?>>("https://other.example.org/v1/models" to null), sent)
    }
    @Test fun anotherAddressStartsWithoutTheKey() = anotherAddress("own-server-new-address", dark = false)
    @Config(qualifiers = "de-rDE-w320dp-h5600dp-xhdpi", fontScale = 1.6f)
    @Test fun anotherAddressOnASmallScreenInTheDark() = anotherAddress("own-server-new-address-small-dark", dark = true)
}
