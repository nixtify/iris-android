package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.core.EntryCards
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.Phone
import app.iris.local.SequenceStep
import app.iris.local.TimerSequence
import com.anisync.android.presentation.home.cards.LocalItemsCard
import com.anisync.android.ui.theme.AppTheme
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

/** A sequence of timers on the card, on the timer page and in the editor. Everything in the pictures is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestSequence {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val stage by lazy { MenuStage(compose, context) }
    @After fun clear() = stage.clear()

    private fun capture(name: String, tag: String = "library-window") {
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "sequence-$name.png").outputStream().use { compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val cooking = TimerSequence(listOf(SequenceStep("Nudeln kochen", 600_000, wait = true), SequenceStep("Soße köcheln", 480_000), SequenceStep("ziehen lassen", 180_000)))
    private val training = TimerSequence(listOf(SequenceStep("", 20_000), SequenceStep("", 10_000)), rounds = 8, at = 4)

    /** The running step has [left] ms left; null: it is over and waits. */
    private fun entry(id: String, title: String, sequence: TimerSequence, left: Long?, paused: Boolean = false) = LocalEntry(
        id = id, kind = EntryKind.TIMER, title = title, sequence = sequence, durationMs = sequence.step.durationMs,
        dueAt = left?.let { System.currentTimeMillis() + it }, remainingMs = if (paused) left ?: 0 else 0,
    )
    private fun fill() = listOf(
        entry("cook", "Mittagessen", cooking, 412_000), entry("train", "Training", training, 14_000),
        entry("wait", "Backen", TimerSequence(listOf(SequenceStep("Teig gehen lassen", 3_600_000, wait = true), SequenceStep("Backen", 1_500_000))), null),
    ).forEach(stage.store::put)
    private fun stored(id: String) = stage.store.get(id)
    private fun waitFor(what: () -> Boolean) = compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); what() }
    private fun until(what: () -> Boolean) { waitFor(what); stage.settle() }

    /** The page reads the store on another thread, so what it shows comes a little later than what is stored. */
    private fun shows(tag: String, text: String) = compose.onAllNodes(hasTestTag(tag) and hasText(text)).fetchSemanticsNodes().isNotEmpty()

    // --- the page ---

    private fun page(name: String) { fill(); stage.show(EntryKind.TIMER); capture("page-$name"); stage.drag(-420f); capture("page-$name-2") }
    @Test fun pageLight() = page("light")
    @Test fun pageDark() { stage.dark = true; page("dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun pageLarge() { stage.fontScale = 1.6f; page("large") }

    @Test fun thePageShowsTheStepAndGoesOnToTheNext() {
        stage.store.put(entry("cook", "Mittagessen", cooking, 412_000)); stage.show(EntryKind.TIMER)
        compose.onNodeWithTag("sequence-step").assertTextContains("Nudeln kochen")
        compose.onNodeWithText("Mittagessen · Schritt 1 von\u00A03").assertExists()
        compose.onNodeWithContentDescription("Als Nächstes, sobald du weitermachst, Soße köcheln, 8 Minuten").assertExists()
        compose.onNodeWithTag("sequence-skip").performClick()
        until { shows("sequence-step", "Soße köcheln") }
        assertEquals(1, stored("cook")?.sequence?.at)
        compose.onNodeWithTag("sequence-skip").performClick()
        until { shows("sequence-step", "ziehen lassen") }
        assertEquals(2, stored("cook")?.sequence?.at)
        assertTrue("nothing comes after the last step", compose.onAllNodesWithTag("sequence-ahead").fetchSemanticsNodes().isEmpty())
    }

    @Test fun aSequenceThatWaitsGoesOnWithTheLargeButton() {
        stage.store.put(entry("wait", "Backen", cooking, null)); stage.show(EntryKind.TIMER)
        compose.onNodeWithText("Wartet").assertExists()
        compose.onNodeWithText("Nudeln kochen: fertig").assertExists()
        assertTrue("one button for one thing", compose.onAllNodesWithTag("sequence-skip").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithContentDescription("Weiter").performClick()
        until { stored("wait")?.sequence?.at == 1 }
        assertFalse(stored("wait")!!.waits)
    }

    @Test fun anUnnamedStepIsCalledByItsNumber() {
        stage.store.put(entry("train", "Training", training, 14_000)); stage.show(EntryKind.TIMER)
        compose.onNodeWithTag("sequence-step").assertTextContains("Schritt 1")
        compose.onNodeWithText("Training · Runde 3 von\u00A08").assertExists()
        compose.onNodeWithText("und 8 weitere Schritte").assertExists()
    }

    @Test fun mutedStepsAreSaidOnceThereIsASequence() {
        Phone.openChannel(context, "iris-timer-alarm"); Phone.muteChannel(context, "iris-timer-step")
        stage.show(EntryKind.TIMER)
        assertFalse(stage.has("library-notice"))
        fill(); stage.settle()
        until { stage.has("library-notice") }
        compose.onNodeWithText("Schrittwechsel ohne Ton").assertExists()
        capture("page-muted")
        Phone.openChannel(context, "iris-timer-step")
    }

    @Test fun theButtonForANewOneHasAName() {
        stage.show(EntryKind.TIMER)
        compose.onNodeWithTag("library-add").assertContentDescriptionEquals("Neuer Timer")
    }

    // --- the card ---

    private fun card(name: String, dark: Boolean = false, font: Float = 1f) {
        fill()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, font)) {
                AppTheme(darkTheme = dark, dynamicColor = false) { Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.testTag("cards")) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("cook", "wait").forEach { LocalItemsCard(EntryCards.card(context, listOf(stored(it)!!), de = true), {}) }
                    }
                } }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("sequence-ahead", useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
        compose.mainClock.advanceTimeBy(1500); compose.waitForIdle()
        capture("card-$name", "cards")
        compose.onNodeWithText("Wartet", useUnmergedTree = true).assertExists()
    }
    @Test fun cardLight() = card("light")
    @Test fun cardDark() = card("dark", dark = true)
    @Test @Config(qualifiers = "de-rDE-w320dp-h1400dp-xhdpi") fun cardLarge() = card("large", font = 1.6f)

    private fun oneCard(entry: LocalEntry, until: () -> Boolean = { compose.onAllNodesWithTag("sequence-step", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }) {
        stage.store.put(entry)
        val card = EntryCards.card(context, listOf(entry), de = true)
        compose.setContent { AppTheme(darkTheme = false, dynamicColor = false) { Surface { LocalItemsCard(card, {}) } } }
        waitFor(until)
    }
    private fun reads(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** When a sequence would be over is a guess: a skipped step ends it sooner, one that waited later. */
    @Test fun aSequenceThatIsGoneIsNotSaidToHaveRunOut() {
        // at its last step, and by the guess that one was over long ago
        oneCard(entry("cook", "Mittagessen", cooking.copy(at = 2), -3_600_000)) { reads("Abgelaufen") }
        stage.store.delete("cook")
        waitFor { reads("Beendet") }
        assertFalse(reads("Abgelaufen"))
    }

    @Test fun betweenTwoStepsNothingHasEnded() {
        oneCard(entry("cook", "Mittagessen", cooking.copy(at = 1), -500))
        assertFalse(reads("Abgelaufen"))
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun anHourFitsBesideTheRing() {
        stage.store.put(entry("s", "Backen", TimerSequence(listOf(SequenceStep("Gehen lassen", 36_000_000), SequenceStep("Backen", 1_500_000))), 35_999_000)); stage.show(EntryKind.TIMER)
        val figures = compose.onAllNodes(SemanticsMatcher("figures") { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith("9:59:") } == true }, useUnmergedTree = true).fetchSemanticsNodes().single()
        val laidOut = mutableListOf<TextLayoutResult>(); figures.config[SemanticsActions.GetTextLayoutResult].action!!(laidOut)
        assertFalse("cut off", laidOut.single().isLineEllipsized(0))
        capture("page-hours")
    }

    // --- the editor ---

    private fun editor() {
        stage.show(EntryKind.TIMER)
        openEditor()
    }
    private fun openEditor() {
        compose.onNodeWithTag("library-add").performClick(); stage.settle()
        compose.onNodeWithTag("timer-sequence").performClick(); stage.settle()
    }
    private fun write(tag: String, text: String) { compose.onNodeWithTag(tag).performScrollTo().performTextReplacement(text) }
    private fun menu(index: Int, item: String) {
        compose.onNodeWithTag("step-menu-$index").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText(item).performClick(); compose.waitForIdle()
    }
    private fun names() = generateSequence(0) { it + 1 }.map { compose.onAllNodesWithTag("step-name-$it").fetchSemanticsNodes() }.takeWhile { it.isNotEmpty() }
        .map { it.single().config[SemanticsProperties.EditableText].text }.toList()

    private fun written() {
        editor()
        write("entry-title", "Mittagessen")
        write("step-name-0", "Nudeln kochen"); write("step-minutes-0", "10")
        write("step-name-1", "ziehen lassen"); write("step-minutes-1", "3")
        compose.onNodeWithTag("step-wait-0").performScrollTo().performClick()
        stage.settle()
    }
    private fun pictures(name: String) {
        written()
        compose.onNodeWithTag("entry-title").performScrollTo(); stage.settle(); capture("editor-$name")
        compose.onNodeWithTag("rounds-more").performScrollTo(); stage.settle(); capture("editor-$name-2")
    }
    @Test fun editorLight() = pictures("light")
    @Test fun editorDark() { stage.dark = true; pictures("dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun editorLarge() { stage.fontScale = 1.6f; pictures("large") }

    @Test fun whatIsWrittenStarts() {
        written()
        compose.onNodeWithTag("rounds-more").performScrollTo().performClick()
        val before = System.currentTimeMillis()
        compose.onNodeWithTag("entry-save").performClick()
        until { stage.store.all(EntryKind.TIMER).isNotEmpty() }
        val entry = stage.store.all(EntryKind.TIMER).single()
        assertEquals("Mittagessen", entry.title)
        assertEquals(TimerSequence(listOf(SequenceStep("Nudeln kochen", 600_000, wait = true), SequenceStep("ziehen lassen", 180_000)), rounds = 2), entry.sequence)
        assertTrue(entry.dueAt!! - before in 600_000..620_000)
        assertEquals("one alarm, for the step that runs", listOf(entry.dueAt), Phone.alarms(context).filter { Phone.idOf(it) == entry.id }.map { it.triggerAtMs })
    }

    /** Turning the phone builds the page anew from what was saved. */
    @Test fun turningThePhoneKeepsWhatIsWritten() {
        stage.kind = EntryKind.TIMER
        val phone = StateRestorationTester(compose)
        phone.setContent { stage.Content() }; stage.settle()
        openEditor()
        write("entry-title", "Mittagessen"); write("step-name-0", "Nudeln kochen"); write("step-minutes-0", "10")
        compose.onNodeWithTag("step-wait-0").performScrollTo().performClick()
        compose.onNodeWithTag("step-add").performScrollTo().performClick(); stage.settle()
        write("step-name-2", "ziehen lassen"); write("step-seconds-2", "30")
        compose.onNodeWithTag("rounds-more").performScrollTo().performClick()
        repeat(2) { phone.emulateSavedInstanceStateRestore(); stage.settle() }
        assertEquals(listOf("Nudeln kochen", "", "ziehen lassen"), names())
        compose.onNodeWithTag("entry-save").performClick()
        until { stage.store.all(EntryKind.TIMER).isNotEmpty() }
        val entry = stage.store.all(EntryKind.TIMER).single()
        assertEquals("Mittagessen", entry.title)
        assertEquals(TimerSequence(listOf(SequenceStep("Nudeln kochen", 600_000, wait = true), SequenceStep("", 300_000), SequenceStep("ziehen lassen", 330_000)), rounds = 2), entry.sequence)
    }

    @Test fun stepsMoveInTheMenuAndUnderTheFinger() {
        editor()
        listOf("A", "B").forEachIndexed { i, name -> write("step-name-$i", name) }
        compose.onNodeWithTag("step-add").performScrollTo().performClick(); stage.settle()
        write("step-name-2", "C")
        assertEquals(listOf("A", "B", "C"), names())
        menu(2, "Nach oben"); assertEquals(listOf("A", "C", "B"), names())
        menu(0, "Nach unten"); assertEquals(listOf("C", "A", "B"), names())
        compose.onNodeWithTag("step-handle-0").performScrollTo()
        val way = compose.onNodeWithTag("step-0").fetchSemanticsNode().size.height
        compose.onNodeWithTag("step-handle-0").performTouchInput { down(center); moveBy(Offset(0f, viewConfiguration.touchSlop + 1)); repeat(12) { moveBy(Offset(0f, way / 12f)) }; up() }
        stage.settle()
        assertEquals("one place down", listOf("A", "C", "B"), names())
        menu(1, "Schritt löschen"); assertEquals(listOf("A", "B"), names())
        compose.onNodeWithTag("step-menu-0").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Schritt löschen").assertExists()
    }

    @Test fun aStepThatIsTooShortIsSaidAndNothingStarts() {
        editor()
        write("step-minutes-0", "0"); write("step-seconds-0", "9")
        compose.onNodeWithTag("entry-save").performClick(); stage.settle()
        compose.onNodeWithTag("entry-error").assertTextContains("Jeder Schritt braucht mindestens 10 Sekunden.")
        assertTrue(stage.store.all().isEmpty())
        write("step-seconds-0", "90")
        assertTrue("the word goes with the mistake", compose.onAllNodesWithTag("entry-error").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithTag("rounds-fewer").assertIsNotEnabled()
    }

    @Test fun theSingleTimerIsStillThereAndKeepsTheSteps() {
        editor(); write("step-name-0", "A")
        compose.onNodeWithTag("timer-single").performScrollTo().performClick(); stage.settle()
        assertTrue(stage.has("duration-minutes") && !stage.has("sequence-editor"))
        compose.onNodeWithTag("timer-sequence").performClick(); stage.settle()
        assertEquals("A", names().first())
    }
}
