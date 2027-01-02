package app.iris.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreWorkspace
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reading, writing and taking back notes for the pages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class NoteBookTest {
    private val notes = NoteFixtures(ApplicationProvider.getApplicationContext<Context>())
    private val book = notes.book

    @Before fun empty() = notes.clear()
    @After fun leave() = notes.clear()

    private fun one() = book.all().notes.single()
    private fun Answer.step() = (this as Answer.Done).step!!

    @Test fun aNoteWithoutATitleIsNamedByItsFirstLine() {
        notes.save(null, null, " ", "Packliste\nZelt")
        assertEquals("Packliste", one().title)
        assertTrue(one().untitled)
        assertEquals("Zelt", one().rest)
    }

    @Test fun aNewFirstLineIsTheNewNameUnlessTheNoteHasOneOfItsOwn() {
        notes.save(null, null, "", "Packliste\nZelt")
        notes.save(one(), null, "", "Packliste Sommer\nZelt")
        assertEquals("Packliste Sommer", one().title)
        notes.save(one(), null, "Urlaub", one().text)
        assertEquals("Urlaub", one().title)
        assertEquals("Packliste Sommer\nZelt", one().rest)
        notes.save(one(), null, "Urlaub", "Ganz anders")
        assertEquals("Urlaub", one().title)
    }

    @Test fun aLongFirstLineIsCutAfterAWordAndShownWhole() {
        val line = "Rezept für den Apfelkuchen " + "mit Streuseln ".repeat(20).trim()
        notes.save(null, null, "", "$line\nMehl")
        assertEquals("Rezept für den Apfelkuchen " + "mit Streuseln ".repeat(12) + "mit", one().title)
        assertEquals(line, one().heading)
        assertEquals("Mehl", one().rest)
    }

    /** As the core names a note that was only spoken. */
    @Test fun aTitleThatTheCoreMadeIsNoneOfItsOwn() {
        val line = "Rezept für den Apfelkuchen von neulich mit Zimt und sehr viel Streuseln darauf"
        notes.save(null, null, "Rezept für den Apfelkuchen von neulich mit Zimt und sehr", "$line\nMehl")
        assertTrue(one().untitled)
        assertEquals(line, one().heading)
    }

    @Test fun signsOfMarkdownAreNoPartOfATitle() {
        for ((text, title) in listOf("# Packliste\nZelt" to "Packliste", "- [ ] **Milch** und [Brot](https://example.org)" to "Milch und Brot", "\n\n> Ein Zitat" to "Ein Zitat", "```\nval a = 1\n```" to "val a = 1", "---" to "---", "1. Eins\n2. Zwei" to "Eins", "24. Dezember Oma anrufen" to "24. Dezember Oma anrufen", "1. Mai Demo" to "1. Mai Demo", "24. Dezember\n25. Dezember" to "24. Dezember")) {
            assertEquals(title, Note.titleOf(text))
            val note = (notes.save(null, null, "", text) as Written.Done).note
            assertTrue(text, note.untitled); assertEquals("", note.ownTitle)
        }
    }

    @Test fun whatIsWrittenInOneGoIsOneStep() {
        val made = book.begin(null, "Zelt", "Zelt") as Written.Done
        book.write(made.note.id, null, "Zelt, Kocher", made.step)
        val last = book.write(made.note.id, "Packliste", "Zelt, Kocher, Lampe", made.step) as Written.Done
        assertEquals(made.step, last.step)
        assertEquals("Packliste" to "Zelt, Kocher, Lampe", last.note.title to last.note.text)
        notes.shelf.end(last.step)
        // what comes after the end is another step
        val later = book.write(made.note.id, null, "Alles", made.step) as Written.Done
        assertTrue(later.step != made.step)
        notes.shelf.end(later.step)
        assertTrue(notes.shelf.undo(later.step) is Undone.Back)
        assertEquals("Zelt, Kocher, Lampe", one().text)
        assertTrue(notes.shelf.undo(made.step) is Undone.Back)
        assertEquals(emptyList<Note>(), book.all().notes)
    }

    @Test fun aDeletedNoteIsMadeAgainWithAllThatBelongsToIt() {
        notes.shelf.create(null, "Urlaub"); val folder = notes.shelf.folders().single().id
        val id = (notes.save(null, folder, "Packliste", "Zelt") as Written.Done).note.id
        notes.shelf.pin(id, true); notes.shelf.tag(setOf(id), setOf("Sommer"), emptySet())
        val gone = book.note(id)!!
        assertEquals(folder to listOf("Urlaub"), gone.folder to gone.path)
        notes.shelf.delete(setOf(id))
        val back = (book.again(gone) as Written.Done).note
        assertEquals(gone.copy(id = back.id, created = back.created, modified = back.modified), back)
    }

    @Test fun aNoteThatIsGoneCannotBeWritten() {
        val id = notes.add("Zelt").single()
        notes.shelf.delete(setOf(id))
        assertEquals(Written.Refused(Refusal.Gone), book.write(id, null, "Zelt, Kocher", null))
    }

    @Test fun aNewNoteGoesIntoItsFolderOrToTheTopWhenThatIsGone() {
        notes.shelf.create(null, "Schule")
        val school = notes.shelf.folders().single().id
        notes.save(null, school, "", "Zelt")
        assertEquals("Zelt", notes.shelf.folder(school)!!.notes.single().name)
        notes.shelf.delete(setOf(school))
        notes.save(null, school, "", "Lampe")
        assertEquals("Lampe", notes.shelf.folder(null)!!.notes.single().name)
    }

    @Test fun deletingAndItsUndoCanBothBeTakenBack() {
        notes.save(null, null, "Urlaub", "Zelt")
        val gone = notes.shelf.delete(setOf(one().id)).step()
        assertEquals(emptyList<Note>(), book.all().notes)
        val back = notes.shelf.undo(gone) as Undone.Back
        assertEquals("Urlaub", one().title)
        assertEquals(emptyList<String>(), back.lost)
        notes.shelf.undo(back.step)
        assertEquals(emptyList<Note>(), book.all().notes)
    }

    @Test fun anUndoThatComesTooLateChangesNothing() {
        notes.save(null, null, "", "Zelt")
        val step = (notes.save(one(), null, "", "Zelt, Kocher") as Written.Done).step
        notes.save(one(), null, "", "Zelt, Kocher, Lampe")
        assertEquals(Undone.Late, notes.shelf.undo(step))
        assertEquals("Zelt, Kocher, Lampe", one().text)
    }

    @Test fun titlesThatCannotBeAreRefusedWithTheirReason() {
        assertEquals(Written.Refused(Refusal.TitleTooLong), book.begin(null, "x".repeat(201), "Zelt"))
        assertEquals(Written.Refused(Refusal.TitleUnusable), book.begin(null, "a\u202Eb", "Zelt"))
        assertEquals(emptyList<Note>(), book.all().notes)
    }

    /** Pasted text that was cut may end with half an emoji. */
    @Test fun halfACharacterIsStoredAsUnreadable() {
        assertTrue(notes.save(null, null, "Titel \uD83D", "Text 👍 \uDC4D") is Written.Done)
        assertEquals("Titel \uFFFD" to "Text 👍 \uFFFD", one().title to one().text)
        assertTrue(notes.save(one(), null, one().title, "Mehr \uD83D") is Written.Done)
        assertEquals("Mehr \uFFFD", one().text)
    }

    @Test fun aTextOfAnyLengthIsKeptWhole() {
        val text = "Zeile mit „Umlauten“ äöü\n".repeat(4_000)
        notes.save(null, null, "", text)
        assertEquals(text, one().text)
    }

    @Test fun everyChangeIsHeard() {
        val before = CoreWorkspace.changes.value
        notes.save(null, null, "", "Zelt")
        assertTrue(CoreWorkspace.changes.value > before)
    }
}
