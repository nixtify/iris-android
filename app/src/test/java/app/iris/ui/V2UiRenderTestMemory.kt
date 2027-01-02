package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import app.iris.history.KeptHistory
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.memory.MemoryScreen
import com.anisync.android.presentation.settings.memory.MemoryViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.memory.ConversationLogFormat
import org.stypox.dicio.iris.memory.MemoryStore
import java.io.File

/** The memory page as a person sees it, rendered for review. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h1200dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestMemory {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun begin() { MemoryStore.clear(context); MemoryStore.setUseMemory(context, true) }
    @After fun tearDown() { MemoryStore.clear(context) }

    /** The page is on the screen; its model lives on without it, as when the phone is turned. */
    private var there by mutableStateOf(true)

    private fun open(fontScale: Float = 1f, dark: Boolean = false) {
        val model = MemoryViewModel(context)
        compose.setContent {
            val settings = remember { AppSettings(context) }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalAppSettings provides settings, LocalDensity provides Density(density.density, fontScale)) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) { if (there) MemoryScreen(onBackClick = {}, viewModel = model) }
            }
        }
        settle()
    }

    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(4000); compose.waitForIdle() }

    /** The dialog is a window of its own, so it is the picture when it is open. */
    private fun picture(name: String, tag: String? = null) {
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        val node = if (tag == null) compose.onRoot() else compose.onNodeWithTag(tag)
        File(dir, "$name.png").outputStream().use { node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun fill() = MemoryStore.write(context, (1..MemoryDoc.MAX_BULLETS).joinToString("\n") { "fact_$it: Fakt $it" })
    private fun entries() = MemoryDoc.bullets(MemoryStore.read(context))
    private fun openDialog() { compose.onNodeWithText("Hinzufügen").performScrollTo().performClick(); settle() }
    private fun confirm() { compose.onNode(hasText("Hinzufügen") and hasClickAction() and hasAnyAncestor(hasTestTag("iris-dialog"))).performClick(); settle() }
    private val full = "Mehr als 40 Einträge passen nicht ins Gedächtnis."

    @Test fun aFullMemorySaysSoAndTheTextWaitsUntilThereIsRoom() {
        fill(); open(); openDialog()
        compose.onNode(hasSetTextAction()).performTextInput("Trinkt gerne Tee"); confirm()
        compose.onNodeWithText(full, substring = true).assertExists()
        compose.onNode(hasSetTextAction()).assertTextContains("Trinkt gerne Tee")
        assertEquals("nothing is pushed out", List(40) { "fact_${it + 1}: Fakt ${it + 1}" }, entries())
        picture("memory-full", "iris-dialog")
        compose.onNodeWithText("Abbrechen").performClick(); settle()
        compose.onNodeWithText("fact_3: Fakt 3").performScrollTo().performTouchInput { swipeLeft() }; settle()
        assertEquals("one swipe deletes one entry", List(40) { it + 1 }.minus(3).map { "fact_$it: Fakt $it" }, entries())
        openDialog()
        compose.onNodeWithText(full, substring = true).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertTextContains("Trinkt gerne Tee")
        confirm()
        assertEquals("fact_3: Trinkt gerne Tee", entries().last())
        compose.onNodeWithTag("iris-dialog").assertDoesNotExist()
    }

    /** Deleting asks first: it cannot be taken back. */
    @Test fun allConversationsAreDeletedAfterAYes() {
        val history = KeptHistory.of(context)
        runBlocking { history.asked("Wie spät ist es?", null) }
        ConversationLog.setEnabled(context, true)
        ConversationLog.append(context, ConversationLogFormat.entry(0, "de", "local", "", "core", "Wie spät ist es?", "Kurz nach acht.", ""))
        assertEquals(1, ConversationLog.read(context).size)
        open()
        compose.onNodeWithText("Alle Gespräche löschen").performScrollTo(); settle()
        picture("memory-history")
        compose.onNodeWithText("Alle Gespräche löschen").performClick(); settle()
        picture("memory-history-ask", "iris-dialog")
        assertNotNull("not before the yes", runBlocking { history.talkBefore(null) })
        compose.onNode(hasText("Alle Gespräche löschen") and hasClickAction() and hasAnyAncestor(hasTestTag("iris-dialog"))).performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Alle Gespräche wurden gelöscht.").fetchSemanticsNodes().isNotEmpty() }
        assertNull(runBlocking { history.talkBefore(null) })
        assertEquals("the log quotes what was said", 0, ConversationLog.read(context).size)
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun theHistoryIsSwitchedOffAndSaysWhatStays() {
        open(fontScale = 1.6f, dark = true)
        compose.onNodeWithText("Verlauf speichern").performScrollTo(); settle()
        picture("memory-history-on-small")
        compose.onNodeWithText("Verlauf speichern").performClick(); settle()
        assertEquals(false, KeptHistory.of(context).saves)
        compose.onNodeWithText("Was schon gespeichert ist, bleibt", substring = true).performScrollTo().assertIsDisplayed(); settle()
        picture("memory-history-off-small")
        // the log is another place, and the switch must not promise more than it does
        val log = compose.onNodeWithText("Das läuft weiter", substring = true)
        if (ConversationLog.enabled(context)) log.assertExists() else log.assertDoesNotExist()
        compose.onNodeWithText("Protokoll führen").performScrollTo().performClick(); settle()
        if (ConversationLog.enabled(context)) log.assertExists() else log.assertDoesNotExist()
    }

    @Test fun aButtonDeletesWithoutSwiping() {
        fill(); open()
        compose.onNodeWithContentDescription("„fact_3: Fakt 3“ löschen").performScrollTo().performClick(); settle()
        assertEquals(List(40) { it + 1 }.minus(3).map { "fact_$it: Fakt $it" }, entries())
    }

    /** The page keeps its messages for four seconds and longer. */
    private fun soon() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1200); compose.waitForIdle() }
    private fun undo() { compose.onNodeWithText("Rückgängig").assertIsDisplayed().performClick(); settle() }
    private val few = listOf("name: Ada", "hund: Bello", "fact_1: Spielt Geige", "fact_2: Mag Tee")
    private fun row(line: String) = compose.onNodeWithText(line).performScrollTo()

    @Test fun whatWasDeletedComesBackToItsPlace() {
        MemoryStore.write(context, few.joinToString("\n")); open()
        for (line in few) {
            row(line).performTouchInput { swipeLeft() }; soon()
            assertEquals(few - line, entries())
            if (line == few[1]) picture("memory-undo")
            undo()
            assertEquals("swiped", few, entries())
            row(line).assertIsDisplayed()
            compose.onNodeWithContentDescription("„$line“ löschen").performScrollTo().performClick(); soon()
            assertEquals(few - line, entries())
            undo()
            assertEquals("with the button", few, entries())
        }
        compose.onNodeWithText("Rückgängig").assertDoesNotExist()
    }

    @Test fun everythingForgottenComesBackToo() {
        fill(); val before = entries(); open()
        row("Alles vergessen").performClick(); soon()
        assertEquals(emptyList<String>(), entries())
        compose.onNodeWithText("40 Einträge gelöscht").assertIsDisplayed()
        picture("memory-undo-all")
        undo()
        assertEquals(before, entries())
    }

    @Test fun onlyTheLastOneIsOfferedAndOnlyForAWhile() {
        MemoryStore.write(context, few.joinToString("\n")); open()
        compose.onNodeWithContentDescription("„${few[0]}“ löschen").performScrollTo().performClick(); soon()
        compose.onNodeWithContentDescription("„${few[2]}“ löschen").performScrollTo().performClick(); soon()
        undo()
        assertEquals(few - few[0], entries())
        compose.onNodeWithContentDescription("„${few[1]}“ löschen").performScrollTo().performClick(); soon()
        compose.mainClock.advanceTimeBy(6000); compose.waitForIdle()
        compose.onNodeWithText("Rückgängig").assertDoesNotExist()
        assertEquals(few - few[0] - few[1], entries())
    }

    @Test fun whatFoundNoPlaceIsSaid() {
        MemoryStore.write(context, few.joinToString("\n")); open()
        row(few[1]).performTouchInput { swipeLeft() }; soon()
        MemoryStore.add(context, "hund: Rex")
        compose.onNodeWithText("Rückgängig").performClick(); soon()
        compose.onNodeWithText("Der Eintrag kam nicht zurück", substring = true).assertIsDisplayed()
        assertEquals(few - few[1] + "hund: Rex", entries())
    }

    private fun turn() { there = false; compose.waitForIdle(); there = true; soon() }

    @Test fun turningThePhoneKeepsTheOfferUntilItIsTaken() {
        fill(); val before = entries(); open()
        row("Alles vergessen").performClick(); soon(); turn()
        compose.onNodeWithText("40 Einträge gelöscht").assertIsDisplayed()
        MemoryStore.remember(context, "Mag Tee")
        compose.onNodeWithText("Rückgängig").performClick(); soon(); turn()
        compose.onNodeWithText("Rückgängig").assertDoesNotExist()
        compose.onNodeWithText("Der Eintrag kam nicht zurück", substring = true).assertIsDisplayed()
        assertEquals(40, entries().size)
        assertEquals("only the last one had no room", before.map { it.substringAfter(": ") }.dropLast(1) + "Mag Tee", entries().map { it.substringAfter(": ") })
    }

    @Test fun whatCannotBeStoredIsOfferedAgain() {
        MemoryStore.write(context, few.joinToString("\n")); open()
        row("Alles vergessen").performClick(); soon()
        // a full storage: the file cannot be written
        val inTheWay = File(context.filesDir, "iris-memory.md.tmp").apply { mkdirs() }
        try { compose.onNodeWithText("Rückgängig").performClick(); soon() } finally { inTheWay.delete() }
        compose.onNodeWithText("Das konnte nicht gespeichert werden. Ist der Speicher voll?").assertIsDisplayed()
        picture("memory-undo-failed")
        assertEquals(emptyList<String>(), entries())
        undo()
        assertEquals(few, entries())
    }

    /** Announced by itself, in a pane that can be jumped to, with a button that says what it does. */
    @Test fun withTalkBackItIsAnnouncedAndCanBeTakenBack() {
        MemoryStore.write(context, few.joinToString("\n")); open()
        compose.onNodeWithContentDescription("„${few[1]}“ löschen").performScrollTo().performClick(); soon()
        val bar = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion) and SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)
        compose.onNode(bar).assert(hasAnyDescendant(hasText("Eintrag gelöscht")))
        compose.onNode(hasText("Rückgängig") and hasClickAction() and hasAnyAncestor(bar)).performSemanticsAction(SemanticsActions.OnClick); settle()
        assertEquals(few, entries())
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun theMessageFitsWithLargeText() {
        fill(); open(fontScale = 1.6f, dark = true)
        row("Alles vergessen").performClick(); soon()
        compose.onNodeWithText("40 Einträge gelöscht").assertIsDisplayed(); compose.onNodeWithText("Rückgängig").assertIsDisplayed()
        picture("memory-undo-small")
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun theReasonFitsOnASmallScreenWithLargeText() {
        fill(); open(fontScale = 1.6f, dark = true); openDialog()
        compose.onNode(hasSetTextAction()).performTextInput("Trinkt gerne Tee"); confirm()
        compose.onNodeWithText(full, substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").assertIsDisplayed()
        picture("memory-full-small", "iris-dialog")
    }

    @Test fun whatIrisRemembers() {
        MemoryStore.add(context, "Lieblingsfarbe ist Petrol")
        open()
        compose.onNodeWithText("Etwas Neues merkt sie sich nur mit einem Modell, das Werkzeuge benutzen kann. Hat sie im Gespräch schon etwas nachgesehen, fragt sie dich vorher.", substring = true).assertExists()
        picture("memory")
    }
}
