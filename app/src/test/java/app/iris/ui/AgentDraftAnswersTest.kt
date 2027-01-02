package app.iris.ui

import android.Manifest
import android.app.Application
import app.iris.agent.AgentTexts
import app.iris.assistant.Assistant
import app.iris.draft.RebuildNotice
import app.iris.notes.CoreShelf
import app.iris.ui.preview.DraftSummary
import app.iris.ui.preview.PanelPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What is said and shown around the answer to a proposal where more than a plain yes or no happens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE")
class AgentDraftAnswersTest {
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

    private fun back() = TITLES.map { "note_move" to stage.shelf.named(it).put("folder", "Alt") }.toTypedArray()
    private fun idOf(title: String) = stage.shelf.book.all().notes.single { it.title == title }.id
    private fun inOld(): Set<String> = folders.folder(folder("Alt"))!!.notes.mapTo(HashSet()) { it.name }

    /** A yes, and in the same sentence the next rebuild. Returns the line about the first, while the second waits. */
    private fun sortsAndGoesOn(): RebuildNotice.Kept = with(stage) {
        asksToSort()
        model.decides("yes", "entry.draft"); model.calls(*back()); model.says("Fertig, und nun?")
        say("Ja, mach so, und schieb danach alle nach Alt")
        assertEquals(TITLES.toSet(), sorted())
        assertNotNull(question?.draft)
        notices().single() as RebuildNotice.Kept
    }

    @Test fun theLineTakesBackTheFirstWhileTheSecondWaits() = with(stage) {
        val first = sortsAndGoesOn()
        runBlocking { first.undo(context) }
        assertEquals(RebuildNotice.Kept.State.UNDONE, first.state)
        assertEquals(emptySet<String>() to emptySet<String>(), sorted() to inOld())
        assertEquals("the second one was not thrown away for it", 1, openInCore())
    }

    @Test fun theLineAboutTheFirstNeverTakesBackTheSecond() = with(stage) {
        val first = sortsAndGoesOn()
        chat.confirmQuestion(question!!.id)
        until("the second is there") { inOld() == TITLES.toSet() && notices().size == 2 }; quiet()
        runBlocking { first.undo(context) }
        assertEquals("the second one stays", TITLES.toSet(), inOld())
        assertEquals(RebuildNotice.Kept.State.OFFERED to "changed_since", first.state to first.refused)
        val second = notices().last() as RebuildNotice.Kept
        runBlocking { second.undo(context) }
        assertEquals(RebuildNotice.Kept.State.UNDONE, second.state)
        assertEquals(TITLES.toSet(), sorted())
    }

    /** The panel names what is in the way, and Iris does not claim that she understood nothing. */
    @Test fun aTickWithSomethingInTheWayAddsNoLine() = with(stage) {
        asksToSort()
        folders.move(setOf(idOf("Ahorn")), folder("Alt"))
        val before = texts
        chat.confirmQuestion(question!!.id)
        until("it is named") { panel?.conflicts != null }; quiet(); goOn()
        assertEquals(before, texts)
        assertTrue(chat.lines.none { it.working })
    }

    /**
     * The model takes the proposal up again and is gone then. The proposal waits, so Iris must not say that she lets it be, and the words
     * were about it: the phone must not make a request of its own of them.
     */
    @Test fun aChangeThatFailsLeavesTheProposal() = with(stage) {
        asksToSort()
        model.decides("change", "entry.draft"); repeat(4) { model.isUnreachable() }
        say("Lass die Linde bitte draußen"); goOn()
        assertEquals(AgentTexts(context, "de").failure("network"), texts.last())
        assertEquals("neither changed nor thrown away", 1 to emptySet<String>(), openInCore() to sorted())
        assertEquals("it waits, and a plain yes does not mean it", PanelPhase.WAITING to true, phase to (question?.draft != null))
        // and it can still be agreed to
        model.says("Fertig."); chat.confirmQuestion(question!!.id)
        until("it is there") { sorted() == TITLES.toSet() && notices().isNotEmpty() }
    }

    /** "Ansehen" counts for the question that was asked then; what Iris asks next is in front again. */
    @Test fun whatIsAskedNextIsInFrontAgain() = with(stage) {
        due.add("Anders")
        asksToSort()
        model.calls("reminder_delete" to due.named("Anders")); say("Lösch die Erinnerung Anders")
        assertEquals("reminder.delete", question?.action)
        chat.lookAt(chat.beside.value!!.question.id); goOn()
        assertEquals("entry.draft", question?.action)
        chat.cancelQuestion(chat.beside.value!!.question.id); goOn()
        model.calls("reminder_delete" to due.named(ChatStage.NOTE)); say("Lösch die Erinnerung mit dem Fahrradschloss"); goOn()
        assertEquals("reminder.delete" to "entry.draft", question?.action to chat.beside.value?.question?.action)
    }

    /** The line is scrolled away while the rebuild is taken back: what came of it is known all the same. */
    @Test fun theUndoEndsAlsoWhenTheLineIsGone() = with(stage) {
        asksToSort()
        model.says("Fertig."); chat.confirmQuestion(question!!.id)
        until("it is there") { notices().isNotEmpty() }; quiet()
        val kept = notices().single() as RebuildNotice.Kept
        val line = CoroutineScope(Dispatchers.Main + Job())
        line.launch(start = CoroutineStart.UNDISPATCHED) { kept.undo(context) }
        assertEquals(RebuildNotice.Kept.State.UNDOING, kept.state)
        line.cancel()
        until("it is taken back") { kept.state == RebuildNotice.Kept.State.UNDONE }
        assertEquals(emptySet<String>(), sorted())
    }

    @Test fun aTimerThatWasEndedIsNotOneThatWasSet() = with(stage) {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        model.calls("timer_set" to JSONObject().put("seconds", 600).put("label", "Tee")); model.says("Läuft."); say("Timer zehn Minuten")
        model.calls(*moved(*TITLES.toTypedArray()), "timer_cancel" to JSONObject()); model.says("Passt das so?")
        say("Räum auf und mach den Timer aus")
        assertEquals(listOf("Timer gelöscht"), DraftSummary.of(context, question!!, null)!!.done)
    }

    /** What went back with the proposal is named, whichever way the no was given. */
    @Test fun aNoInWordsNamesWhatWentBackToo() = with(stage) {
        asksToSort()
        model.decides("no"); model.says("Gut, auch Ahorn, Birke und Eiche liegen wieder oben."); say("Nein")
        // the model is told, and it is the one who speaks
        val told = model.results().last { it.optString("draft").isNotEmpty() || it.has("undone") || "Ahorn" in it.toString() }.toString()
        assertTrue(told, listOf("Ahorn", "Birke", "Eiche").all { it in told })
        asksToSort()
        model.online(false); say("Nein"); goOn()
        assertEquals(listOf("Ahorn", "Birke", "Eiche"), notices().filterIsInstance<RebuildNotice.TakenBack>().single().titles)
        assertEquals(0, openInCore())
    }

    /** The user asks for it, so it stands in the chat, and what Iris is at goes on. */
    @Test fun aNewProposalIsAskedForLikeAnythingElse() = with(stage) {
        asksToSort()
        val paris = model.writes()
        chat.send("Was ist die Hauptstadt von Frankreich?"); paris.write("Die Hauptstadt"); until("she answers") { texts.last() == "Die Hauptstadt" }
        chat.proposeAgain("Schlag das neu vor."); goOn()
        model.says("Mache ich.")
        paris.write(" ist Paris."); paris.done(); quiet(); goOn()
        assertEquals(listOf("Schlag das neu vor.", "Mache ich."), texts.takeLast(2))
        // said into the work that was under way, which was not broken off for it
        val sent = model.messages()
        assertTrue(sent, "Hauptstadt von Frankreich" in sent && "Die Hauptstadt ist Paris." in sent && "Schlag das neu vor." in sent)
    }

    private companion object {
        val TITLES = listOf("Ahorn", "Birke", "Eiche", "Linde")
    }
}
