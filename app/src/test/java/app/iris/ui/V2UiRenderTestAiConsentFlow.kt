package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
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
import java.io.IOException
import okhttp3.OkHttpClient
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** The AI settings ask before a provider, or a new address of the user's own server, gets anything. Taps as a person does them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h3600dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestAiConsentFlow {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    /** The online AI is on, OpenRouter is the assistant. */
    @Before fun setUp() {
        TestKeystore.install()
        KeyCheck.clientForTests = OkHttpClient.Builder().addInterceptor { throw IOException("no route") }.build()
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER); AiConsent.give(context, CloudProviderId.OPENROUTER)
    }

    @After fun tearDown() {
        KeyCheck.clientForTests = null
        LumoPreferences.setEnabled(context, false); AiConsent.withdraw(context)
        IrisCloudPreferences.setResearch(context, null, ""); IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        context.getSharedPreferences("iris-cloud", Application.MODE_PRIVATE).edit().remove("custom-url").remove("custom-model").commit()
    }

    private fun open() {
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                AppTheme(darkTheme = false, dynamicColor = false) { AiProviderScreen(onBackClick = {}, onOpenLumoSignIn = {}, viewModel = AiProviderViewModel(context)) }
            }
        }
        settle()
    }

    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1000); compose.waitForIdle() }
    /** The last one on screen: a sheet lies above the page. */
    private fun tap(text: String) { compose.onAllNodesWithText(text).onLast().performClick(); settle() }
    private fun type(label: Int, text: String) = compose.onNode(hasSetTextAction() and hasText(context.getString(label))).performTextReplacement(text)

    private fun picture(name: String, node: SemanticsNodeInteraction) {
        val dir = File(System.getProperty("iris.screenshotDir")).apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun choosingAResearchAiAsksForItAndANoLeavesItOut() {
        open()
        repeat(2) { round ->
            tap(context.getString(R.string.ai_research_provider)); tap(context.getString(R.string.ai_provider_lumo))
            compose.onNodeWithText(context.getString(R.string.ai_consent_title, context.getString(R.string.ai_provider_lumo))).assertExists()
            assertNull(IrisCloudPreferences.researchProvider(context))
            if (round == 0) {
                picture("consent-research", compose.onNodeWithTag("iris-dialog"))
                tap("Nein")
                assertNull(IrisCloudPreferences.researchProvider(context))
            } else tap("Erlauben")
        }
        assertEquals(CloudProviderId.LUMO, IrisCloudPreferences.researchProvider(context))
        assertTrue(AiConsent.givenForResearch(context, CloudProviderId.LUMO))
        assertFalse(AiConsent.given(context, CloudProviderId.LUMO))
        assertEquals(CloudProviderId.OPENROUTER, IrisCloudPreferences.provider(context))
    }

    /** A research AI without a yes, for example from an earlier version: the page says so, and picking it again asks. */
    @Test fun aResearchAiWithoutAYesIsShownAsSuch() {
        IrisCloudPreferences.setResearch(context, CloudProviderId.VENICE, "")
        open()
        val venice = context.getString(R.string.ai_provider_venice)
        compose.onNodeWithText(context.getString(R.string.ai_research_not_allowed, venice)).assertExists()
        picture("ai-research-not-allowed", compose.onRoot())
        tap(context.getString(R.string.ai_research_provider)); tap(venice); tap("Erlauben")
        assertTrue(AiConsent.givenForResearch(context, CloudProviderId.VENICE))
        compose.onNodeWithText(context.getString(R.string.ai_research_not_allowed, venice)).assertDoesNotExist()
    }

    @Test fun aServerOfTheUsersOwnGivesItsAddressBeforeTheQuestionAndANewAddressAsksAgain() {
        open()
        tap(context.getString(R.string.ai_provider)); tap(context.getString(R.string.ai_provider_custom))
        // an address that cannot be used stays in the dialog
        type(R.string.ai_custom_url, "http://llm.example.org/v1"); type(R.string.ai_model, "example-model"); tap(context.getString(R.string.ai_key_save))
        assertEquals("", IrisCloudPreferences.customUrl(context))
        type(R.string.ai_custom_url, "https://llm.example.org/v1"); tap(context.getString(R.string.ai_key_save))
        fun asked(address: String) = compose.onNodeWithText(context.getString(R.string.ai_consent_title, context.getString(R.string.ai_consent_own_server_at, address))).assertExists()
        asked("llm.example.org")
        assertEquals("not in use before the yes", CloudProviderId.OPENROUTER, IrisCloudPreferences.provider(context))
        tap("Erlauben")
        assertEquals(CloudProviderId.CUSTOM, IrisCloudPreferences.provider(context))
        assertTrue(AiConsent.given(context))

        tap(context.getString(R.string.ai_custom_server))
        type(R.string.ai_custom_url, "http://192.168.0.2:8080/v1"); tap(context.getString(R.string.ai_key_save))
        asked("http://192.168.0.2:8080")
        picture("consent-own-server", compose.onNodeWithTag("iris-dialog"))
        tap("Nein")
        assertFalse(AiConsent.given(context))
    }
}
