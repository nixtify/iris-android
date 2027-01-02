package app.iris.notes

import android.content.Context
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.test.core.app.ApplicationProvider
import com.anisync.android.presentation.home.Editing
import app.iris.local.EntryKind
import app.iris.core.CoreBridge
import app.iris.core.CoreWorkspace
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An open note over the core's store: what is stored, what is one step, and what happens when somebody else writes too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class OpenNoteTest {
    private val notes = NoteFixtures(ApplicationProvider.getApplicationContext<Context>())
    private val shelf = object : NoteShelf by notes.shelf {
        var fails = false
        val steps = mutableListOf<String>()
        private fun kept(what: () -> Written): Written { check(!fails) { "full" }; return what().also { if (it is Written.Done) steps += it.step } }
        override fun begin(folder: String?, title: String, text: String) = kept { notes.shelf.begin(folder, title, text) }
        override fun write(id: String, title: String?, text: String?, step: String?) = kept { notes.shelf.write(id, title, text, step) }
    }

    @Before fun empty() = notes.clear()
    @After fun leave() = notes.clear()

    private fun open(note: Note?) = OpenNote("page", null, note, shelf, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)
    private fun Job.done() = runBlocking { join() }
    private fun OpenNote.write(what: String) = runBlocking { if (!text.isWriting) text.write(); text.part!!.field.setTextAndPlaceCursorAtEnd(what) }
    private fun OpenNote.read() = runBlocking { text.finish() }
    private fun one() = notes.book.all().notes.single()
    private fun noteOf(text: String) = notes.book.note(notes.add(text).single())!!
    private fun byIris(text: String) { notes.save(one(), null, "", text) }

    @Test fun aNewNoteIsStoredOnceHoweverOftenItIsSaved() {
        val page = open(null)
        page.save().done(); assertEquals(0, notes.texts().size)
        page.write("Zelt"); page.save().done(); page.write("Zelt, Kocher"); page.save().done(); page.save().done()
        assertEquals("Zelt, Kocher" to "Zelt, Kocher", one().let { it.title to it.text })
        page.title.setTextAndPlaceCursorAtEnd(" Packliste "); page.leave().done()
        assertEquals(Exit.Left, page.exit)
        assertEquals("Packliste", one().title)
        assertEquals("all of it is one step", 1, shelf.steps.distinct().size)
        assertTrue(shelf.undo(shelf.steps.last()) is Undone.Back)
        assertEquals(emptySet<String>(), notes.texts())
    }

    @Test fun aNewNoteThatIsEmptiedAgainIsNone() {
        val page = open(null)
        page.write("Zelt"); page.save().done(); page.write(""); page.leave().done()
        assertEquals(Exit.Left, page.exit)
        assertEquals(emptySet<String>(), notes.texts())
    }

    @Test fun anOldNoteThatIsEmptiedStays() {
        val page = open(noteOf("Zelt"))
        page.write(""); page.leave().done()
        assertEquals("Zelt" to "", one().let { it.title to it.text })
    }

    @Test fun aTickIsStoredAndChangesItsLineOnly() {
        val page = open(noteOf("Packliste\n- [ ] Zelt\n- [ ] Kocher"))
        runBlocking { page.text.load(page.text.text); page.text.tick(page.text.read!!.rows.last().marker as app.iris.markdown.Marker.Check) }
        page.save().done()
        assertEquals("Packliste\n- [ ] Zelt\n- [x] Kocher", one().text)
        assertEquals("Packliste", one().title)
    }

    @Test fun whoOnlyReadsSeesWhatIrisChanges() {
        val page = open(noteOf("Zelt"))
        byIris("Zelt, Kocher"); page.look().done()
        assertNull(page.elsewhere); assertEquals("Zelt, Kocher", page.text.text)
    }

    @Test fun whoWritesIsAskedAndNothingIsStoredUntilThen() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); page.save().done()
        byIris("Zelt, Kocher"); page.write("Zelt, Lampe, Seil"); page.save().done()
        assertEquals("Zelt, Kocher", (page.elsewhere as Elsewhere.Changed).now.text)
        page.save().done(); page.look().done()
        assertEquals("Zelt, Lampe, Seil" to "Zelt, Kocher", page.draft().text to one().text)

        page.keepMine().done()
        assertNull(page.elsewhere); assertEquals("Zelt, Lampe, Seil", one().text)
        page.undo(page.swap!!).done()
        assertEquals("Zelt, Kocher" to "Zelt, Kocher", page.text.text to one().text)
        page.undo(page.swap!!).done()
        assertEquals("Zelt, Lampe, Seil", one().text)
        page.leave().done()
        // what was kept after Iris had written can still be taken back: it is a step of its own
        assertTrue(shelf.undo(shelf.steps.last()) is Undone.Back)
    }

    @Test fun theNewVersionIsLoadedAndTheOwnOneComesBack() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); byIris("Zelt, Kocher"); page.look().done(); page.loadTheirs().done()
        assertEquals("Zelt, Kocher" to "Zelt, Kocher", page.text.text to one().text)
        page.undo(page.swap!!).done()
        assertEquals("Zelt, Lampe" to "Zelt, Lampe", page.text.text to one().text)
    }

    @Test fun whatIrisTakesBackIsNoQuestionAnyMore() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); page.save().done()
        byIris("Zelt"); page.look().done(); assertTrue(page.elsewhere is Elsewhere.Changed)
        byIris("Zelt, Lampe"); page.look().done(); assertNull(page.elsewhere)
    }

    @Test fun pinningAndMovingAreNoOtherVersion() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); notes.shelf.pin(one().id, true); page.look().done()
        assertNull(page.elsewhere); assertEquals(true, page.stored!!.pinned)
        page.save().done(); assertEquals("Zelt, Lampe", one().text)
    }

    @Test fun aDeletedNoteComesBackWithWhatWasWritten() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); notes.shelf.delete(setOf(page.stored!!.id)); page.save().done()
        assertEquals(Elsewhere.Deleted, page.elsewhere)
        page.leave().done(); assertEquals("something would be lost", Exit.Asked, page.exit)
        page.leaveWithMine().done(); assertEquals(Exit.Left, page.exit)
        assertEquals(setOf("Zelt, Lampe"), notes.texts())
    }

    @Test fun aDeletionThatIsTakenBackHoldsNothingUpAnyMore() {
        val page = open(noteOf("Zelt"))
        val gone = (notes.shelf.delete(setOf(page.stored!!.id)) as Answer.Done).step!!
        page.write("Zelt, Lampe"); page.save().done(); notes.shelf.undo(gone); page.look().done()
        assertNull(page.elsewhere); assertEquals("Zelt, Lampe", one().text)
    }

    @Test fun aDeletedNoteThatWasOnlyReadClosesUnasked() {
        val page = open(noteOf("Zelt"))
        notes.shelf.delete(setOf(page.stored!!.id)); page.look().done(); page.leave().done()
        assertEquals(Exit.Left, page.exit); assertEquals(emptySet<String>(), notes.texts())
    }

    @Test fun aFullStoreLosesNothing() {
        val page = open(noteOf("Zelt"))
        shelf.fails = true
        page.write("Zelt, Lampe"); page.save().done(); assertEquals(Saving.Failed(), page.saving)
        page.leave().done(); assertEquals(Exit.Asked, page.exit)
        page.stay(); shelf.fails = false; page.save().done()
        assertEquals(Saving.Done, page.saving); assertEquals("Zelt, Lampe", one().text)
        shelf.fails = true; page.write("Weg"); page.leaveWithout().done(); shelf.fails = false; page.close().done()
        assertEquals("Zelt, Lampe", one().text)
    }

    @Test fun theMenuClosesAndTheLastLettersAreStored() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); page.close().done()
        assertEquals("Zelt, Lampe", one().text)
    }

    @Test fun theMenuClosesWhileTwoVersionsWaitAndBothAreKept() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); byIris("Zelt, Kocher"); page.look().done(); page.close().done(); page.close().done()
        assertEquals(listOf("Zelt, Kocher", "Zelt, Lampe"), notes.book.all().notes.map { it.text }.sorted())
        notes.clear()
        val gone = open(noteOf("Zelt"))
        gone.write("Zelt, Lampe"); notes.shelf.delete(setOf(gone.stored!!.id)); gone.close().done()
        assertEquals("Zelt, Lampe", one().text)
    }

    /** A store that answers only when the test lets it. */
    private val gate = Semaphore(0)
    private val slow = object : NoteShelf by shelf {
        override fun note(id: String): Note? { gate.acquire(); return shelf.note(id) }
        override fun again(note: Note): Written { gate.acquire(); return shelf.again(note) }
    }
    private fun slowly(note: Note, what: (OpenNote) -> List<Job>) = Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { lane ->
        val page = OpenNote("page", null, note, slow, CoroutineScope(Dispatchers.Unconfined), lane)
        val jobs = what(page)
        gate.release(50); runBlocking { withTimeout(10_000) { jobs.forEach { it.join() } } }
        page
    }

    @Test fun whatIsTypedWhileThePageClosesIsStoredToo() {
        val page = slowly(noteOf("Zelt")) { page ->
            page.write("Zelt, Lampe")
            listOf(page.leave(), page.leave()).also { assertEquals(Exit.Leaving, page.exit); page.write("Zelt, Lampe, Seil") }
        }
        assertEquals(Exit.Left to "Zelt, Lampe, Seil", page.exit to one().text)
        // and in the moment in which it goes
        val last = open(one()); last.leave().done(); last.write("Seil"); last.close().done()
        assertEquals("Seil", one().text)
    }

    @Test fun twoTapsOnRestoreMakeOneNote() {
        val note = noteOf("Zelt"); notes.shelf.delete(setOf(note.id))
        slowly(note) { page -> listOf(page.look(), page.restore(), page.restore()) }
        assertEquals("Zelt", one().text)
    }

    @Test fun whatIsDeletedWhileTwoVersionsWaitComesBackAsThePersonHadIt() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); byIris("Zelt, Kocher"); page.look().done(); page.read(); page.delete().done()
        assertEquals(Exit.Deleted, page.exit)
        notes.shelf.undo((notes.shelf.delete(setOf(page.stored!!.id)) as Answer.Done).step!!)
        assertEquals("Zelt, Lampe", one().text)
    }

    @Test fun whatCannotBeStoredIsNotDeletedEither() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); page.read(); shelf.fails = true; page.delete().done()
        assertEquals(null to Saving.Failed(), page.exit to page.saving)
        shelf.fails = false; page.delete().done(); assertEquals(Exit.Deleted, page.exit)
    }

    @Test fun aStoreThatDoesNotOpenIsNoDeletion() {
        val page = open(noteOf("Zelt")); page.write("Zelt, Lampe")
        val home = File(ApplicationProvider.getApplicationContext<Context>().filesDir, "core"); val away = File(home.parentFile, "core-away")
        CoreBridge.reset(); CoreWorkspace.forget(); check(home.renameTo(away)); home.writeText("x")
        try {
            page.save().done(); page.look().done()
            assertEquals(null to Saving.Failed(), page.elsewhere to page.saving)
        } finally { home.delete(); away.renameTo(home); CoreWorkspace.forget() }
        page.save().done(); assertEquals("Zelt, Lampe", one().text)
    }

    @Test fun aTitleGivenElsewhereStaysWhenOnlyTheTextWasWritten() {
        val page = open(noteOf("Zelt"))
        page.write("Zelt, Lampe"); page.save().done()
        notes.shelf.write(one().id, "Packliste", null, null); page.write("Zelt, Lampe, Seil"); page.save().done()
        assertNull(page.elsewhere); assertEquals("Packliste", page.title.text.toString())
        assertEquals("Packliste" to "Zelt, Lampe, Seil", one().let { it.title to it.text })
        // also when the text is another one and the person keeps theirs
        notes.shelf.write(one().id, "Urlaub", "Zelt, Kocher", null); page.write("Zelt"); page.save().done(); page.keepMine().done()
        assertEquals("Urlaub" to "Zelt", one().let { it.title to it.text })
        page.title.setTextAndPlaceCursorAtEnd("Meine"); notes.shelf.write(one().id, "Ihre", null, null); page.save().done()
        assertTrue("both named it", page.elsewhere is Elsewhere.Changed)
    }

    private fun again(page: OpenNote, pages: OpenNotes) = with(pages.saver) { object : androidx.compose.runtime.saveable.SaverScope { override fun canBeSaved(value: Any) = true }.save(page)!! }
    private fun pages() = OpenNotes(shelf, Dispatchers.Unconfined, CoroutineScope(Dispatchers.Unconfined))

    @Test fun afterAndroidEndedTheAppThePageGoesOn() {
        val before = pages()
        val page = before.of(Editing(EntryKind.NOTE, note = noteOf("Zelt")))
        assertTrue("turned only", before.saver.restore(again(page, before)) === page)
        page.write("Zelt, Lampe")
        val after = pages().saver.restore(again(page, before))!!
        assertEquals("Zelt, Lampe", after.text.text)
        byIris("Zelt, Kocher"); after.look().done()
        assertTrue("what it was written on is known too", after.elsewhere is Elsewhere.Changed)
    }

    /** The store had it, but the app was gone before it heard so. */
    @Test fun aNewNoteIsNotMadeTwiceWhenTheAppEndsWhileItIsStored() {
        val before = pages()
        val page = before.of(Editing(EntryKind.NOTE)); page.write("Zelt")
        val kept = again(page, before)
        notes.add("Zelt")
        val after = pages().saver.restore(kept)!!
        after.save().done(); after.write("Zelt, Lampe"); after.save().done()
        assertEquals("Zelt, Lampe", one().text)
    }

    @Test fun aTextTooLongToKeepIsReadFromTheStore() {
        val long = "Zeile um Zeile.\n".repeat(5_000)
        val before = pages()
        val kept = again(before.of(Editing(EntryKind.NOTE, note = noteOf(long))), before)
        again(before.of(Editing(EntryKind.NOTE, note = noteOf("y".repeat(60_000)))), before)
        val after = pages().saver.restore(kept)!!
        after.look().done()
        assertEquals(long, after.text.text)
    }

    /** Whatever stands in a note: one change in one place leaves every other character as it was. */
    @Test fun theRestOfANoteStaysAsItWas() {
        val pieces = listOf("# ", "**", "*", "- [ ] ", "- [x] ", "\n", "\n\n", "> ", "`", "```\n", "1. ", "   ", "äöüß", "👩‍👩‍👧", "🇩🇪", "[a](", ")", "|", "<b>", "\t", "Wort ", "~~", "\\", "---\n")
        repeat(40) { seed ->
            val dice = Random(seed)
            val before = "A" + List(dice.nextInt(1, 40)) { pieces.random(dice) }.joinToString("") + "Z"
            notes.clear()
            val page = open(noteOf(before))
            val at = before.indices.filter { !before[it].isLowSurrogate() }.random(dice)
            runBlocking { page.text.write(at); page.text.part!!.field.edit { replace(at, at, "neu") } }
            page.read(); page.leave().done()
            assertEquals("$seed", before.replaceRange(at, at, "neu"), one().text)
        }
    }
}
