package app.iris.ui

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import app.iris.local.EntryKind.LIST_ITEM
import app.iris.local.EntryKind.NOTE
import app.iris.local.EntryKind.REMINDER
import app.iris.local.EntryKind.TIMER
import com.anisync.android.R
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

private const val OPEN = 128f
private const val BAR = 64f

/** The menus' header gives way to the list, the tabs stay, and every page keeps its place. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestMenus {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val stage by lazy { MenuStage(compose, context) }
    @After fun clear() = stage.clear()

    private val header get() = stage.bottom("library-header")
    private fun title() = compose.onNodeWithTag("page-title").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.single()?.text

    @Test fun theHeaderClosesWithTheListAndTheTabsStay() {
        stage.fill(); stage.show(REMINDER)
        assertEquals(OPEN, header, .5f)
        assertTrue(stage.has("page-summary"))
        stage.drag(-300f)
        assertEquals(BAR, header, .5f)
        assertEquals(BAR, stage.top("library-tabs"), .5f)
        assertFalse(stage.has("page-summary"))
        compose.onNodeWithTag("page-title").assertIsDisplayed()
        assertEquals("Erinnerungen", title())
        // Reading back leaves the room to the list until its start is there.
        stage.drag(100f)
        assertEquals(BAR, header, .5f)
        stage.drag(500f)
        assertEquals(OPEN, header, .5f)
        compose.onNodeWithContentDescription(context.getString(R.string.local_back)).performClick()
        assertEquals(1, stage.left)
    }

    @Test fun aPageThatIsScrolledClosesTheHeaderAndOneAtItsStartLeavesIt() {
        stage.fill(); stage.show(LIST_ITEM)
        stage.tab(NOTE)
        assertEquals(OPEN, header, .5f)
        stage.drag(-300f)
        val note = stage.top("entry-NOTE-6")
        // At the start: the bar stays a bar.
        stage.tab(LIST_ITEM)
        assertEquals("Aufgaben", title())
        assertEquals(BAR, header, .5f)
        // Where it was left, from the first moment and without rows rising into place.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("library-tab-NOTE").performClick()
        compose.mainClock.advanceTimeBy(64)
        assertEquals(note, stage.top("entry-NOTE-6"), .5f)
        compose.mainClock.autoAdvance = true
        stage.settle()
        // Further down: closed, also when it was open.
        stage.tab(LIST_ITEM)
        stage.drag(100f)
        assertEquals(OPEN, header, .5f)
        stage.tab(NOTE)
        assertEquals(BAR, header, .5f)
        assertEquals(note, stage.top("entry-NOTE-6"), .5f)
    }

    /** Name and header move as one while the page changes and the header closes at the same time. */
    @Test fun theNameKeepsToTheHeaderWhileThePagesChange() {
        stage.fill(); stage.show(NOTE)
        stage.drag(-300f)
        fun name() = compose.onAllNodesWithText("Notizen").fetchSemanticsNodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == "page-title" }.boundsInRoot.center.y / compose.density.density
        val bar = name()
        stage.tab(LIST_ITEM); stage.drag(100f)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("library-tab-NOTE").performClick()
        repeat(40) {
            compose.mainClock.advanceTimeByFrame()
            val left = header - BAR
            assertTrue("With $left dp to go the name is at ${name()} dp, in the bar it is at $bar", name() - bar in -.5f..left + .5f)
        }
        compose.mainClock.autoAdvance = true
    }

    /** The list that was left still runs up to its start, but it is no longer the one under the header. */
    @Test fun aFlingOnThePageThatWasLeftDoesNotOpenTheHeader() {
        stage.fill(REMINDER, TIMER, each = 40); stage.show(TIMER)
        stage.drag(-300f); stage.tab(REMINDER); repeat(3) { stage.drag(-300f) }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("library-window").performTouchInput { down(center); repeat(6) { moveBy(Offset(0f, 120f), 8) }; up() }
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithTag("library-tab-TIMER").performClick()
        repeat(200) { compose.mainClock.advanceTimeByFrame(); assertEquals(BAR, header, .5f) }
        compose.mainClock.autoAdvance = true
    }

    @Test fun theEditorGivesBackThePageAsItWas() {
        stage.fill(); stage.show(NOTE)
        stage.drag(-300f)
        val before = stage.top("entry-NOTE-6")
        stage.edit("entry-NOTE-6")
        assertTrue(stage.has("entry-save"))
        compose.onNodeWithContentDescription(context.getString(R.string.local_back)).performClick(); stage.settle()
        assertEquals("Notizen", title())
        assertEquals(BAR, header, .5f)
        assertEquals(before, stage.top("entry-NOTE-6"), .5f)
    }

    @Test fun turningThePhoneKeepsThePageAndItsHeader() {
        stage.fill()
        val phone = StateRestorationTester(compose)
        stage.kind = REMINDER
        phone.setContent { stage.Content() }
        stage.settle(); stage.tab(TIMER); stage.drag(-300f)
        phone.emulateSavedInstanceStateRestore(); stage.settle()
        assertEquals("Timer", title())
        assertEquals(BAR, header, .5f)
        stage.tab(REMINDER)
        assertEquals(BAR, header, .5f)
        stage.tab(TIMER)
        assertEquals(BAR, header, .5f)
    }

    @Test fun aSwipeDeletesAndUndoBringsItBack() {
        stage.fill(); stage.show(REMINDER)
        stage.drag(-300f)
        val before = stage.top("entry-REMINDER-6")
        compose.onNodeWithTag("entry-REMINDER-6").performTouchInput { down(center); moveBy(Offset(-width * .8f, 0f), 300); up() }
        // what is stored comes first, and the page reads it a moment later
        compose.waitUntil(5_000) { stage.store.get("REMINDER-6") == null && !stage.has("entry-REMINDER-6") }
        assertEquals(BAR, header, .5f)
        compose.onNodeWithText(context.getString(R.string.local_undo)).performClick()
        compose.waitUntil(5_000) { stage.store.get("REMINDER-6") != null && stage.has("entry-REMINDER-6") }
        stage.settle()
        assertEquals(before, stage.top("entry-REMINDER-6"), .5f)
    }

    @Test fun theLastEntryCanBeReadAboveTheAddButton() {
        stage.fill()
        fun ends(page: Any, last: String, below: String) {
            repeat(12) { stage.drag(-350f) }
            assertTrue("$page ends at ${stage.bottom(last)}, what lies on it starts at ${stage.top(below)}", stage.bottom(last) <= stage.top(below))
        }
        stage.show(NOTE); ends(NOTE, "entry-NOTE-13", "library-add")
        stage.change { kind = TIMER }; ends(TIMER, "timer-TIMER-13", "library-add")
        // a list has a field for new items where the other pages have their button
        stage.change { kind = LIST_ITEM }
        val list = stage.listId("Einkauf")
        compose.onNodeWithTag("list-$list").performClick()
        compose.waitUntil(10_000) { stage.has("task-list") }; stage.settle()
        // what is done lies folded at the end
        ends("The list", "section-done", "add-field")
    }

    /** With nothing to scroll the header still follows the finger, and comes back. */
    @Test fun anEmptyPageClosesAndOpensToo() {
        stage.show(LIST_ITEM)
        stage.drag(-150f)
        assertEquals(BAR, header, .5f)
        stage.drag(150f)
        assertEquals(OPEN, header, .5f)
    }
}
