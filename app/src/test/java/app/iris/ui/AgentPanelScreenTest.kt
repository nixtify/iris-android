package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.iris.today.DayNow
import app.iris.ui.ChatStage.Companion.NOTE
import app.iris.ui.preview.PanelPhase
import com.anisync.android.data.AppSettings
import com.anisync.android.overlay.OverlayScreen
import com.anisync.android.presentation.components.alert.ProvideToastManager
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.home.HomeScreen
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The panel in the real start screen and in the assistant window, with the whole app behind it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AgentPanelScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val stage = ChatStage()
    private var dark by mutableStateOf(false)
    private var fontScale by mutableFloatStateOf(1f)

    @Before fun setUp() = stage.open()
    @After fun tearDown() = stage.close()

    private fun show(overlay: Boolean = false, today: DayNow = TodayStage.day()) {
        val settings = AppSettings(stage.context)
        val toasts = ToastManager(stage.context)
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(darkTheme = dark, dynamicColor = false) {
                    ProvideToastManager(toasts) {
                        Surface { Box(Modifier.fillMaxSize()) { if (overlay) OverlayScreen(false, 1L, {}, stage.chat) else HomeScreen({}, {}, {}, {}, viewModel = stage.chat, today = today) } }
                    }
                }
            }
        }
        insets(0)
        settle()
    }
    /** The system bars, and a keyboard of [high] dp. */
    private fun insets(high: Int) {
        val dp = stage.context.resources.displayMetrics.density
        compose.runOnUiThread {
            val view = compose.activity.window.decorView
            ViewCompat.dispatchApplyWindowInsets(view, WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (24 * dp).toInt(), 0, 0)).setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (24 * dp).toInt()))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, (high * dp).toInt())).setVisible(WindowInsetsCompat.Type.ime(), high > 0).build())
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle() }
    private fun capture(name: String) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "panel-screen-$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun panel() = compose.onNodeWithTag("preview-panel")
    private fun panels() = compose.onAllNodesWithTag("preview-panel").fetchSemanticsNodes().size
    private fun place(text: String): Rect = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
    private fun panelPlace() = panel().fetchSemanticsNode().boundsInRoot
    private fun button(name: String) = compose.onNode(hasText(name).or(hasContentDescription(name)))
    private val request = "Lösch die Notiz mit dem Fahrradschloss"

    @Test fun askedInTheChat() {
        show()
        stage.model.says("Es ist kurz nach zwei."); stage.say("Wie spät ist es?")
        stage.asksToDelete(); settle()
        panel().assertIsDisplayed()
        assertTrue("the newest line stands above it", place(request).bottom <= panelPlace().top)
        compose.onNodeWithText(NOTE, substring = true).assertIsDisplayed()
        for (mode in listOf(false, true)) { compose.runOnUiThread { dark = mode }; settle(); capture(if (mode) "dark" else "light") }
        compose.runOnUiThread { dark = false }
        val open = panelPlace().height
        insets(300)
        assertTrue("the strip above the keyboard", panelPlace().height < open)
        assertTrue(place(request).bottom <= panelPlace().top)
        capture("keyboard")
        insets(0)
        assertEquals(open, panelPlace().height, 1f)
        stage.model.says("Ist gelöscht.")
        button("Bestätigen").performClick()
        assertEquals(PanelPhase.CONFIRMED, stage.phase)
        stage.until("it is done") { stage.panel == null }; stage.quiet(); settle()
        assertEquals(0, panels())
        compose.onNodeWithText("Ist gelöscht.").assertIsDisplayed()
        capture("done")
    }

    /** What the user looks at gives way to a question, and does not come back by itself. Going back closes it. */
    @Test fun aQuestionTakesThePlaceOfTheWholeDay() {
        show(today = V2UiRenderTestWholeDay.of(V2UiRenderTestWholeDay.Full))
        fun open() { compose.onNodeWithTag("today-whole").performClick(); settle(); panel().assertIsDisplayed() }
        open()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; settle()
        assertEquals(0, panels())
        compose.onNodeWithTag("today-toggle").performClick(); settle(); open()
        stage.asksToDelete(); settle()
        assertEquals(1, panels())
        compose.onNodeWithText(NOTE, substring = true).assertIsDisplayed()
        button("Abbrechen").performClick(); settle()
        assertEquals(0, panels())
    }

    /** Like a question: the whole day gives way to the choice, and is not over the answer to it. */
    @Test fun aChoiceClosesTheWholeDay() {
        show(today = V2UiRenderTestWholeDay.of(V2UiRenderTestWholeDay.Full))
        compose.onNodeWithTag("today-whole").performClick(); settle(); assertEquals(1, panels())
        stage.model.isUnreachable(); stage.say("Jacke in Musterhausen"); settle()
        assertTrue("there is a choice", stage.chat.suggestions.isNotEmpty())
        assertEquals(0, panels())
        compose.runOnUiThread { stage.chat.dismissSuggestions() }; settle()
        assertTrue(stage.chat.suggestions.isEmpty()); assertEquals(0, panels())
    }

    @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi")
    @Test fun onASmallScreenWithLargeType() {
        fontScale = 1.6f
        show(); stage.asksToDelete(); settle()
        for (high in listOf(0, 240)) {
            insets(high)
            listOf("Abbrechen", "Bestätigen").forEach { button(it).assertIsDisplayed() }
            capture("small-$high")
        }
        button("Abbrechen").performClick(); settle()
        assertEquals(0, panels())
    }

    /** An answer that is a choice between readings and the panel are never there together. */
    @Test fun suggestionsComeFirst() {
        show(); stage.asksToDelete(); settle()
        fun suggest(offers: List<app.iris.assistant.Clarifier.Offer>) = compose.runOnUiThread {
            (stage.chat.javaClass.getDeclaredField("answers").apply { isAccessible = true }.get(stage.chat) as app.iris.ui.chat.Answers).suggestions = offers
        }
        suggest(listOf(app.iris.assistant.Clarifier.Offer("a", "Timer", "Timer auf zehn Minuten"), app.iris.assistant.Clarifier.Offer("b", "Wecker", "Wecker um zehn")))
        settle(); assertEquals(0, panels()); capture("suggestions")
        suggest(emptyList()); settle(); assertEquals(1, panels())
    }

    @Test fun inTheAssistantWindow() {
        show(overlay = true)
        stage.model.says("Es ist kurz nach zwei."); stage.say("Wie spät ist es?")
        stage.asksToDelete(); settle()
        panel().assertIsDisplayed()
        assertTrue(place(request).bottom <= panelPlace().top)
        capture("overlay")
        insets(300); capture("overlay-keyboard")
        assertTrue(place(request).bottom <= panelPlace().top)
        insets(0)
        // out of sight for a moment, and back
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED).moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        settle(); assertEquals(PanelPhase.ASKED, stage.phase)
        button("Abbrechen").performClick(); settle()
        assertEquals(0, panels())
    }
}
