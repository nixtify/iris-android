package app.iris.ui

import android.app.Application
import android.view.WindowManager
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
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
import com.anisync.android.presentation.settings.services.ServicesUiState
import com.anisync.android.presentation.settings.services.ServicesViewModel
import com.anisync.android.presentation.settings.services.TasksSection
import com.anisync.android.presentation.settings.services.UntisSection
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.IOException
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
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
    @Before fun setUp() { IrisCloudPreferences.setAiRules(context, ""); KeyCheck.clientForTests = OkHttpClient.Builder().addInterceptor { throw IOException("no route") }.build() }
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
        compose.onNodeWithText("Eigene Regeln für Listen").performClick(); settle()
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

    /** What Android would keep for the page: it can lie on the phone longer than the page is open. */
    private var registry: SaveableStateRegistry? = null
    private fun signIn(row: String, others: Map<String, String>, section: @Composable (ServicesViewModel) -> Unit): ServicesViewModel {
        val model = ServicesViewModel(context)
        show { registry = LocalSaveableStateRegistry.current; section(model) }
        compose.onNode(hasClickAction() and hasText(row)).performClick(); settle()
        assertTrue("in no screenshot", ShadowDialog.getLatestDialog().window!!.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        others.forEach { (label, text) -> field(label).performTextReplacement(text) }
        field("Passwort").performTextReplacement("geheim-123"); settle()
        val saved = compose.runOnIdle { registry!!.performSave().toString() }
        others.values.forEach { assertTrue("$it in $saved", it in saved) }
        assertFalse("the password in $saved", "geheim-123" in saved)
        phone.emulateSavedInstanceStateRestore(); settle()
        (others + ("Passwort" to "••••••••••")).forEach { (label, text) -> assertEquals(text, field(label).fetchSemanticsNode().config[SemanticsProperties.EditableText].text) }
        return model
    }

    @Test fun thePasswordForSchoolIsKeptButNotSaved() {
        val model = signIn("Schule (Untis)", mapOf("Benutzername" to "beispiel")) { UntisSection(ServicesUiState(), it) }
        assertEquals("geheim-123", model.untisPassword)
        compose.onNodeWithText("Abbrechen").performClick(); settle()
        assertEquals("gone with the dialog", "", model.untisPassword)
    }

    @Test fun thePasswordForTasksIsKeptButNotSaved() {
        val model = signIn("Aufgaben (CalDAV)", mapOf("Adresse der Aufgabenliste (https://…)" to "https://example.org/dav", "Benutzername" to "beispiel")) { TasksSection(ServicesUiState(), it) }
        assertEquals("geheim-123", model.tasksPassword)
        compose.onNodeWithText("Abbrechen").performClick(); settle()
        assertEquals("gone with the dialog", "", model.tasksPassword)
    }
}
