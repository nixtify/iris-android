package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.AiConsent
import app.iris.agent.AiMode
import app.iris.agent.KeyCheck
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.ai.AiProviderScreen
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.stypox.dicio.iris.provider.VeniceModel
import java.io.File
import java.io.IOException

/** The AI settings page as a person sees it, rendered whole (tall window) for review. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h3600dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestAiSettings {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    /** The page asks about a saved key when it opens. Here nobody answers, and nothing leaves the test. */
    @Before fun setUp() { KeyCheck.clientForTests = OkHttpClient.Builder().addInterceptor { throw IOException("no route") }.build() }
    @After fun tearDown() { KeyCheck.clientForTests = null }

    private fun render(name: String, provider: CloudProviderId, on: Boolean, research: CloudProviderId?, dark: Boolean = false, amoled: Boolean = false) {
        LumoPreferences.setEnabled(context, on)
        IrisCloudPreferences.setProvider(context, provider)
        if (on) AiConsent.give(context, provider) else AiConsent.withdraw(context)
        IrisCloudPreferences.setResearch(context, research, if (research == CloudProviderId.LUMO) "lumo-max:thinking" else "")
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false, amoled = amoled) {
                    Surface { AiProviderScreen(onBackClick = {}, onOpenLumoSignIn = {}, viewModel = AiProviderViewModel(context)) }
                }
            }
        }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(4000); compose.waitForIdle()
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun veniceWithLumoResearch() = render("ai-venice-lumo", CloudProviderId.VENICE, true, CloudProviderId.LUMO)
    private fun ownServer(mode: Mode?) {
        IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", null)
        if (mode == null) IrisCloudPreferences.forget(context, "ai-mode") else AiMode.choose(context, mode)
    }
    private fun name(id: Int) = compose.onNodeWithText(context.getString(id))

    /** A model that can act: the four modes, "Only AI" before anybody chose, without the switches for what a model that only talks is asked. */
    @Test fun aServerWhoseModelCanAct() {
        ownServer(null)
        render("ai-custom", CloudProviderId.CUSTOM, true, CloudProviderId.VENICE)
        name(R.string.ai_mode_only_ai).assertIsSelected()
        name(R.string.ai_knowledge_title).assertDoesNotExist()
        name(R.string.ai_research_explain_desc).assertExists()
        name(R.string.ai_mode_balanced).performClick(); compose.waitForIdle()
        name(R.string.ai_mode_balanced).assertIsSelected(); name(R.string.ai_mode_only_ai).assertIsNotSelected()
        assertEquals(Mode.BALANCED, AiMode.chosen(context))
        // a model without tools has no mode: the phone answers, and asks it what the switches say
        name(R.string.ai_custom_tools).performClick(); compose.waitForIdle()
        name(R.string.ai_mode_balanced).assertDoesNotExist(); name(R.string.ai_knowledge_title).assertExists()
        assertFalse(IrisCloudPreferences.customTools(context))
        IrisCloudPreferences.setCustomTools(context, true)
    }

    @Test fun theModesInTheDark() { ownServer(Mode.ONLY_AI); render("ai-modes-de-dark", CloudProviderId.CUSTOM, true, null, dark = true) }
    @Test fun theModesOnPureBlack() { ownServer(Mode.ONLY_AI); render("ai-modes-de-amoled", CloudProviderId.CUSTOM, true, null, dark = true, amoled = true) }

    @Config(qualifiers = "en-rUS-w393dp-h3600dp-xhdpi")
    @Test fun theModesInEnglish() { ownServer(Mode.AI_FIRST); render("ai-modes-en", CloudProviderId.CUSTOM, true, null) }

    @Config(qualifiers = "en-rUS-w393dp-h3600dp-xhdpi")
    @Test fun theModesInEnglishInTheDark() { ownServer(Mode.ONLY_AI); render("ai-modes-en-dark", CloudProviderId.CUSTOM, true, null, dark = true) }

    /** The narrowest phones, with large text. */
    @Config(qualifiers = "de-rDE-w320dp-h5600dp-xhdpi", fontScale = 1.6f)
    @Test fun aServerWhoseModelCanActOnASmallScreen() { ownServer(Mode.ONLY_AI); render("ai-custom-small", CloudProviderId.CUSTOM, true, null) }

    @Config(qualifiers = "de-rDE-w320dp-h5600dp-xhdpi", fontScale = 1.6f)
    @Test fun aServerWhoseModelCanActOnASmallScreenInTheDark() { ownServer(Mode.ONLY_AI); render("ai-custom-small-dark", CloudProviderId.CUSTOM, true, null, dark = true) }

    @Config(qualifiers = "en-rUS-w320dp-h5600dp-xhdpi", fontScale = 1.6f)
    @Test fun theModesInEnglishOnASmallScreenInTheDark() { ownServer(Mode.MOSTLY_AI); render("ai-custom-small-en-dark", CloudProviderId.CUSTOM, true, null, dark = true) }

    /** While names are replaced, tidying up rests; with a model that only talks the page says that the switch does nothing. */
    @Test fun whatReplacingNamesChangesOnThePage() {
        ownServer(Mode.ONLY_AI); IrisCloudPreferences.setHideNames(context, true)
        try {
            render("ai-custom-hide-names", CloudProviderId.CUSTOM, true, null)
            name(R.string.ai_organize_paused).assertExists(); name(R.string.ai_hide_names_talks).assertDoesNotExist()
            name(R.string.ai_organize_title).assertIsNotEnabled()
            name(R.string.ai_hide_names).performClick(); compose.waitForIdle()
            name(R.string.ai_organize_paused).assertDoesNotExist()
            name(R.string.ai_organize_title).assertIsEnabled()
            name(R.string.ai_hide_names).performClick(); compose.waitForIdle()
            name(R.string.ai_custom_tools).performClick(); compose.waitForIdle()
            name(R.string.ai_hide_names_talks).assertExists(); name(R.string.ai_organize_paused).assertDoesNotExist()
        } finally { IrisCloudPreferences.setCustomTools(context, true); IrisCloudPreferences.forget(context, "hide-names") }
    }

    /** Venice without a key: no model yet, and the page says that the phone answers until then. */
    @Test fun veniceWithoutAKeyIsNotReady() {
        IrisCloudPreferences.forget(context, "venice-model", "venice-default-listed", "venice-key")
        render("ai-venice-new", CloudProviderId.VENICE, true, null)
        name(R.string.ai_mode_waits).assertExists()
        name(R.string.ai_model_none).assertExists()
    }

    /** Who keeps the encrypted model finds out here what the modes need. */
    private fun encrypted(picture: String, dark: Boolean) {
        IrisCloudPreferences.setVeniceModel(context, VeniceModel("e2ee-example-model", "Beispiel"))
        try {
            render(picture, CloudProviderId.VENICE, true, null, dark)
            name(R.string.ai_mode_only_ai).assertDoesNotExist()
            name(R.string.ai_mode_needs_no_e2ee).assertExists()
        } finally { IrisCloudPreferences.forget(context, "venice-model") }
    }
    @Test fun anEncryptedModel() = encrypted("ai-e2ee", dark = false)
    @Config(qualifiers = "de-rDE-w320dp-h5600dp-xhdpi", fontScale = 1.6f)
    @Test fun anEncryptedModelOnASmallScreenInTheDark() = encrypted("ai-e2ee-small-dark", dark = true)

    @Test fun lumo() = render("ai-lumo", CloudProviderId.LUMO, true, null)
    @Test fun off() = render("ai-off", CloudProviderId.OPENROUTER, false, null)
}
