package app.iris.ui

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import app.iris.agent.KeyCheck
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.SettingsHub
import com.anisync.android.presentation.settings.ai.AiProviderScreen
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.settings.favorites.AppPickerField
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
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

/** The phone is turned while something is written in the settings. [V2UiRenderTestTurned] does the same for the user's own entries. Fields for a key start empty again, on purpose. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h3600dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestTurnedSettings {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val phone by lazy { StateRestorationTester(compose) }

    /** The page asks about a saved key when it opens. Here nobody answers, and nothing leaves the test. */
    @Before fun setUp() { KeyCheck.clientForTests = OkHttpClient.Builder().addInterceptor { throw IOException("no route") }.build() }
    @After fun tearDown() { KeyCheck.clientForTests = null }

    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2000); compose.waitForIdle() }
    private fun show(content: @Composable () -> Unit) {
        phone.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) { AppTheme(darkTheme = false, dynamicColor = false) { Surface { content() } } }
        }
        settle()
    }
    private fun showTheAi() {
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        AiConsent.give(context, CloudProviderId.OPENROUTER)
        IrisCloudPreferences.setResearch(context, CloudProviderId.OPENROUTER, "")
        val model = AiProviderViewModel(context)
        show { AiProviderScreen(onBackClick = {}, onOpenLumoSignIn = {}, viewModel = model) }
    }
    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))
    private fun writeAndTurn(label: String, text: String) {
        field(label).performTextReplacement(text)
        phone.emulateSavedInstanceStateRestore(); settle()
        assertEquals(text, compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test fun theRulesForSorting() {
        showTheAi()
        compose.onNodeWithText("Eigene Sortierregeln").performClick(); settle()
        writeAndTurn("Deine Regeln", "Obst kommt immer auf die Einkaufsliste")
        assertEquals("nothing is saved by turning", "", IrisCloudPreferences.aiRules(context))
        compose.onNodeWithText("Speichern").performClick(); settle()
        assertEquals("Obst kommt immer auf die Einkaufsliste", IrisCloudPreferences.aiRules(context))
    }

    @Test fun theModelForResearch() {
        showTheAi()
        compose.onNodeWithText("Recherche-Modell").performClick(); settle()
        writeAndTurn("Modell-ID, leer: wie beim Anbieter", "example/large-model")
        compose.onNodeWithText("Speichern").performClick(); settle()
        assertEquals("example/large-model", IrisCloudPreferences.researchModel(context))
    }

    @Test fun theSearchInTheSettings() {
        show { SettingsHub({}, {}, "0 B") }
        writeAndTurn("Einstellungen durchsuchen", "Speicher")
    }

    @Test fun theSearchForAnApp() {
        show { AppPickerField(listOf("Karten" to "org.example.maps", "Kalender" to "org.example.calendar"), "", "App suchen", { _, _ -> }) }
        writeAndTurn("App suchen", "Kart")
    }
}
