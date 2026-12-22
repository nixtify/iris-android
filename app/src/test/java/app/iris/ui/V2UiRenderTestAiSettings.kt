package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.ai.AiProviderScreen
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import java.io.File

/** The AI settings page as a person sees it, rendered whole (tall window) for review. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h3600dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestAiSettings {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun render(name: String, provider: CloudProviderId, on: Boolean, research: CloudProviderId?) {
        LumoPreferences.setEnabled(context, on)
        IrisCloudPreferences.setProvider(context, provider)
        if (on) AiConsent.give(context, provider) else AiConsent.withdraw(context)
        IrisCloudPreferences.setResearch(context, research, if (research == CloudProviderId.LUMO) "lumo-max:thinking" else "")
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = false, dynamicColor = false) {
                    AiProviderScreen(onBackClick = {}, onOpenLumoSignIn = {}, viewModel = AiProviderViewModel(context))
                }
            }
        }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(4000); compose.waitForIdle()
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun veniceWithLumoResearch() = render("ai-venice-lumo", CloudProviderId.VENICE, true, CloudProviderId.LUMO)
    /** A model that can act: the "AI use" slider, without the switches for what a model that only talks is asked. */
    @Test fun aServerWhoseModelCanAct() {
        IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", null)
        IrisCloudPreferences.setAiLevel(context, 4)
        render("ai-custom", CloudProviderId.CUSTOM, true, null)
        compose.onNodeWithText(context.getString(R.string.ai_level_4_hint)).assertExists()
        compose.onNodeWithText(context.getString(R.string.ai_knowledge_title)).assertDoesNotExist()
    }

    /** The narrowest phones, with large text. */
    @Config(qualifiers = "de-rDE-w320dp-h5200dp-xhdpi", fontScale = 1.6f)
    @Test fun aServerWhoseModelCanActOnASmallScreen() {
        IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", null)
        IrisCloudPreferences.setAiLevel(context, 2)
        render("ai-custom-small", CloudProviderId.CUSTOM, true, null)
    }

    @Test fun lumo() = render("ai-lumo", CloudProviderId.LUMO, true, null)
    @Test fun off() = render("ai-off", CloudProviderId.OPENROUTER, false, null)
}
