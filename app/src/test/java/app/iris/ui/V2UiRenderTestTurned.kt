package app.iris.ui

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.After
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The phone is turned while something is written: the page is built anew from what was saved, and nothing is lost. The steps of a sequence are in [V2UiRenderTestSequence]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestTurned {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { MenuStage(compose, ApplicationProvider.getApplicationContext()) }
    private val phone by lazy { StateRestorationTester(compose) }
    @After fun clear() = stage.clear()

    private fun open(kind: EntryKind, tap: () -> Unit = { compose.onNodeWithTag("library-add").performClick() }) {
        stage.kind = kind
        phone.setContent { stage.Content() }; stage.settle()
        tap(); stage.settle()
    }
    private fun turn() { phone.emulateSavedInstanceStateRestore(); stage.settle() }
    private fun write(tag: String, text: String) { compose.onNodeWithTag(tag).performScrollTo().performTextReplacement(text) }
    private fun length(tag: String, text: String) { compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag))).performScrollTo().performTextReplacement(text) }
    private fun written(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    private fun saved(kind: EntryKind, until: (List<LocalEntry>) -> Boolean): List<LocalEntry> {
        compose.onNodeWithTag("entry-save").performClick()
        compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); until(stage.store.all(kind)) }
        return stage.store.all(kind)
    }

    @Test fun aReminderThatIsChanged() {
        val at = ZonedDateTime.now().plusDays(3).withHour(9).withMinute(30).withSecond(0).withNano(0)
        val before = LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Pflanzen gießen", dueAt = at.toInstant().toEpochMilli())
        stage.store.put(before)
        open(EntryKind.REMINDER) { compose.onNodeWithText("Pflanzen gießen").performClick() }
        write("entry-title", "Blumen gießen")
        compose.onNodeWithContentDescription("Mittwoch").performScrollTo().performClick()
        compose.onNodeWithTag("entry-time").performScrollTo().performClick(); stage.settle()
        compose.onNodeWithContentDescription("18", substring = true).performClick(); compose.onNodeWithText("OK").performClick(); stage.settle()
        turn()
        compose.onNodeWithContentDescription("Mittwoch").performScrollTo().assertIsOn()
        val after = saved(EntryKind.REMINDER) { it.single().title == "Blumen gießen" }.single()
        assertEquals("the same one, not a second", listOf("r", "days:3", before.createdAt), listOf(after.id, after.repeat, after.createdAt))
        assertEquals(LocalTime.of(18, 30), Instant.ofEpochMilli(after.dueAt!!).atZone(ZoneId.systemDefault()).toLocalTime())
    }

    @Test fun aSingleTimer() {
        open(EntryKind.TIMER)
        write("entry-title", "Tee"); length("duration-minutes", "7"); length("duration-seconds", "20")
        turn()
        val timer = saved(EntryKind.TIMER) { it.isNotEmpty() }.single()
        assertEquals("Tee" to 440_000L, timer.title to timer.durationMs)
    }

    @Test fun entriesOfAList() {
        open(EntryKind.LIST_ITEM)
        write("entry-list-name", "Baumarkt"); write("entry-title", "Dübel\nSchrauben")
        turn()
        assertEquals("Baumarkt", written("entry-list-name"))
        compose.onNodeWithTag("entry-save").performClick()
        compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); stage.lists.titles().size == 2 }
        assertEquals(listOf("Baumarkt" to "Dübel", "Baumarkt" to "Schrauben"), stage.lists.items().map { (list, item) -> list to item.title })
    }

    @Test fun aNote() {
        open(EntryKind.NOTE); until { stage.has("note-field") }
        write("note-field", "80 breit, 30 tief"); type("note-title", "Regal")
        turn()
        assertEquals("Regal" to "80 breit, 30 tief", written("note-title") to written("note-field"))
        // the first time for reading, the second for the list
        compose.onNodeWithContentDescription("Zurück").performClick(); until { stage.has("note-edit") }
        compose.onNodeWithContentDescription("Zurück").performClick(); until { stage.has("library-add") }; turn()
        assertTrue("closed stays closed", stage.has("library-add"))
        assertEquals("one note, not two", listOf("Regal" to "80 breit, 30 tief"), stage.notes.book.all().notes.map { it.title to it.text })
    }

    @Test fun theTitleGoesOnWhereItWas() {
        val id = stage.notes.add("80 breit").single(); stage.notes.shelf.write(id, "Regal", null, null)
        open(EntryKind.NOTE) { edit(id) }; until { stage.has("note-heading") }
        compose.onNodeWithTag("note-heading").performClick(); until { stage.has("note-title") }; compose.waitForIdle()
        val isFocused = SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)
        compose.onNodeWithTag("note-title").assert(isFocused); turn()
        until { stage.has("note-title") }; compose.onNodeWithTag("note-title").assert(isFocused)
        assertTrue("no bar for the text", !stage.has("format-bar"))
    }

    /** Also one that is far too long for the saved state of a page. */
    @Test fun aNoteThatIsChanged() {
        for (long in listOf("", "\n" + "Zeile um Zeile.\n".repeat(30_000))) {
            val id = stage.notes.add("80 breit$long").single()
            if (long.isEmpty()) open(EntryKind.NOTE) { edit(id) } else edit(id)
            until { compose.onAllNodesWithText("80 breit", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("80 breit", substring = true).performTouchInput { click(Offset(1f, 10f)) }; until { stage.has("note-field") }
            type("note-field", "Regal ")
            turn()
            assertTrue(written("note-field").startsWith("Regal 80 breit"))
            until { stage.notes.book.note(id)!!.text == "Regal 80 breit$long" }
            // a long text takes a moment until it can be read again
            compose.onNodeWithContentDescription("Zurück").performClick(); until { stage.has("note-edit") }
            compose.onNodeWithContentDescription("Zurück").performClick(); until { stage.has("library-add") }
            assertEquals("the same one, not a second", listOf(id), stage.notes.book.all().notes.map { it.id })
            stage.notes.clear()
        }
    }
    private fun type(tag: String, text: String) { compose.onNodeWithTag(tag).performTextInput(text); compose.waitForIdle() }
    private fun until(what: () -> Boolean) { compose.waitUntil(30_000) { compose.mainClock.advanceTimeBy(50); compose.waitForIdle(); what() }; compose.waitForIdle() }
    private fun edit(id: String) {
        until { stage.has("entry-$id") }; compose.onNodeWithTag("entry-$id").performClick(); until { stage.has("note-page") && !stage.has("library-add") }
    }
}
