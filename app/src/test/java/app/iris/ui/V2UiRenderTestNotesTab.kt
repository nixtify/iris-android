package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.notes.NoteFixtures
import java.io.File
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

/** The notes on their page: over the core's store, changed by hand and taken back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestNotesTab {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val notes = NoteFixtures(context)
    private val stage by lazy { MenuStage(compose, context) }

    @Before fun empty() = notes.clear()
    @After fun leave() = notes.clear()

    private fun show() { stage.show(EntryKind.NOTE); until { stage.has("library-content-ready") } }
    /** An open note that cannot be changed has nothing to save, so there is nothing for the stage to settle on. */
    private fun until(settled: Boolean = true, what: () -> Boolean) { compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); what() }; if (settled) stage.settle() }
    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    private fun open(title: String) { tap(title); until { stage.has("entry-save") } }
    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); compose.waitForIdle() }
    private fun capture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "notes-tab-$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun aNoteIsWrittenNamedAndChanged() {
        show()
        assertTrue(shown("Noch keine Notizen"))
        compose.onNodeWithTag("library-add").performClick(); stage.settle()
        compose.onNodeWithTag("entry-title").performTextInput("Packliste\nZelt, Lampe")
        capture("editor")
        compose.onNodeWithTag("entry-save").performClick()
        until { shown("Packliste") }
        assertTrue(shown("Zelt, Lampe"))
        open("Packliste")
        assertTrue("no title of its own, so the field is empty", shown("Titel (freiwillig)"))
        compose.onNodeWithTag("note-title").performTextInput("Urlaub")
        compose.onNodeWithTag("entry-save").performClick()
        until { stage.has("library-content-ready") && shown("Urlaub") }
        val note = notes.book.all().notes.single()
        assertEquals("Urlaub" to "Packliste\nZelt, Lampe", note.title to note.text)
        capture("list")
    }

    @Test fun aNewNoteGoesIntoTheOpenFolderAndCanBePinned() {
        notes.shelf.create(null, "Schule"); notes.add("Packliste")
        show()
        tap("Schule"); until { shown("Hier ist noch nichts") }
        compose.onNodeWithTag("library-add").performClick(); until { stage.has("entry-save") }
        compose.onNodeWithTag("entry-title").performTextInput("Termine")
        compose.onNodeWithTag("entry-save").performClick(); until { stage.has("library-content-ready") && !stage.has("entry-save") && shown("Termine") }
        assertEquals("still in the folder", "Schule", compose.onNodeWithTag("page-title").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text)
        open("Termine")
        compose.onNodeWithTag("note-title").performTextInput("Klasse 10")
        compose.onNodeWithTag("note-pin").performClick()
        until { notes.book.all().notes.first { it.text == "Termine" }.pinned }
        capture("pinned")
        // what was being written is still there
        assertTrue(shown("Klasse 10"))
        compose.onNodeWithTag("entry-save").performClick(); until { shown("Klasse 10") && stage.has("library-content-ready") }
        compose.onNodeWithContentDescription("Angepinnt", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("page-back").performClick(); until { shown("Packliste") }
    }

    @Test fun turningThePhoneKeepsTheFolder() {
        notes.shelf.create(null, "Schule"); val school = notes.shelf.folders().single().id
        notes.book.save(null, school, "", "Termine")
        val phone = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        stage.kind = EntryKind.NOTE
        phone.setContent { stage.Content() }
        until { stage.has("library-content-ready") }; tap("Schule"); until { shown("Termine") }
        phone.emulateSavedInstanceStateRestore(); until { shown("Termine") }
        assertFalse(shown("Schule") && shown("1 Notiz") && stage.has("library-tabs"))
        // and a note that is being written goes where it was begun
        compose.onNodeWithTag("library-add").performClick(); until { stage.has("entry-save") }
        compose.onNodeWithTag("entry-title").performTextInput("Hausaufgaben")
        phone.emulateSavedInstanceStateRestore(); until { shown("Hausaufgaben") && stage.has("entry-save") }
        compose.onNodeWithTag("entry-save").performClick(); until { stage.has("library-content-ready") && !stage.has("entry-save") }
        assertEquals(listOf("Hausaufgaben", "Termine"), notes.shelf.folder(school)!!.notes.map { it.name }.sorted())
    }

    @Test fun theFolderForNotesWithoutAPlaceIsEmptied() {
        notes.old("a", "Alt"); notes.old("b", "Auch alt")
        show(); tap("Eingang"); until { shown("Auch alt") }
        compose.onNodeWithContentDescription("Mehr").performClick(); until { shown("Löschen") }; tap("Löschen")
        until { shown("„Eingang“ leeren?") }; assertTrue(shown("„Eingang“ selbst bleibt, dort landen Notizen ohne Ordner."))
        compose.onNode(androidx.compose.ui.test.isDialog()).captureToImage().asAndroidBitmap().let { shot -> File(System.getProperty("iris.screenshotDir")!!, "notes-tab-empty-inbox.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        compose.onNode(hasText("Löschen") and androidx.compose.ui.test.hasClickAction()).performClick()
        until { shown("2 Notizen gelöscht") && shown("Hier ist noch nichts") }
        assertEquals("Eingang", notes.shelf.folders().single().name)
    }

    @Test fun aTitleThatCannotBeKeepsWhatWasWritten() {
        show()
        compose.onNodeWithTag("library-add").performClick(); stage.settle()
        compose.onNodeWithTag("entry-save").performClick(); stage.settle()
        assertTrue(shown("Bitte gib einen Text ein."))
        compose.onNodeWithTag("entry-title").performTextInput("Zelt")
        compose.onNodeWithTag("note-title").performTextInput("x".repeat(201))
        compose.onNodeWithTag("entry-save").performClick()
        until { shown("Der Titel darf höchstens 200 Zeichen haben.") }
        assertTrue(shown("Zelt"))
        compose.onNodeWithTag("note-title").performTextReplacement("Kurz")
        compose.onNodeWithTag("entry-save").performClick()
        until { shown("Kurz") }
    }

    @Test fun deletingIsTakenBackAndThatToo() {
        notes.add("Packliste\nZelt, Lampe", "Geschenkideen\nPuzzle")
        show(); open("Packliste")
        compose.onNodeWithTag("entry-editor").assertExists()
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Eintrag löschen")).performClick()
        until { shown("Rückgängig") }
        assertFalse(shown("Packliste"))
        tap("Rückgängig"); until { shown("Zurückgenommen") && shown("Packliste") }
        capture("undone")
        tap("Wiederherstellen"); until { shown("Rückgängig") }
        assertEquals(setOf("Geschenkideen\nPuzzle"), notes.texts())
    }

    /** Another hand at work: the page follows it, and says so when it is too late to take something back. */
    @Test fun whatChangesElsewhereIsShownAtOnce() {
        show()
        notes.add("Von Iris notiert")
        until { shown("Von Iris notiert") }
    }

    @Test fun oldNotesThatCannotMoveAreShownButNotChanged() {
        notes.old("a", "Packliste\nZelt, Lampe"); notes.old("b", "Geschenkideen\nPuzzle")
        notes.stuck {
            show()
            assertTrue(shown("Packliste") && shown("Geschenkideen"))
            assertTrue(stage.has("notes-access"))
            assertEquals(0, compose.onAllNodesWithTag("library-add").fetchSemanticsNodes().size)
            capture("read-only")
            tap("Packliste"); until(settled = false) { shown("Packliste\nZelt, Lampe") }
            assertEquals(0, compose.onAllNodesWithTag("entry-save").fetchSemanticsNodes().size)
        }
    }

    @Test fun aStoreThatDoesNotOpenIsNotNoNotes() {
        CoreBridge.reset(); File(context.filesDir, "core").writeText("")
        show()
        assertTrue(shown("Notizen lassen sich nicht öffnen"))
        assertFalse(shown("Noch keine Notizen") || shown("0 Einträge"))
        capture("closed")
        File(context.filesDir, "core").delete()
    }
}
