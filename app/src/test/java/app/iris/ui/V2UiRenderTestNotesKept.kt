package app.iris.ui

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreWorkspace
import app.iris.local.EntryKind
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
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

/** The page of the notes stays as it stands when the phone is turned, when a hit was opened, and when the store takes its time. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestNotesKept {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { MenuStage(compose, ApplicationProvider.getApplicationContext()) }
    private val phone by lazy { StateRestorationTester(compose) }
    @After fun clear() = stage.clear()

    private fun open(vararg texts: String) { stage.clear(); stage.notes.add(*texts); stage.kind = EntryKind.NOTE; phone.setContent { stage.Content() }; stage.settle() }
    /** Also for the search, which has no list of notes that [MenuStage.settle] could wait for. */
    private fun rest() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle() }
    private fun turn() { phone.emulateSavedInstanceStateRestore(); rest() }
    private fun line(text: String): SemanticsNodeInteraction = compose.onNodeWithText(text)
    private fun menu(button: String) { compose.onNodeWithContentDescription(button).performClick(); rest() }
    private fun shows(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    private fun until(what: () -> Boolean) { compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); what() }; compose.waitForIdle() }

    /** The store answers nobody while [what] runs. */
    private fun slowly(what: () -> Unit) {
        val held = CountDownLatch(1); val free = CountDownLatch(1)
        val busy = thread { synchronized(CoreWorkspace) { held.countDown(); free.await() } }
        held.await()
        try { what() } finally { free.countDown(); busy.join() }
    }

    @Test fun turningKeepsThePlaceInTheList() {
        open(*Array(60) { "Notiz $it" })
        compose.onNodeWithTag("folder-list").performScrollToIndex(40); rest()
        fun shown() = (0 until 60).filter { shows("Notiz $it") }
        val before = shown(); turn()
        assertEquals(before, shown())
    }

    @Test fun turningKeepsTheSearch() {
        open("Milchreis", "Zelt")
        menu("Suchen"); compose.onNodeWithTag("search-field").performTextInput("milch"); until { shows("Milchreis") }
        turn()
        compose.onNode(hasTestTag("search-field") and hasText("milch")).assertIsDisplayed(); assertTrue(shows("Milchreis"))
    }

    @Test fun turningKeepsAWindowWithWhatWasTyped() {
        open("Zelt")
        menu("Mehr"); compose.onNodeWithText("Neuer Ordner").performClick(); rest()
        compose.onNodeWithTag("name-field").performTextInput("Schule")
        turn()
        compose.onNodeWithTag("finish").performClick(); until { shows("Schule") && !stage.has("name-field") }
        assertEquals(listOf("Schule"), stage.notes.shelf.folders().map { it.name })
    }

    @Test fun turningKeepsWhatIsSelected() {
        open("Zelt", "Lampe")
        line("Zelt").performTouchInput { longClick() }; rest()
        turn()
        compose.onNodeWithContentDescription("Löschen").performClick(); until { !shows("Zelt") }
        assertEquals(setOf("Lampe"), stage.notes.texts())
    }

    /** Also when the phone is turned before the store has answered. */
    @Test fun turningKeepsUndo() {
        open("Zelt")
        slowly { line("Zelt").performTouchInput { swipeLeft() }; compose.mainClock.advanceTimeBy(500); phone.emulateSavedInstanceStateRestore() }
        until { shows("Rückgängig") }
        turn()
        compose.onNodeWithText("Rückgängig").performClick(); until { stage.notes.texts() == setOf("Zelt") }
    }

    @Test fun aNoteThatWasReadLateReplacesNothing() {
        open("Alt")
        slowly {
            line("Alt").performClick(); compose.mainClock.advanceTimeBy(100)
            compose.onNodeWithTag("library-add").performClick(); compose.mainClock.advanceTimeBy(500); until { stage.has("note-field") }
            compose.onNodeWithTag("note-field").performTextInput("Neu")
        }
        repeat(20) { compose.mainClock.advanceTimeBy(50); Thread.sleep(10); compose.waitForIdle() }
        compose.onNode(hasTestTag("note-field") and hasText("Neu")).assertIsDisplayed()
    }

    @Test fun backFromAHitTheSearchIsWhereItWas() {
        open(*Array(45) { "Serie $it\nText" })
        menu("Suchen"); compose.onNodeWithTag("search-field").performTextInput("Serie"); until { shows("Serie 44") || shows("Serie 0") }
        compose.onNodeWithTag("search-hits").performScrollToIndex(30); rest()
        val hit = hasText("Serie", substring = true) and hasClickAction() and !hasTestTag("search-field")
        fun hits() = compose.onAllNodes(hit).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.config.getOrNull(SemanticsProperties.Text).toString() }
        val before = hits()
        compose.onAllNodes(hit)[2].performClick(); until { stage.has("note-page") }; rest()
        compose.onNodeWithContentDescription("Zurück").performClick(); rest()
        assertEquals(before, hits())
        assertFalse("no keyboard over them", compose.onNodeWithTag("search-field").fetchSemanticsNode().config[SemanticsProperties.Focused])
    }

    @Test fun theButtonForANewNoteHasAName() {
        open("Zelt")
        compose.onNode(hasTestTag("library-add") and hasClickAction()).fetchSemanticsNode().config.let { assertEquals(listOf("Neue Notiz"), it.getOrNull(SemanticsProperties.ContentDescription)) }
    }

    /** As high as what is left beside the keyboard in landscape. */
    @Test @Config(qualifiers = "de-rDE-w640dp-h200dp-land-xhdpi") fun tagsCanBeStoredBesideTheKeyboard() {
        stage.fontScale = 1.3f; open("Zelt")
        line("Zelt").performTouchInput { longClick() }; rest()
        menu("Schlagworte"); until { stage.has("finish") }; rest()
        compose.onNodeWithTag("finish").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("name-field").performTextInput("Urlaub"); compose.onNodeWithTag("finish").performClick()
        until { stage.notes.book.all().notes.single().tags == listOf("Urlaub") }
    }
}
