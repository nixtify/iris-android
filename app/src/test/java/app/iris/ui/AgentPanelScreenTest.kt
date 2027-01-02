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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.iris.draft.RebuildNotice
import app.iris.notes.CoreShelf
import app.iris.ui.ChatStage.Companion.NOTE
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import app.iris.ui.preview.PanelPhase
import com.anisync.android.data.AppSettings
import com.anisync.android.overlay.OverlayScreen
import com.anisync.android.presentation.components.alert.ProvideToastManager
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.home.HomeScreen
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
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
    private var level by mutableStateOf(MotionLevel.FULL)

    @Before fun setUp() = stage.open()
    @After fun tearDown() = stage.close()

    private fun show(overlay: Boolean = false) {
        val settings = AppSettings(stage.context)
        val toasts = ToastManager(stage.context)
        compose.setContent {
            CompositionLocalProvider(LocalMotionLevel provides level, LocalAppSettings provides settings, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(darkTheme = dark, dynamicColor = false) {
                    ProvideToastManager(toasts) {
                        Surface { Box(Modifier.fillMaxSize()) { if (overlay) OverlayScreen(false, 1L, {}, stage.chat) else HomeScreen({}, {}, {}, {}, viewModel = stage.chat, today = TodayStage.day()) } }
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
    private val request = "Lösch die Erinnerung mit dem Fahrradschloss"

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

    /**
     * A rebuild of notes from the question over the yes to taking it back. With iris.only=film every step is written frame by frame,
     * with animations removed too.
     */
    @Test fun aRebuildUntilItsUndo() = rebuild(MotionLevel.FULL)

    @Test fun aRebuildWithAnimationsRemoved() = rebuild(MotionLevel.REDUCED)

    private fun rebuild(motion: MotionLevel) {
        level = motion
        val film = System.getProperty("iris.only") == "film"
        val name = if (motion == MotionLevel.REDUCED) "rebuild-reduced" else "rebuild"
        var frame = 0
        fun step(still: String) {
            if (film) repeat(30) {
                ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); compose.mainClock.advanceTimeBy(50)
                capture("film/$name-%04d".format(frame++))
            } else settle()
            capture("$name-$still")
        }
        val titles = listOf("Apfelkuchen", "Brotteig", "Linsensuppe", "Pfannkuchen")
        stage.shelf.add(*titles.toTypedArray())
        CoreShelf(stage.context).create(null, "Rezepte")
        show()
        compose.mainClock.autoAdvance = !film
        stage.model.calls(*titles.map { "note_move" to stage.shelf.named(it).put("folder", "Rezepte") }.toTypedArray())
        stage.model.says("So würde ich sie sortieren. Passt das?")
        stage.say("Räum meine Notizen auf"); step("asked")
        compose.onNodeWithTag("preview-content").assertIsDisplayed()
        stage.model.says("Fertig.")
        button("Bestätigen").performClick()
        stage.until("it is done") { stage.panel == null }; stage.quiet(); step("kept")
        compose.onNodeWithTag("rebuilt", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Rückgängig").performClick()
        val kept = stage.chat.lines.firstNotNullOf { it.rebuilt } as RebuildNotice.Kept
        stage.until("it is back") { kept.state == RebuildNotice.Kept.State.UNDONE }; step("undone")
        compose.onNodeWithText("Änderungen zurückgenommen").assertIsDisplayed()
    }

    /** With the keyboard open there is only room for signs: what goes is marked, and a screen reader says it in words. */
    @Test fun aDeletedNoteInTheStrip() {
        stage.shelf.add("Apfelkuchen")
        show()
        stage.model.calls("note_delete" to stage.shelf.named("Apfelkuchen")); stage.model.says("Soll sie weg?")
        stage.say("Lösch die Notiz Apfelkuchen"); settle()
        insets(300); capture("strip-delete")
        compose.onNodeWithContentDescription("löscht 1 Notiz").assertIsDisplayed()
    }

    /** The strip offers what the open panel does: not another yes to what does not fit any more. */
    @Test fun whatIsInTheWayInTheStrip() {
        val titles = listOf("Apfelkuchen", "Brotteig", "Linsensuppe", "Pfannkuchen")
        stage.shelf.add(*titles.toTypedArray())
        val shelf = CoreShelf(stage.context)
        shelf.create(null, "Rezepte"); shelf.create(null, "Alt")
        show()
        stage.model.calls(*titles.map { "note_move" to stage.shelf.named(it).put("folder", "Rezepte") }.toTypedArray()); stage.model.says("Passt das?")
        stage.say("Räum meine Notizen auf"); settle()
        shelf.move(setOf(stage.shelf.book.all().notes.single { it.title == "Apfelkuchen" }.id), shelf.folder(null)!!.folders.single { it.name == "Alt" }.id)
        button("Bestätigen").performClick()
        stage.until("it is named") { stage.panel?.conflicts != null }; stage.quiet(); settle()
        insets(300); capture("strip-blocked")
        compose.onNodeWithContentDescription("Neu vorschlagen lassen").assertIsDisplayed()
        compose.onNodeWithContentDescription("Verwerfen").assertIsDisplayed()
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
