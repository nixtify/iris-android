package app.iris.notes

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreBridge
import app.iris.core.CoreWorkspace.Access
import app.iris.ui.list.Sorting
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pages' questions and changes against the core itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CoreShelfTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val notes = NoteFixtures(context)
    private val shelf = notes.shelf

    @Before fun empty() { java.util.Locale.setDefault(java.util.Locale.ENGLISH); notes.clear(); context.getSharedPreferences("iris-notes", 0).edit().clear().commit() }
    @After fun leave() = notes.clear()

    private fun folder(name: String, parent: String? = null): String { shelf.create(parent, name).step(); return shelf.folder(parent)!!.folders.single { it.name == name }.id }
    private fun note(title: String, folder: String? = null, text: String = ""): String { shelf.end((shelf.begin(folder, title, text) as Written.Done).step); return shelf.folder(folder)!!.notes.single { it.name == title }.id }
    private fun Answer.step() = (this as Answer.Done).step!!
    private fun why(answer: Answer) = (answer as Answer.Refused).why
    private fun names(folder: String?) = shelf.folder(folder)!!.let { it.folders + it.notes }.map { it.name }

    @Test fun aFolderKnowsItsWayAndWhatIsBelowIt() {
        val school = folder("Schule"); val maths = folder("Mathe", school)
        note("Pythagoras", maths, "Ein Satz\nüber Dreiecke"); note("Termine", school)
        val top = shelf.folder(null)!!
        assertEquals(listOf(FolderLine(school, "Schule", 2)), top.folders)
        assertEquals(TopLevelSorting to 2, top.sorting to top.count)
        val open = shelf.folder(maths)!!
        assertEquals(Place(maths, "Mathe") to listOf(Place(null, ""), Place(school, "Schule")), open.at to open.above)
        assertEquals("Ein Satz", open.notes.single().preview)
        assertNull(shelf.folder("weg"))
    }

    /** Deleted as a whole, the next note without a place would make another one, and undoing would find its name taken. */
    @Test fun theFolderForNotesWithoutAPlaceIsOnlyEmptied() {
        notes.old("a", "Alt"); notes.old("b", "Auch alt")
        val inbox = shelf.folder(null)!!.folders.single()
        assertEquals(Triple("Inbox", 2, true), Triple(inbox.name, inbox.notes, inbox.stays))
        note("Regeln", folder("Spiele", inbox.id)); val other = note("Oben")
        val step = shelf.delete(setOf(inbox.id, other)).step()
        val top = shelf.folder(null)!!
        assertEquals(listOf(FolderLine(inbox.id, "Inbox", 0, isInbox = true)) to emptyList<NoteLine>(), top.folders to top.notes)
        assertEquals(emptyList<String>(), names(inbox.id))
        assertEquals(Undone.Back::class, shelf.undo(step)::class)
        assertEquals(listOf("Alt", "Auch alt", "Oben", "Regeln"), notes.book.all().notes.map { it.title }.sorted())
        // nothing in it: then it goes like any other
        shelf.delete(setOf(inbox.id)).step(); shelf.delete(setOf(inbox.id)).step()
        assertEquals(emptyList<FolderLine>(), shelf.folder(null)!!.folders)
    }

    @Test fun eachLevelKeepsItsOwnOrder() {
        val school = folder("Schule")
        for (name in listOf("b", "c", "a")) { note(name, school); note(name) }
        shelf.sort(school, Sorting(NoteSort.Name, true)); shelf.sort(null, Sorting(NoteSort.Name, false))
        assertEquals(listOf("c", "b", "a"), names(school))
        assertEquals(listOf("Schule", "a", "b", "c"), names(null))
        assertEquals(Sorting(NoteSort.Name, true), shelf.folder(school)!!.sorting)
        // another page asks anew
        assertEquals(Sorting(NoteSort.Name, false), CoreShelf(context).folder(null)!!.sorting)
    }

    @Test fun aLineStaysWhereItWasPut() {
        val school = folder("Schule"); val home = folder("Haushalt")
        val ids = listOf("a", "b", "c").associateWith { note(it) }
        shelf.sort(null, Sorting(NoteSort.Manual, false))
        fun line(id: String) = shelf.folder(null)!!.line(id)!!
        shelf.place(line(ids["a"]!!), null, ids["c"]); assertEquals(listOf("b", "c", "a"), names(null).drop(2))
        shelf.place(line(ids["a"]!!), null, null); assertEquals(listOf("a", "b", "c"), names(null).drop(2))
        shelf.place(line(school), null, home); assertEquals(listOf("Haushalt", "Schule"), names(null).take(2))
    }

    @Test fun foldersComeAsATree() {
        val school = folder("Schule"); val maths = folder("Mathe", school); folder("Geometrie", maths); folder("Haushalt")
        shelf.sort(null, Sorting(NoteSort.Name, true))
        assertEquals(listOf("Schule" to 0, "Mathe" to 1, "Geometrie" to 2, "Haushalt" to 0), shelf.folders().map { it.name to it.depth })
    }

    @Test fun foldersAndNotesMoveAndGoTogether() {
        val school = folder("Schule"); val maths = folder("Mathe", school); note("Pythagoras", maths); val list = note("Packliste")
        val trip = folder("Urlaub")
        val moved = shelf.move(setOf(maths, list), trip).step()
        assertEquals(listOf("Mathe", "Packliste"), names(trip))
        val gone = shelf.delete(setOf(trip, school)).step()
        assertEquals(emptyList<String>(), names(null))
        shelf.undo(gone); assertEquals(setOf("Schule", "Urlaub"), names(null).toSet())
        shelf.undo(moved); assertEquals(listOf("Mathe"), names(school))
    }

    @Test fun whatCannotBeSaysWhichAndWhy() {
        val school = folder("Schule"); val maths = folder("Mathe", school); val other = folder("mathe")
        assertEquals(Refusal.NameTaken("SCHULE"), why(shelf.create(null, "SCHULE")))
        assertEquals(Refusal.NameTaken("Schule"), why(shelf.rename(other, "Schule")))
        assertEquals(Refusal.NameTaken("Mathe"), why(shelf.move(setOf(maths), null)))
        assertEquals(Refusal.NameTooLong("x".repeat(81), 80), why(shelf.create(null, "x".repeat(81))))
        assertEquals(Refusal.NameUnusable("a\u202Eb"), why(shelf.rename(school, "a\u202Eb")))
        assertEquals(Refusal.InItself, why(shelf.move(setOf(school), maths)))
        shelf.delete(setOf(other))
        assertEquals(Refusal.Gone, why(shelf.rename(other, "Bio")))
        val note = note("Termine")
        assertEquals(Refusal.NameTooLong("y".repeat(41), 40), why(shelf.tag(setOf(note), setOf("Bio", "y".repeat(41)), emptySet())))
        assertEquals("nothing of a refused change is there", emptyList<TagUse>(), shelf.tags(setOf(note)))
    }

    @Test fun tagsAreGivenAndTakenForSeveralNotesAtOnce() {
        val a = note("a"); val b = note("b"); note("c")
        shelf.tag(setOf(a), setOf("Schule"), emptySet())
        shelf.tag(setOf(a, b), setOf("Bio"), setOf("Schule"))
        assertEquals(listOf(TagUse("Bio", 2), TagUse("Schule", 0)), shelf.tags(setOf(a, b)))
        assertEquals(listOf("Bio"), shelf.folder(null)!!.notes.first { it.id == b }.tags)
        val taken = shelf.tag(setOf(a, b), emptySet(), setOf("Bio")).step()
        assertEquals(0, shelf.tags(setOf(a, b)).first().carriers)
        shelf.undo(taken)
        assertEquals(2, shelf.tags(setOf(a, b)).first().carriers)
    }

    @Test fun whatIsPinnedStandsFirst() {
        val a = note("a"); note("b")
        shelf.sort(null, Sorting(NoteSort.Name, true))
        shelf.pin(a, true); assertEquals(listOf("a", "b"), names(null))
        shelf.pin(a, false); assertEquals(listOf("b", "a"), names(null))
    }

    @Test fun aSearchMarksItsWordsAndNamesWhatItLeftOut() {
        val school = folder("Schule"); val bio = folder("Bio", school)
        note("Ausflug", bio, "Treffen vor dem Museum")
        val found = shelf.search("museum xy")
        assertEquals(listOf("xy") to 1, found.leftOut to found.total)
        assertEquals(listOf("Schule", "Bio"), found.first.single().folder)
        assertEquals("Museum", found.first.single().found.single { it.hit }.text)
        assertEquals(emptyList<String>(), shelf.search("museum").leftOut)
    }

    @Test fun whileNotesCannotMoveAllOfThemStandAtTheTop() {
        notes.old("a", "Packliste\nZelt, Lampe")
        notes.stuck {
            val top = shelf.folder(null)!!
            assertEquals(Access.ReadOnly to listOf("Packliste" to "Zelt, Lampe"), top.access to top.notes.map { it.name to it.preview })
            assertEquals("Packliste\nZelt, Lampe", shelf.note("a")!!.text)
        }
        // then they lie in a folder of their own
        val inbox = shelf.folder(null)!!
        assertEquals(Access.Full to 0, inbox.access to inbox.notes.size)
        assertEquals("a", shelf.folder(inbox.folders.single().id)!!.notes.single().id)
    }

    @Test fun aStoreThatDoesNotOpenSaysSo() {
        CoreBridge.reset(); File(context.filesDir, "core").writeText("")
        assertEquals(Access.Closed, shelf.folder(null)!!.access)
        File(context.filesDir, "core").delete()
    }

    @Test fun aThousandNotesAreReadInAMoment() {
        val home = folder("Haushalt")
        val core = NotesCore(context)
        repeat(10) { core.apply(List(100) { i -> change("note.create", "folder_id" to home, "title" to "Notiz $it-$i", "body" to "Zeile dazu\n".repeat(20)) }) }
        shelf.folder(home)
        val began = System.nanoTime()
        assertEquals(1_000, shelf.folder(home)!!.notes.size)
        val read = (System.nanoTime() - began) / 1_000_000
        println("1000 notes in $read ms")
        assert(read < 2_000) { "$read ms" }
    }
}
