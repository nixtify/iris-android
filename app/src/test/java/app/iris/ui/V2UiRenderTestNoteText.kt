package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.iris.markdown.NoteText
import app.iris.ui.markdown.NoteTextState
import app.iris.ui.markdown.NoteTextView
import app.iris.ui.markdown.rememberNoteTextState
import com.anisync.android.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/** The text of a note, read and written, drawn on Android's host runtime, not on a phone. Everything in it is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestNoteText {
    @get:Rule val compose = createComposeRule()
    private lateinit var state: NoteTextState
    private val note get() = state.note
    private lateinit var back: OnBackPressedDispatcher
    private val opened = mutableListOf<String>()
    private var dark by mutableStateOf(false)
    private var fontScale by mutableStateOf(1f)
    private val exam = "Am **14. Januar** in der dritten Stunde. Taschenrechner erlaubt, Formelsammlung *nicht*.\n\n## Lernen\n\n- [x] Satz des Pythagoras\n- [ ] Strahlensätze\n- [ ] Alte Klausur rechnen\n\n" +
        "## Merken\n\n- Gilt nur im rechtwinkligen Dreieck\n- Die längste Seite heißt Hypotenuse\n\n> a² + b² = c²\n"
    private val everything = "# Groß\n## Mittel\n### Klein\n\nText mit **fett**, *kursiv*, ~~weg~~, `code` und [einem Link](https://example.org).\nEine zweite Zeile.\n\n- Punkt\n  - innen\n    - [ ] ganz innen\n    - [x] fertig\n- Punkt\n\n" +
        "1. eins\n2. zwei, das so lang ist, dass es in die nächste Zeile läuft und dort weitergeht\n   - darin\n\n> Ein Zitat\n>\n> - mit einer Liste\n\n```\nval a = 1\n  b()\n```\n\n---\n\n| Tag | Fach |\n|---|---|\n| Mo | Mathe |\n\n![Bild](https://example.org/a.png) <b>HTML</b>\n"

    private fun show(text: String) {
        val note = NoteText(reader = Dispatchers.Unconfined).also { runBlocking { it.load(text) } }
        compose.setContent {
            val density = LocalDensity.current
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale), LocalUriHandler provides object : UriHandler { override fun openUri(uri: String) { opened += uri } }) {
                AppTheme(darkTheme = dark, dynamicColor = false) {
                    state = rememberNoteTextState(note)
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("page")) {
                        NoteTextView(state) { Text("Klausur Geometrie", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "note-$name.png").outputStream().use { compose.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private val field get() = note.part!!.field
    private fun button(name: String) = compose.onNodeWithContentDescription(name)
    /** Taps the letter at [at] of the text that contains [words]. */
    private fun tap(words: String, at: Int) {
        val node = compose.onNodeWithText(words, substring = true)
        val layouts = mutableListOf<TextLayoutResult>().also { node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(it) }
        node.performTouchInput { click(layouts.single().getBoundingBox(at).let { Offset(it.left + 1, it.center.y) }) }
        compose.waitForIdle()
    }

    private fun bothStates(name: String, text: String = exam) {
        show(text); capture("$name-read")
        compose.runOnUiThread { runBlocking { state.write() } }
        capture("$name-write")
    }
    @Test fun light() = bothStates("light")
    @Test fun dark() { dark = true; bothStates("dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun narrowWithLargeText() { fontScale = 1.6f; dark = true; bothStates("large") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h1200dp-xhdpi") fun eachElementLight() = bothStates("all-light", everything)
    @Test @Config(qualifiers = "de-rDE-w393dp-h1200dp-xhdpi") fun eachElementDark() { dark = true; bothStates("all-dark", everything) }
    @Test @Config(qualifiers = "de-rDE-w320dp-h2000dp-xhdpi") fun eachElementLarge() { fontScale = 1.6f; bothStates("all-large", everything) }

    @Test fun aBoxIsTickedWithoutBeginningToWrite() {
        show(exam)
        val box = compose.onNodeWithContentDescription("Strahlensätze")
        box.assertIsOff().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.waitForIdle()
        box.assertIsOn()
        assertEquals(exam.replace("[ ] Strahl", "[x] Strahl"), note.text)
        assertFalse(note.isWriting)
    }

    @Test fun aTapOnWordsBeginsToWriteThereAndTheWordsStayWhereTheyWere() {
        val exam = buildString { repeat(12) { append("Absatz $it, erfunden.\n\n") } } + exam + buildString { repeat(30) { append("\nEnde $it, erfunden.\n") } }
        show(exam)
        compose.onNodeWithTag("note-text").performScrollToIndex(8)
        val words = "Gilt nur im rechtwinkligen Dreieck"
        val before = compose.onNodeWithText(words).getUnclippedBoundsInRoot().top
        tap(words, 5)
        assertEquals(TextRange(exam.indexOf("nur im")), field.selection)
        compose.onNodeWithTag("note-field").assert(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true))
        val line = with(state.layout!!) { getLineTop(getLineForOffset(field.selection.start)) }
        val top = compose.onNodeWithTag("note-field").getUnclippedBoundsInRoot().top + with(compose.density) { line.toDp() }
        assertTrue("$before before, $top after", abs((top - before).value) < 6)
        compose.onNodeWithTag("note-field").performTextInput("wirklich ")
        compose.waitForIdle()
        compose.runOnUiThread { runBlocking { state.finish() } }
        compose.onNodeWithText("Gilt wirklich nur im rechtwinkligen Dreieck").assertIsDisplayed()
        assertEquals(exam.replace("nur im", "wirklich nur im"), note.text)
    }

    @Test fun boxesCanBeTickedWhileWriting() {
        show(exam)
        compose.runOnUiThread { runBlocking { state.write(0) } }; compose.waitForIdle()
        val box = compose.onNodeWithContentDescription("Satz des Pythagoras")
        box.assertIsOn().assertWidthIsAtLeast(48.dp).performClick(); compose.waitForIdle()
        box.assertIsOff()
        assertEquals(TextRange(0), field.selection)
        assertEquals(exam.replace("[x]", "[ ]"), note.latest())
    }

    @Test fun theBarFormatsAndSaysWhatHolds() {
        show("Mathe\nDeutsch")
        compose.runOnUiThread { runBlocking { state.write(2) } }; compose.waitForIdle()
        button("Haken").assertIsOff().performClick(); compose.waitForIdle()
        assertEquals("- [ ] Mathe\nDeutsch", note.latest())
        button("Haken").assertIsOn(); button("Fett").assertIsOff().performClick(); compose.waitForIdle()
        button("Fett").assertIsOn()
        assertEquals("- [ ] **Mathe**\nDeutsch", note.latest())
        button("Einrücken").assertIsNotEnabled()
        capture("bar")
        button("Rückgängig").performClick(); button("Rückgängig").performClick(); compose.waitForIdle()
        assertEquals("Mathe\nDeutsch", note.latest())
        button("Rückgängig").assertIsNotEnabled()
        button("Überschrift").performClick(); compose.waitForIdle(); button("Überschrift").assertIsOn()
        assertEquals("# Mathe\nDeutsch", note.latest())
    }

    @Test fun enterGoesOnWithAListAndEndsIt() {
        show("- [x] Milch")
        compose.runOnUiThread { runBlocking { state.write() } }; compose.waitForIdle()
        val keys = compose.onNodeWithTag("note-field")
        keys.performTextInput("\n"); keys.performTextInput("Brot"); keys.performTextInput("\n"); keys.performTextInput("\n"); keys.performTextInput("Text")
        compose.waitForIdle()
        assertEquals("- [x] Milch\n- [ ] Brot\n\nText", note.latest())
        compose.onNodeWithContentDescription("Brot").assertIsOff()
    }

    @Test fun linksOpenOrAskFirst() {
        show("[Seite](https://example.org/a) hier\n\n[example.org](https://example.net/x) dort\n\n[Trick](javascript:alert) da")
        tap("Seite", 1)
        assertEquals(listOf("https://example.org/a"), opened)
        tap("example.org dort", 1)
        assertEquals(1, opened.size)
        compose.onNodeWithText("Diese Adresse öffnen?").assertIsDisplayed()
        compose.onNodeWithText("https://example.net/x").assertIsDisplayed()
        compose.onNodeWithText("Öffnen").performClick(); compose.waitForIdle()
        assertEquals("https://example.net/x", opened.last())
        tap("Trick", 1)
        compose.onNodeWithText("Solche Links öffnet Iris nicht").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick(); compose.waitForIdle()
        assertEquals(2, opened.size)
        assertFalse(note.isWriting)
    }

    @Test fun ofALongNoteOnlyAPartIsAField() {
        val text = buildString { repeat(2_000) { append("- [ ] Punkt $it mit etwas Text dahinter, damit es lang wird\n") } }
        assertTrue(text.length > 100_000)
        show(text)
        compose.onNodeWithTag("note-text").performScrollToIndex(1_000)
        tap("Punkt 1000 ", 6)
        assertTrue(field.text.length < 9_000)
        assertTrue(field.text.contains("Punkt 1000 "))
        compose.onNodeWithTag("note-field").performTextInput("X"); compose.waitForIdle()
        capture("long")
        compose.onNodeWithTag("note-text").performScrollToIndex(1)
        compose.onNodeWithContentDescription("Punkt 1 mit", substring = true).performClick(); compose.waitForIdle()
        tap("Punkt 2 mit", 0)
        assertEquals(text.replace("Punkt 1000 ", "Punkt X1000 ").replace("[ ] Punkt 1 mit", "[x] Punkt 1 mit"), note.latest())
        assertTrue(field.text.contains("Punkt 2 mit"))
    }

    @Test fun backEndsTheWritingAndKeepsTheText() {
        show(exam)
        compose.runOnUiThread { runBlocking { state.write() } }; compose.waitForIdle()
        compose.onNodeWithTag("note-field").performTextInput("Neu")
        compose.runOnUiThread { back.onBackPressed() }; compose.waitForIdle()
        assertFalse(note.isWriting)
        assertEquals(exam + "Neu", note.text)
        compose.onNodeWithTag("format-bar").assertDoesNotExist()
        compose.onNodeWithText("Neu", substring = true).assertIsDisplayed()
    }

    @Test fun theRoomBelowTheTextGoesOnWithIt() {
        show("Kurz")
        compose.onNodeWithTag("note-end").performTouchInput { click() }; compose.waitForIdle()
        assertEquals(TextRange(4), field.selection)
    }
}
