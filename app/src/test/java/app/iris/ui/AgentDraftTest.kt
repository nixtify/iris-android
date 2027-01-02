package app.iris.ui

import android.Manifest
import android.app.Application
import app.iris.assistant.Assistant
import app.iris.draft.RebuildNotice
import app.iris.notes.CoreShelf
import app.iris.ui.preview.DraftSummary
import app.iris.ui.preview.PanelPhase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A rebuild of notes, with the whole app and the real core behind it and a played model: it is shown before it happens, a yes or a no
 * decides it, and what was done can be taken back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE")
class AgentDraftTest {
    private val stage = ChatStage()
    private val model get() = stage.model
    private val chat get() = stage.chat
    private val folders get() = CoreShelf(stage.context)

    @Before fun setUp() {
        stage.open()
        stage.shelf.add(*TITLES.toTypedArray())
        folders.create(null, "Neu")
        folders.create(null, "Alt")
    }

    @After fun tearDown() = stage.close()

    private fun folder(name: String) = folders.folder(null)!!.folders.single { it.name == name }.id

    private fun sorted(): Set<String> = folders.folder(folder("Neu"))!!.notes.mapTo(HashSet()) { it.name }

    private fun moved(vararg titles: String) = titles.map { title ->
        "note_move" to stage.shelf.named(title).put("folder", "Neu")
    }.toTypedArray()

    /** The model moves four notes, which is more than it may do unasked, and asks. */
    private fun asksToSort() = with(stage) {
        model.calls(*moved(*TITLES.toTypedArray()))
        model.says("Passt das so?")
        say("Räum meine Notizen auf")
        assertEquals(PanelPhase.ASKED, phase)
        assertNotNull(question!!.draft)
        assertEquals(emptySet<String>(), sorted())
    }

    private fun notices() = chat.lines.mapNotNull { it.rebuilt }

    @Test fun aYesInWordsKeepsItAndTheLineTakesItBack() = with(stage) {
        asksToSort()
        model.decides("yes", "entry.draft"); model.says("Fertig.")
        say("Ja, mach so")
        assertNull(panel)
        assertEquals(TITLES.toSet(), sorted())
        val kept = notices().single() as RebuildNotice.Kept
        runBlocking { kept.undo(context) }
        assertEquals(RebuildNotice.Kept.State.UNDONE, kept.state)
        assertEquals(emptySet<String>(), sorted())
        assertEquals(TITLES.toSet(), stage.shelf.texts())
    }

    @Test fun theTickKeepsItToo() = with(stage) {
        asksToSort()
        model.says("Fertig.")
        chat.confirmQuestion(question!!.id)
        until("it is there, and the line says so") { sorted() == TITLES.toSet() && panel == null && notices().isNotEmpty() }
        quiet()
        assertTrue(notices().single() is RebuildNotice.Kept)
    }

    @Test fun aNoLeavesAllAsItWas() = with(stage) {
        asksToSort()
        chat.cancelQuestion(question!!.id)
        until("the panel goes") { panel == null }
        assertEquals(emptySet<String>(), sorted())
        assertEquals(0, openInCore())
        // the first three were moved before it was clear that this is a rebuild: the core says that they went back
        assertEquals(listOf("Ahorn", "Birke", "Eiche"), (notices().single() as RebuildNotice.TakenBack).titles)
    }

    /** Something else is said: the proposal waits, and a second window shows it where it was asked, not there. */
    @Test fun itWaitsWhileSomethingElseIsSaid() = with(stage) {
        asksToSort()
        val id = question!!.draft!!.id
        model.says("Paris."); say("Was ist die Hauptstadt von Frankreich?")
        assertEquals(PanelPhase.WAITING to id, phase to question!!.draft!!.id)
    }

    @Test fun itIsThereAgainAfterARestart() = with(stage) {
        asksToSort()
        val id = question!!.draft!!.id
        app.iris.core.CoreBridge.reset()
        assistant = Assistant(context)
        val after = window("after")
        after.lookAgain()
        until("it is back") { after.preview.value != null }
        assertEquals(id, after.preview.value!!.question.draft!!.id)
        assertEquals(emptySet<String>(), sorted())
        after.confirmQuestion(after.preview.value!!.question.id)
        until("it is done") { sorted() == TITLES.toSet() }
    }

    /** A note that was moved by hand is in the way: it is named, nothing is done, and a no still works. */
    @Test fun whatIsInTheWayIsNamed() = with(stage) {
        asksToSort()
        val first = stage.shelf.book.all().notes.single { it.title == TITLES.first() }.id
        folders.move(setOf(first), folder("Alt"))
        model.says("Da hat sich etwas geändert.")
        chat.confirmQuestion(question!!.id)
        until("it is named") { panel?.conflicts != null }
        quiet()
        assertEquals(listOf(TITLES.first()), panel!!.conflicts!!.rows.map { it.title })
        assertEquals(emptySet<String>(), sorted())
        assertTrue(notices().isEmpty())
        chat.cancelQuestion(question!!.id)
        until("the panel goes") { panel == null }
        assertEquals(0, openInCore())
    }

    /** A single action lapses after ten minutes, a draft never does. */
    @Test fun itDoesNotLapse() = with(stage) {
        asksToSort()
        elevenMinutesPass()
        model.says("Paris."); say("Was ist die Hauptstadt von Frankreich?")
        assertNotNull(panel)
        model.says("Fertig.")
        chat.confirmQuestion(question!!.id)
        until("it is there") { sorted() == TITLES.toSet() }
    }

    /** A timer of the same request runs at once, and the preview says that it did. */
    @Test fun whatRanAlreadyIsNamed() = with(stage) {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        model.calls(*moved(*TITLES.toTypedArray()), "timer_set" to JSONObject().put("seconds", 600).put("label", "Tee"))
        model.says("Passt das so?")
        say("Räum meine Notizen auf und stell einen Timer auf zehn Minuten")
        assertEquals(listOf("Timer gestellt"), DraftSummary.of(context, question!!, null)!!.done)
    }

    /** The answer that runs goes on, the rebuild waits for it, and a second tap does nothing. */
    @Test fun aTickDuringAnotherAnswerWaitsForIt() = with(stage) {
        asksToSort()
        val id = question!!.id
        val paris = model.writes()
        chat.send("Was ist die Hauptstadt von Frankreich?")
        paris.write("Die Hauptstadt"); until("she answers") { texts.last() == "Die Hauptstadt" }
        chat.confirmQuestion(id); chat.confirmQuestion(id)
        assertEquals(PanelPhase.CONFIRMED, phase)
        goOn()
        assertEquals("not before the answer is over", emptySet<String>(), sorted())
        paris.write(" ist Paris."); paris.done()
        until("it is there, and the line says so") { sorted() == TITLES.toSet() && panel == null && notices().isNotEmpty() }
        quiet()
        assertEquals(1, notices().size)
    }

    @Test fun theCrossCountsDuringAnotherAnswer() = with(stage) {
        asksToSort()
        val paris = model.writes()
        chat.send("Was ist die Hauptstadt von Frankreich?")
        paris.write("Die Hauptstadt"); until("she answers") { texts.last() == "Die Hauptstadt" }
        chat.cancelQuestion(question!!.id)
        until("the panel goes") { panel == null }
        paris.write(" ist Paris."); paris.done(); quiet()
        assertEquals(emptySet<String>(), sorted())
        assertEquals(0, openInCore())
    }

    /** The yes to a rebuild needs no model. */
    @Test fun aTickWithoutTheModelStillCounts() = with(stage) {
        asksToSort()
        model.online(false)
        chat.confirmQuestion(question!!.id)
        until("it is there") { sorted() == TITLES.toSet() && panel == null }
    }

    /** One note to delete is a proposal too: it is shown, a plain yes is not enough, and it can be taken back. */
    @Test fun oneDeletedNoteIsAProposal() = with(stage) {
        model.calls("note_delete" to shelf.named(TITLES.first()))
        model.says("Soll ich?")
        say("Lösch die Notiz Ahorn")
        assertEquals("entry.draft" to PanelPhase.ASKED, question?.action to phase)
        assertEquals("Ja, 1 Notiz löschen", question!!.yesText)
        model.decides("yes")
        say("Ja")
        assertEquals(TITLES.size, shelf.texts().size)
        model.decides("yes", "entry.draft"); model.says("Ist gelöscht.")
        say("Ja, 1 Notiz löschen")
        assertEquals(TITLES.size - 1, shelf.texts().size)
        val kept = notices().single() as RebuildNotice.Kept
        runBlocking { kept.undo(context) }
        assertEquals(TITLES.size, shelf.texts().size)
    }

    private companion object { val TITLES = listOf("Ahorn", "Birke", "Eiche", "Linde") }
}
