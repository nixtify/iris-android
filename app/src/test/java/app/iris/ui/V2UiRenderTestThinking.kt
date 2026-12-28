package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import app.iris.agent.DefaultModel
import app.iris.agent.KeyCheck
import app.iris.agent.TestKeystore
import app.iris.agent.Thinking
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.ai.AiProviderScreen
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import java.io.File
import java.io.IOException
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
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
import org.stypox.dicio.iris.provider.VenicePrivacy

/** The setting "Thinking" on the AI page for each kind of model at Venice. The page's requests go nowhere. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h1100dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestThinking {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun setUp() {
        KeyCheck.clientForTests = OkHttpClient.Builder().addInterceptor { throw IOException("no route") }.build()
        // with a key the page reads Venice's catalog when it opens: here it is offline
        DefaultModel.catalogForTests = { throw IOException("no route") }
        TestKeystore.install()
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setProvider(context, CloudProviderId.VENICE); AiConsent.give(context, CloudProviderId.VENICE)
        IrisCloudPreferences.setVeniceKey(context, "venice-example-key"); IrisCloudPreferences.setVeniceConsent(context, true)
        IrisCloudPreferences.setResearch(context, null, "")
        IrisCloudPreferences.forget(context, "thinking", "thinking-lost")
    }
    @After fun tearDown() {
        KeyCheck.clientForTests = null; DefaultModel.resetForTests()
        IrisCloudPreferences.clearVeniceKey(context); IrisCloudPreferences.setVeniceConsent(context, false)
        IrisCloudPreferences.forget(context, "thinking", "thinking-lost", "venice-model"); AiConsent.withdraw(context); LumoPreferences.setEnabled(context, false)
    }

    private fun use(thinks: Boolean, vararg levels: String) = IrisCloudPreferences.setVeniceModel(context, VeniceModel("example-model", "Beispiel", VenicePrivacy.PRIVATE, thinks, levels.toList()))
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun row(id: Int = R.string.ai_thinking) = compose.onNodeWithText(text(id))

    private fun open(dark: Boolean = false) {
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) {
                    Surface { AiProviderScreen(onBackClick = {}, onOpenLumoSignIn = {}, viewModel = AiProviderViewModel(context)) }
                }
            }
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(4000); compose.waitForIdle() }
    private fun picture(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        File(dir, "$name.png").outputStream().use { node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The row, then its choices; [value] is chosen and stands in the row. */
    private fun choices(name: String, dark: Boolean, offered: List<Int>, value: Int, id: String) {
        open(dark)
        row().performScrollTo(); row(R.string.venice_reasoning_off).assertExists()
        picture("$name-row")
        row().performClick(); settle()
        offered.forEach { assertEquals(text(it), true, compose.onAllNodes(hasText(text(it))).fetchSemanticsNodes().isNotEmpty()) }
        picture("$name-choices", compose.onNodeWithTag("choice-sheet"))
        row(value).performClick(); settle()
        assertEquals(id, Thinking.chosen(context))
        row(value).assertExists()
    }
    private val levels = listOf(R.string.ai_thinking_auto, R.string.venice_reasoning_off, R.string.venice_effort_low, R.string.venice_effort_high)
    private val onOff = listOf(R.string.ai_thinking_auto, R.string.venice_reasoning_off, R.string.ai_thinking_on)

    @Test fun aModelWithLevels() { use(true, "low", "high"); choices("thinking-levels", false, levels, R.string.venice_effort_low, "low"); row(R.string.ai_thinking_on).assertDoesNotExist() }
    @Test fun aModelThatOnlyThinksOrDoesNot() { use(true); choices("thinking-onoff", false, onOff, R.string.ai_thinking_auto, "auto") }
    @Config(qualifiers = "en-rUS-w393dp-h1100dp-xhdpi")
    @Test fun aModelWithLevelsInEnglishInTheDark() { use(true, "low", "high"); choices("thinking-levels-en-dark", true, levels, R.string.venice_effort_high, "high") }
    @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi", fontScale = 1.6f)
    @Test fun aModelThatOnlyThinksOrDoesNotOnASmallScreen() { use(true); choices("thinking-onoff-small", false, onOff, R.string.ai_thinking_on, "on") }

    @Test fun aModelThatCannotThinkHasNoRow() {
        use(false); open()
        row().assertDoesNotExist()
        row(R.string.venice_note_private).performScrollTo()
        picture("thinking-none")
    }

    /** The other model does not have the level: off at once, and the page says why until the person chooses. */
    private fun lost(name: String, dark: Boolean) {
        use(true, "low", "high"); Thinking.choose(context, "high"); use(true)
        open(dark)
        compose.onNodeWithTag("thinking-lost").performScrollTo()
        compose.onNodeWithText(text(R.string.ai_thinking_lost, text(R.string.venice_effort_high))).assertExists()
        picture(name)
        row().performScrollTo().performClick(); settle()
        row(R.string.ai_thinking_on).performClick(); settle()
        compose.onNodeWithTag("thinking-lost").assertDoesNotExist()
    }
    @Test fun aLostLevel() = lost("thinking-lost", dark = false)
    @Config(qualifiers = "en-rUS-w320dp-h640dp-xhdpi", fontScale = 1.6f)
    @Test fun aLostLevelOnASmallScreenInEnglishInTheDark() = lost("thinking-lost-small-en-dark", dark = true)
}
