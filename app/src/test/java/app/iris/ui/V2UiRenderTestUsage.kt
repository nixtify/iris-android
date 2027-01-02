package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import app.iris.agent.KeyCheck
import app.iris.usage.ModelPrice
import app.iris.usage.ModelPrices
import app.iris.usage.Source
import app.iris.usage.Sums
import app.iris.usage.UsageLog
import app.iris.usage.UsageMeter
import app.iris.usage.Use
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.ai.AiProviderScreen
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.After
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

/** "Usage" at the end of the AI settings: with numbers, without any, and where the provider names none. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestUsage {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val assistant = Source(Use.ASSISTANT, CloudProviderId.CUSTOM, "example-model")

    @Before fun setUp() {
        KeyCheck.clientForTests = OkHttpClient.Builder().addInterceptor { throw IOException("no route") }.build()
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", null)
        IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM); AiConsent.give(context, CloudProviderId.CUSTOM)
        IrisCloudPreferences.setResearch(context, null, "")
        clear(); ModelPrices.resetForTests(context)
    }
    @After fun tearDown() { KeyCheck.clientForTests = null; clear(); AiConsent.withdraw(context); LumoPreferences.setEnabled(context, false) }

    private fun clear() = runBlocking { UsageMeter.settled(); UsageMeter.clear(context) }
    private fun earlier(days: Long, source: Source, sums: Sums) = UsageLog(File(context.noBackupFilesDir, "iris-usage.json")).add(LocalDate.now().minusDays(days), source, sums)
    private fun asked(usage: String) {
        UsageMeter.turn(context, JSONObject("""{"kind":"answer","provider":{"kind":"custom"},"model":"example-model","usage":$usage}"""), null)
        runBlocking { UsageMeter.settled() }
    }

    /** A request today, priced by the list, and earlier ones of two models, one of which never named its price. */
    private fun numbers() {
        ModelPrices.learn(context, CloudProviderId.CUSTOM, "example-model", ModelPrice(0.04, 0.3))
        earlier(3, assistant, Sums(41, 812_400, 9_310, named = 0.03, noTokens = 2, noCost = 2))
        earlier(3, assistant.copy(use = Use.RESEARCH, model = "example-research-model-large"), Sums(5, 4_100, 2_900, named = 0.06))
        earlier(9, Source(Use.TIDYING, CloudProviderId.LUMO, ""), Sums(7, noTokens = 7, noCost = 7))
        asked("""{"rounds":3,"input":24310,"output":212,"cached":8000,"unknown_rounds":0,"parts":{"character":2400,"guidance":1500,"memory":310,"history":900,"tools":19800,"results":1240,"other":3600}}""")
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun settle() { repeat(3) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); Thread.sleep(30) }; compose.waitForIdle() }
    private fun open(dark: Boolean = false) {
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) {
                    Surface { AiProviderScreen(onBackClick = {}, onOpenLumoSignIn = {}, viewModel = AiProviderViewModel(context)) }
                }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("usage")).fetchSemanticsNodes().isNotEmpty() }
        settle(); compose.onNodeWithText(text(R.string.usage_note)).performScrollTo(); settle()
    }
    private fun picture(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        File(dir, "$name.png").outputStream().use { node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun withNumbers(name: String, dark: Boolean) {
        numbers(); open(dark)
        picture(name); picture("$name-section", compose.onNodeWithTag("usage"))
        compose.onNodeWithText(text(R.string.usage_last)).performScrollTo().performClick(); settle()
        compose.onNode(hasText(text(R.string.usage_parts)) and hasAnyAncestor(hasTestTag("usage-last"))).assertExists()
        picture("$name-last", compose.onNodeWithTag("usage-last"))
    }
    @Test fun numbersInGerman() = withNumbers("usage-de", dark = false)
    @Test fun numbersInTheDark() = withNumbers("usage-de-dark", dark = true)
    @Config(qualifiers = "en-rUS-w393dp-h852dp-xhdpi")
    @Test fun numbersInEnglish() = withNumbers("usage-en", dark = false)
    @Config(qualifiers = "de-rDE-w320dp-h1400dp-xhdpi", fontScale = 1.6f)
    @Test fun numbersOnASmallScreen() = withNumbers("usage-small-de", dark = false)
    @Config(qualifiers = "en-rUS-w320dp-h1400dp-xhdpi", fontScale = 1.6f)
    @Test fun numbersOnASmallScreenInEnglishInTheDark() = withNumbers("usage-small-en-dark", dark = true)

    private fun nothing(name: String) {
        open()
        compose.onNodeWithText(text(R.string.usage_empty)).assertExists(); compose.onNodeWithText(text(R.string.usage_delete)).assertDoesNotExist()
        picture(name)
    }
    @Test fun nothingYet() = nothing("usage-empty-de")
    @Config(qualifiers = "en-rUS-w393dp-h852dp-xhdpi")
    @Test fun nothingYetInEnglish() = nothing("usage-empty-en")

    private fun unnamed(name: String) {
        asked("""{"rounds":1,"unknown_rounds":1,"parts":{"tools":6600,"other":1200}}"""); open()
        assertTrue(compose.onAllNodes(hasText(text(R.string.usage_cost_unknown), substring = true)).fetchSemanticsNodes().size >= 3)
        picture(name)
    }
    @Test fun aProviderThatNamesNothing() = unnamed("usage-unknown-de")
    @Config(qualifiers = "en-rUS-w393dp-h852dp-xhdpi")
    @Test fun aProviderThatNamesNothingInEnglish() = unnamed("usage-unknown-en")

    /** With the online AI off the numbers stay in sight until they are deleted, and deleting asks first. */
    @Test fun deletingAlsoWithTheOnlineAiOff() {
        numbers(); LumoPreferences.setEnabled(context, false); open()
        compose.onNodeWithText(text(R.string.usage_delete)).performScrollTo().performClick(); settle()
        picture("usage-delete", compose.onNodeWithTag("iris-dialog"))
        compose.onNodeWithText(text(android.R.string.cancel)).performClick(); settle()
        assertTrue(!UsageMeter.overview(context).empty)
        compose.onNodeWithText(text(R.string.usage_delete)).performClick(); settle()
        compose.onNodeWithText(text(R.string.usage_delete_confirm)).performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("usage")).fetchSemanticsNodes().isEmpty() }
        assertTrue(UsageMeter.overview(context).empty)
    }
}
