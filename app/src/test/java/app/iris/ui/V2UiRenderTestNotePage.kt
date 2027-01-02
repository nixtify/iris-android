package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import app.iris.notes.Written
import java.io.File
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

/** The page of a note as it looks and as it is used, drawn on Android's host runtime, not on a phone. Everything in it is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestNotePage {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { MenuStage(compose, ApplicationProvider.getApplicationContext()) }
    private val notes get() = stage.notes
    private lateinit var id: String
    @After fun clear() = stage.clear()

    private val exam = "Am **14. Januar** in der dritten Stunde. Taschenrechner erlaubt, Formelsammlung *nicht*.\n\n## Lernen\n\n- [x] Satz des Pythagoras\n- [ ] Strahlensätze\n- [ ] Alte Klausur rechnen\n\n" +
        "## Merken\n\n- Gilt nur im rechtwinkligen Dreieck\n- Die längste Seite heißt Hypotenuse\n\n> a² + b² = c²\n"

    private fun open() {
        stage.clear()
        notes.shelf.create(null, "Mathe"); val maths = notes.shelf.folders().single().id
        notes.shelf.create(maths, "Geometrie"); val geometry = notes.shelf.folders().single { it.depth == 1 }.id
        id = (notes.save(null, geometry, "Klausur Geometrie", exam) as Written.Done).note.id
        notes.shelf.tag(setOf(id), setOf("Klausur"), emptySet())
        stage.show(EntryKind.NOTE)
        tap("Mathe"); until { shown("Geometrie") }; tap("Geometrie"); until { stage.has("entry-$id") }
        compose.onNodeWithTag("entry-$id").performClick(); until { stage.has("note-edit") && shown("Lernen") }; stage.settle()
    }
    private fun until(what: () -> Boolean) { compose.waitUntil(20_000) { compose.mainClock.advanceTimeBy(50); compose.waitForIdle(); what() }; compose.waitForIdle() }
    private fun shown(text: String) = compose.onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); compose.waitForIdle() }
    private fun stored() = notes.book.note(id)!!
    private fun capture(name: String) {
        compose.waitForIdle()
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "note-page-$name.png").outputStream().use { compose.onNodeWithTag("library-window").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun everyState(name: String) {
        open(); capture("$name-read")
        tap("Alte Klausur rechnen"); until { stage.has("note-field") }; stage.settle(); capture("$name-write")
        notes.save(stored(), null, "Klausur Geometrie", "$exam\nVon Iris"); until { stage.has("note-notice") }; stage.settle(); capture("$name-changed")
        assertFalse(compose.onNodeWithTag("note-done").fetchSemanticsNode().boundsInRoot.overlaps(compose.onNodeWithTag("note-state").fetchSemanticsNode().boundsInRoot))
        compose.onNodeWithTag("note-done").assertIsDisplayed()
    }
    @Test fun light() = everyState("light")
    @Test fun dark() { stage.dark = true; everyState("dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun narrowWithLargeText() { stage.fontScale = 1.6f; everyState("large") }
    @Test @Config(qualifiers = "en-rUS-w320dp-h700dp-xhdpi") fun english() { stage.fontScale = 1.6f; stage.dark = true; everyState("english") }

    @Test fun aTickIsStoredAndNothingElseChanges() {
        open()
        compose.onNodeWithContentDescription("Strahlensätze").assertIsOff().performClick()
        until { stored().text != exam }
        compose.onNodeWithContentDescription("Strahlensätze").assertIsOn()
        assertEquals(exam.replace("[ ] Strahl", "[x] Strahl") to "Klausur Geometrie", stored().let { it.text to it.title })
        assertTrue("still reading", stage.has("note-edit"))
    }

    @Test fun theTitleIsWrittenWhereItStandsAndEnterLeadsIntoTheText() {
        open()
        compose.onNodeWithTag("note-heading").performClick(); until { stage.has("note-title") }; compose.waitForIdle()
        val title = compose.onNodeWithTag("note-title")
        title.assert(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true))
        assertFalse("the bar would do something out of sight", stage.has("format-bar"))
        title.performTextInput(" am Freitag")
        title.performImeAction(); compose.waitForIdle()
        compose.onNodeWithTag("note-field").assert(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true))
        assertTrue(stage.has("format-bar"))
        until { stored().title == "Klausur Geometrie am Freitag" }
        assertEquals(exam, stored().text)
    }

    @Test fun whatTheBarDoesIsStored() {
        open()
        tap("Alte Klausur rechnen"); until { stage.has("note-field") }
        compose.onNodeWithContentDescription("Fett").performClick(); until { "**" in stored().text.substringAfter("Alte") || "**Alte" in stored().text }
        compose.onNodeWithContentDescription("Rückgängig").performClick(); until { stored().text == exam }
        compose.onNodeWithTag("note-done").performClick(); until { stage.has("note-edit") }
        assertTrue(shown("Mathe › Geometrie") && shown("Heute") && stage.has("note-about"))
    }
}
