package app.iris.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.AiConsent
import app.iris.agent.AiMode
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** The question before anything goes to an online AI, as someone sees it who had agreed to an earlier version's text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h851dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestConsent {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun tearDown() {
        LumoPreferences.setEnabled(context, false); AiConsent.withdraw(context); AiMode.choose(context, Mode.ONLY_AI)
        IrisCloudPreferences.setResearch(context, null, ""); IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
    }

    private fun ask(name: String, provider: CloudProviderId) {
        context.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE).edit().putBoolean("or-consent", true).commit()
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setProvider(context, provider)
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) { AppTheme(darkTheme = false, dynamicColor = false) { OnlineConsentRenewal() } }
        }
        compose.waitForIdle()
        picture(name)
    }

    private fun picture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir")).apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compose.onNodeWithTag("iris-dialog").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun yesAllowsTheNamedProvider() {
        IrisCloudPreferences.setResearch(context, CloudProviderId.LUMO, "lumo-max:thinking")
        ask("consent-openrouter", CloudProviderId.OPENROUTER)
        assertFalse(AiConsent.given(context))
        compose.onNodeWithText("Erlauben").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(AiConsent.given(context) && LumoPreferences.isEnabled(context))
        compose.onNodeWithTag("iris-dialog").assertDoesNotExist()
    }

    /** The question names the mode, and lets it be changed there; nothing is kept without a yes. */
    @Test fun theModeIsNamedAndCanBeChangedInTheQuestion() {
        AiMode.choose(context, Mode.BALANCED)
        ask("consent-mode", CloudProviderId.VENICE)
        compose.onNodeWithText("Modus: Ausgewogen.", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Modus ändern").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Nur KI").performScrollTo().performClick(); compose.waitForIdle()
        picture("consent-mode-open")
        assertEquals(Mode.BALANCED, AiMode.chosen(context))
        compose.onNodeWithText("Erlauben").performClick(); compose.waitForIdle()
        assertEquals(Mode.ONLY_AI, AiMode.chosen(context))
        assertTrue(AiConsent.given(context))
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi", fontScale = 1.6f)
    fun noTurnsTheOnlineAiOffAlsoOnASmallScreenWithLargeText() {
        ask("consent-venice-small", CloudProviderId.VENICE)
        compose.onNodeWithText("Nein").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertFalse(AiConsent.given(context) || LumoPreferences.isEnabled(context))
        compose.onNodeWithTag("iris-dialog").assertDoesNotExist()
    }
}
