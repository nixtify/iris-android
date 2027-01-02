package app.iris.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreWorkspace
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        book.save(null, null, " ", "Packliste\nZelt")
        assertEquals("Packliste", one().title)
        assertTrue(one().untitled)
        assertEquals("Zelt", one().rest)
    }

    @Test fun aNewFirstLineIsTheNewNameUnlessTheNoteHasOneOfItsOwn() {
        book.save(null, null, "", "Packliste\nZelt")
        book.save(one(), null, "", "Packliste Sommer\nZelt")
        assertEquals("Packliste Sommer", one().title)
        book.save(one(), null, "Urlaub", one().text)
        assertEquals("Urlaub", one().title)
        assertEquals("Packliste Sommer\nZelt", one().rest)
        book.save(one(), null, "Urlaub", "Ganz anders")
        assertEquals("Urlaub", one().title)
    }

    @Test fun aLongFirstLineIsCutAfterAWordAndShownWhole() {
        val line = "Rezept für den Apfelkuchen von neulich mit Zimt und sehr viel Streuseln darauf"
        book.save(null, null, "", "$line\nMehl")
        assertEquals("Rezept für den Apfelkuchen von neulich mit Zimt und sehr", one().title)
        assertEquals(line, one().heading)
        assertEquals("Mehl", one().rest)
    }

    @Test fun savingWithoutAChangeIsNoStep() {
        book.save(null, null, "", "Packliste\nZelt")
        assertNull((book.save(one(), null, "", "Packliste\nZelt") as Answer.Done).step)
    }

    @Test fun anotherChangeOfTheSameNoteIsNotOverwritten() {
        book.save(null, null, "Urlaub", "Zelt")
        val open = one()
        book.save(open, null, "Sommerurlaub", "Zelt")
        book.save(open, null, "Urlaub", "Zelt, Kocher")
        assertEquals("Sommerurlaub", one().title)
        assertEquals("Zelt, Kocher", one().text)
    }

    @Test fun theSameChangedElsewhereIsAskedAboutFirst() {
        book.save(null, null, "", "Einkauf\nBrot")
        val open = one()
        book.save(open, null, "", "Einkauf\nBrot\nMilch")
        val answer = book.save(open, null, "", "Einkauf\nBrot\nEier")
        assertEquals("Einkauf\nBrot\nMilch", (answer as Answer.Changed).now.text)
        assertEquals("nothing happened yet", "Einkauf\nBrot\nMilch", one().text)
        assertTrue("the same on both sides is no question", book.save(open, null, "", "Einkauf\nBrot\nMilch") is Answer.Done)
        assertTrue("nothing written is no question", book.save(open, null, "", open.text) is Answer.Done)
        assertEquals("Einkauf\nBrot\nMilch", one().text)

        book.save(open, null, "", "Einkauf\nBrot\nEier", Clash.KeepBoth)
        assertEquals(setOf("Einkauf\nBrot\nMilch", "Einkauf\nBrot\nEier"), book.all().notes.map { it.text }.toSet())
        book.save(open, null, "", "Einkauf\nBrot\nEier, Reis", Clash.Replace)
        assertEquals("Einkauf\nBrot\nEier, Reis", book.all().notes.single { it.id == open.id }.text)
    }

    @Test fun aTitleGivenElsewhereStaysWhenOnlyTheTextWasWritten() {
        book.save(null, null, "", "Zelt")
        val open = one()
        book.save(open, null, "Packliste", "Zelt")
        assertTrue(book.save(open, null, "", "Zelt, Kocher") is Answer.Done)
        assertEquals("Packliste" to "Zelt, Kocher", one().title to one().text)
    }

    @Test fun whatWasWrittenIntoADeletedNoteIsKept() {
        book.save(null, null, "", "Zelt")
        val open = one()
        notes.shelf.delete(setOf(open.id))
        book.save(open, null, "", "Zelt\nKocher")
        assertEquals("Zelt\nKocher", one().text)
    }

    @Test fun aNewNoteGoesIntoItsFolderOrToTheTopWhenThatIsGone() {
        notes.shelf.create(null, "Schule")
        val school = notes.shelf.folders().single().id
        book.save(null, school, "", "Zelt")
        assertEquals("Zelt", notes.shelf.folder(school)!!.notes.single().name)
        notes.shelf.delete(setOf(school))
        book.save(null, school, "", "Lampe")
        assertEquals("Lampe", notes.shelf.folder(null)!!.notes.single().name)
    }

    @Test fun deletingAndItsUndoCanBothBeTakenBack() {
        book.save(null, null, "Urlaub", "Zelt")
        val gone = notes.shelf.delete(setOf(one().id)).step()
        assertEquals(emptyList<Note>(), book.all().notes)
        val back = notes.shelf.undo(gone) as Undone.Back
        assertEquals("Urlaub", one().title)
        assertEquals(emptyList<String>(), back.lost)
        notes.shelf.undo(back.step)
        assertEquals(emptyList<Note>(), book.all().notes)
    }

    @Test fun anUndoThatComesTooLateChangesNothing() {
        book.save(null, null, "", "Zelt")
        val step = book.save(one(), null, "", "Zelt, Kocher").step()
        book.save(one(), null, "", "Zelt, Kocher, Lampe")
        assertEquals(Undone.Late, notes.shelf.undo(step))
        assertEquals("Zelt, Kocher, Lampe", one().text)
    }

    @Test fun titlesThatCannotBeAreRefusedWithTheirReason() {
        assertEquals(Answer.Refused(Refusal.TitleTooLong), book.save(null, null, "x".repeat(201), "Zelt"))
        assertEquals(Answer.Refused(Refusal.TitleUnusable), book.save(null, null, "a\u202Eb", "Zelt"))
        assertEquals(emptyList<Note>(), book.all().notes)
    }

    /** Pasted text that was cut may end with half an emoji. */
    @Test fun halfACharacterIsStoredAsUnreadable() {
        assertTrue(book.save(null, null, "Titel \uD83D", "Text 👍 \uDC4D") is Answer.Done)
        assertEquals("Titel \uFFFD" to "Text 👍 \uFFFD", one().title to one().text)
        assertTrue(book.save(one(), null, one().title, "Mehr \uD83D") is Answer.Done)
        assertEquals("Mehr \uFFFD", one().text)
    }

    @Test fun aTextOfAnyLengthIsKeptWhole() {
        val text = "Zeile mit „Umlauten“ äöü\n".repeat(4_000)
        book.save(null, null, "", text)
        assertEquals(text, one().text)
    }

    @Test fun everyChangeIsHeard() {
        val before = CoreWorkspace.changes.value
        book.save(null, null, "", "Zelt")
        assertTrue(CoreWorkspace.changes.value > before)
    }
}
