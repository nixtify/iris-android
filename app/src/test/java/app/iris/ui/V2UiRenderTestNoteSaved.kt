package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentDialog
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreWorkspace
import app.iris.local.EntryKind
import java.io.File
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
import org.robolectric.shadows.ShadowDialog

/** What is written on the page of a note is stored by itself, once, and never over what somebody else wrote. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w320dp-h700dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestNoteSaved {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { MenuStage(compose, ApplicationProvider.getApplicationContext()) }
    private val phone by lazy { StateRestorationTester(compose) }
    private val notes get() = stage.notes
    @After fun clear() = stage.clear()

    private fun open() { stage.clear(); stage.kind = EntryKind.NOTE; phone.setContent { stage.Content() }; stage.settle() }
    private fun new(text: String) { compose.onNodeWithTag("library-add").performClick(); until { stage.has("note-field") }; write(text) }
    private fun write(text: String) { compose.onNodeWithTag("note-field").performTextInput(text); compose.waitForIdle() }
    private fun written() = compose.onNodeWithTag("note-field").fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    private fun back() { compose.onNodeWithContentDescription("Zurück").performClick(); stage.settle() }
    /** Ends the writing. The text is read on another thread before it is shown. */
    private fun read() { back(); until { stage.has("note-page") && !stage.has("note-done") } }
    private fun edit(id: String) { until { stage.has("entry-$id") }; compose.onNodeWithTag("entry-$id").performClick(); until { stage.has("note-edit") }; compose.onNodeWithTag("note-edit").performClick(); until { stage.has("note-field") } }
    /** Back, while something is asked. */
    private fun notNow() { compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }; stage.settle() }
    private fun until(what: () -> Boolean) { compose.waitUntil(30_000) { compose.mainClock.advanceTimeBy(50); compose.waitForIdle(); what() }; compose.waitForIdle() }
    private fun closed() = until { stage.has("library-add") && !stage.has("note-page") }
    private fun isAsked() = compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
    private fun says() = compose.onNodeWithTag("note-state").fetchSemanticsNode().config[SemanticsProperties.Text].single().text
    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); compose.waitForIdle() }

    private fun capture(name: String, what: SemanticsMatcher = hasTestTag("library-window")) {
        val folder = File(System.getProperty("iris.screenshotDir")!!).apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { compose.onNode(what).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The store answers nobody while [what] runs. */
    private fun slowly(what: () -> Unit) {
        val held = CountDownLatch(1); val free = CountDownLatch(1)
        val busy = thread { synchronized(CoreWorkspace) { held.countDown(); free.await() } }
        held.await()
        try { what() } finally { free.countDown(); busy.join() }
    }

    @Test fun aSecondAfterTheLastLetterItIsStored() {
        open()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("library-add").performClick(); compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); stage.has("note-field") }
        compose.onNodeWithTag("note-field").performTextInput("Packliste")
        compose.mainClock.advanceTimeBy(300)
        assertEquals("Speichert …", says()); assertEquals(emptySet<String>(), notes.texts())
        compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); says() == "Gespeichert" }
        assertEquals(setOf("Packliste"), notes.texts())
        compose.mainClock.autoAdvance = true
        write(", Zelt"); until { notes.texts() == setOf("Packliste, Zelt") }
        capture("note-saved")
    }

    @Test fun twoTapsOnBackMakeOneNote() {
        open(); new("Packliste")
        read()
        compose.onNodeWithContentDescription("Zurück").performTouchInput { down(center); up(); advanceEventTime(90); down(center); up() }
        closed()
        assertEquals(listOf("Packliste"), notes.book.all().notes.map { it.text })
    }

    @Test fun aNewPageWithNothingOnItClosesAtOnce() {
        open(); new(""); back(); closed()
        assertEquals(emptySet<String>(), notes.texts())
    }

    @Test fun turningWhileItIsStoredMakesOneNote() {
        open(); new("Packliste"); read()
        slowly { compose.onNodeWithContentDescription("Zurück").performClick(); phone.emulateSavedInstanceStateRestore(); compose.mainClock.advanceTimeBy(500) }
        closed()
        assertEquals(1, notes.book.all().notes.size)
        // and the next page is one of its own
        new("Zelt"); read(); back(); closed()
        assertEquals(setOf("Packliste", "Zelt"), notes.texts())
    }

    @Test fun whatCannotBeStoredIsSaidAndAskedAbout() {
        open(); val id = notes.add("Zelt").single(); edit(id)
        notes.locked {
            write(", Lampe"); until { stage.has("note-failed") }
            capture("note-failed")
            read(); back(); until { isAsked() }; stage.settle()
            capture("note-leave", isDialog())
            // a turn does not answer it
            phone.emulateSavedInstanceStateRestore(); stage.settle(); assertTrue(isAsked())
            notNow(); assertFalse(isAsked()); assertTrue(stage.has("note-page"))
        }
        tap("Erneut"); until { !stage.has("note-failed") }
        assertEquals(setOf("Zelt, Lampe", "Alte Notiz"), notes.texts())
    }

    @Test fun whatIrisChangesMeanwhileIsNotOverwrittenUnasked() {
        open()
        val id = notes.add("Einkauf\nBrot").single()
        edit(id); write("\nEier"); until { notes.texts() == setOf("Einkauf\nBrot\nEier") }
        notes.save(notes.book.note(id), null, "", "Einkauf\nBrot\nMilch"); until { stage.has("note-notice") }
        capture("note-changed")
        compose.onNodeWithTag("note-field").assert(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true))
        write(", Reis"); phone.emulateSavedInstanceStateRestore(); stage.settle()
        assertEquals("Einkauf\nBrot\nEier, Reis", written()); assertEquals(setOf("Einkauf\nBrot\nMilch"), notes.texts())
        tap("Meine behalten"); until { notes.texts() == setOf("Einkauf\nBrot\nEier, Reis") }
        capture("note-kept")
        tap("Rückgängig"); until { notes.texts() == setOf("Einkauf\nBrot\nMilch") }
        compose.onNodeWithText("Brot\nMilch", substring = true).assertIsDisplayed()
        tap("Wiederherstellen"); until { notes.texts() == setOf("Einkauf\nBrot\nEier, Reis") }
        back(); closed()
        assertEquals(listOf(id), notes.book.all().notes.map { it.id })
    }

    @Test fun theNewVersionTakesThePlaceOfTheOwnOne() {
        open(); val id = notes.add("Einkauf").single(); edit(id)
        notes.save(notes.book.note(id), null, "", "Einkauf\nMilch"); until { stage.has("note-notice") }
        tap("Neue laden"); until { !stage.has("note-notice") && stage.has("note-edit") }
        compose.onNodeWithText("Einkauf\nMilch").assertIsDisplayed()
        back(); closed()
    }

    @Test fun aDeletedNoteIsMadeAgainOrClosed() {
        open(); edit(notes.add("Zelt").single())
        notes.shelf.delete(notes.book.all().notes.map { it.id }.toSet()); until { stage.has("note-notice") }
        capture("note-deleted")
        tap("Wiederherstellen"); until { !stage.has("note-notice") }
        assertEquals(setOf("Zelt"), notes.texts())
        notes.shelf.delete(notes.book.all().notes.map { it.id }.toSet()); until { stage.has("note-notice") }
        tap("Schließen"); closed()
        assertEquals(emptySet<String>(), notes.texts())
    }

    @Test fun closingADeletedNoteAsksForWhatIsNotStored() {
        open(); edit(notes.add("Zelt").single())
        notes.shelf.delete(notes.book.all().notes.map { it.id }.toSet()); until { stage.has("note-notice") }
        write(", Lampe"); tap("Schließen"); until { isAsked() }
        compose.onNodeWithTag("leave-save").performClick(); closed()
        assertEquals(setOf("Zelt, Lampe"), notes.texts())
    }

    @Test fun savingOnTheWayOutSaysThatItReplacesTheNewVersion() {
        open(); val id = notes.add("Zelt").single(); edit(id)
        write(", Lampe"); notes.save(notes.book.note(id), null, "", "Zelt, Kocher"); until { stage.has("note-notice") }
        read(); back(); until { isAsked() }; stage.settle()
        capture("note-leave-changed", isDialog())
        compose.onNodeWithText("neuen Fassung", substring = true).assertIsDisplayed()
        notNow(); assertTrue(stage.has("note-page"))
    }

    @Test fun aTitleIsCutBetweenWholeCharacters() {
        open(); new("Zelt"); compose.onNodeWithTag("note-title").performTextInput("🏕".repeat(201)); read(); back(); closed()
        assertEquals("🏕".repeat(200), notes.book.all().notes.single().title)
    }
}
