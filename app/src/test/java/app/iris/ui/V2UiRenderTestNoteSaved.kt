package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentDialog
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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

/** What is written on the page of a note is stored once and as it was written, or somebody says that it shall not be. */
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
    private fun new(text: String) { compose.onNodeWithTag("library-add").performClick(); until { stage.has("entry-save") }; stage.settle(); write(text) }
    private fun write(text: String) = compose.onNodeWithTag("entry-title").performTextInput(text)
    private fun written() = compose.onNodeWithTag("entry-title").fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    private fun save() { compose.onNodeWithTag("entry-save").performClick() }
    private fun back() { compose.onNodeWithContentDescription("Zurück").performClick(); stage.settle() }
    private fun edit(id: String) { until { stage.has("entry-$id") }; compose.onNodeWithTag("entry-$id").performClick(); until { stage.has("entry-save") }; stage.settle() }
    /** Back, while something is asked. */
    private fun notNow() { compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }; stage.settle() }
    private fun until(what: () -> Boolean) { compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); what() }; compose.waitForIdle() }
    private fun closed() = until { stage.has("library-add") && !stage.has("entry-save") }
    private fun isAsked() = compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()

    private fun capture(name: String, what: SemanticsMatcher) {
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

    @Test fun twoTapsMakeOneNote() {
        open(); new("Packliste")
        compose.onNodeWithTag("entry-save").performTouchInput { down(center); up(); advanceEventTime(90); down(center); up() }
        closed()
        assertEquals(1, notes.book.all().notes.size)
    }

    /** What is typed after the tap could not be stored any more, so the page does not take it, and stays until the answer is there. */
    @Test fun whileTheStoreIsSlowThePageWaits() {
        open(); new("Packliste")
        slowly {
            save(); compose.mainClock.advanceTimeBy(1000)
            write(" Zelt"); save(); compose.onNodeWithContentDescription("Zurück").performClick(); compose.mainClock.advanceTimeBy(1000)
            assertEquals("Packliste", written())
            capture("note-saving", hasTestTag("library-window"))
            assertFalse(isAsked())
        }
        closed()
        assertEquals(listOf("Packliste"), notes.book.all().notes.map { it.text })
    }

    @Test fun turningWhileItIsStoredMakesOneNote() {
        open(); new("Packliste")
        slowly { save(); phone.emulateSavedInstanceStateRestore(); compose.mainClock.advanceTimeBy(500) }
        closed()
        assertEquals(1, notes.book.all().notes.size)
        // and the next page is one of its own
        new("Zelt"); save(); closed()
        assertEquals(setOf("Packliste", "Zelt"), notes.texts())
    }

    @Test fun leavingAsksForWhatIsNotStored() {
        open(); new("Packliste")
        back()
        capture("note-leave", isDialog())
        // a turn does not answer it
        phone.emulateSavedInstanceStateRestore(); stage.settle()
        assertTrue(isAsked())
        notNow()
        assertFalse(isAsked()); assertEquals("Packliste", written())
        back(); compose.onNodeWithTag("leave-save").performClick(); closed()
        assertEquals(setOf("Packliste"), notes.texts())
        new("Zelt"); back(); compose.onNodeWithTag("leave-drop").performClick()
        // at once again: the page that leaves is not the one that opens
        until { stage.has("library-add") }; compose.onNodeWithTag("library-add").performClick(); stage.settle()
        assertEquals("", written())
        back(); assertFalse("nothing on it, nothing to ask", isAsked()); closed()
        assertEquals(setOf("Packliste"), notes.texts())
    }

    @Test fun whatWasChangedMeanwhileIsNotOverwrittenUnasked() {
        open()
        val id = notes.add("Einkauf\nBrot").single()
        edit(id)
        notes.book.save(notes.book.all().notes.single(), null, "", "Einkauf\nBrot\nMilch")
        compose.onNodeWithTag("entry-title").performTextReplacement("Einkauf\nBrot\nEier")
        save(); until { isAsked() }; stage.settle()
        capture("note-changed", isDialog())
        phone.emulateSavedInstanceStateRestore(); stage.settle()
        compose.onNode(hasText("Milch", substring = true)).assertIsDisplayed()
        notNow()
        assertEquals("Einkauf\nBrot\nEier", written()); assertEquals(setOf("Einkauf\nBrot\nMilch"), notes.texts())
        save(); until { isAsked() }; stage.settle(); compose.onNodeWithTag("changed-both").performClick(); closed()
        assertEquals(setOf("Einkauf\nBrot\nMilch", "Einkauf\nBrot\nEier"), notes.texts())
    }

    @Test fun overwritingIsForWhoeverWantsIt() {
        open()
        val id = notes.add("Einkauf\nBrot").single()
        edit(id)
        notes.book.save(notes.book.all().notes.single(), null, "", "Einkauf\nBrot\nMilch")
        compose.onNodeWithTag("entry-title").performTextReplacement("Einkauf\nBrot\nEier")
        save(); until { isAsked() }; stage.settle(); compose.onNodeWithTag("changed-replace").performClick(); closed()
        assertEquals(listOf(id to "Einkauf\nBrot\nEier"), notes.book.all().notes.map { it.id to it.text })
    }
}
