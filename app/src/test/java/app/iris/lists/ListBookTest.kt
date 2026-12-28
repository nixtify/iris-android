package app.iris.lists

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Part
import app.iris.notes.Answer
import app.iris.notes.NotesCore
import app.iris.notes.Refusal
import app.iris.notes.Undone
import app.iris.notes.change
import app.iris.notes.query
import java.util.Locale
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reading, writing and taking back what is on the lists, for the pages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ListBookTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val lists = ListFixtures(context)
    private val book = lists.book
    private val core = NotesCore(context, Part.Lists)

    @Before fun empty() = lists.clear()
    @After fun leave() = lists.clear()

    private fun list(name: String = "Einkauf") = book.all().lists.single { it.name == name }
    private fun Answer.step() = (this as Answer.Done).step!!
    private fun open(title: String, list: String = "Einkauf") = lists.item(title).let { OpenedItem(it.id, it.title, list) }
    private fun make(what: String, vararg with: Pair<String, Any?>) = core.apply(change(what, *with)).also { check(it is Answer.Done) { it } }
    /** [title] below [parent]. */
    private fun below(parent: String, title: String) = make("item.create", "parent_id" to lists.item(parent).id, "title" to title)

    @Test fun whatIsAddedGoesToTheEndInItsOrder() {
        book.add("Einkauf", listOf("Milch", "Brot"))
        book.add("Einkauf", listOf("Eier"))
        assertEquals(listOf("Milch", "Brot", "Eier"), list().items.map { it.title })
    }

    @Test fun aNewListAndItsFirstEntriesAreOneStep() {
        val step = book.add("Baumarkt", listOf("Schrauben", "Dübel")).step()
        assertEquals(listOf("Baumarkt"), lists.names())
        assertTrue(book.undo(step) is Undone.Back)
        assertEquals("the list goes with them", emptyList<String>(), lists.names())
    }

    @Test fun nothingStaysOfANewListWhenAnEntryIsRefused() {
        assertEquals(Answer.Refused(Refusal.TitleTooLong), book.add("Baumarkt", listOf("x".repeat(501))))
        assertEquals(emptyList<String>(), lists.names())
    }

    @Test fun theListIsFoundHoweverItIsWritten() {
        lists.fill("Milch")
        for (name in listOf("einkauf", " Einkauf ", "Einkaufsliste")) assertTrue(name, book.add(name, listOf(name.trim())) is Answer.Done)
        assertEquals(listOf("Einkauf"), lists.names())
        assertEquals(4, list().items.size)
    }

    /** The word for a list is part of this name: "Film" is another list. */
    @Test fun aListIsFirstLookedForByItsWholeName() {
        make("list.create", "name" to "Filmliste")
        make("list.create", "name" to "Film")
        book.add("Filmliste", listOf("Der alte Leuchtturm"))
        assertEquals(1, list("Filmliste").items.size)
        book.save(open("Der alte Leuchtturm", "Filmliste"), "Der neue Leuchtturm", "Filmliste")
        assertEquals(listOf("Der neue Leuchtturm"), list("Filmliste").items.map { it.title })
    }

    @Test fun amountRemarkAndSectionStandBelowTheTitle() {
        val id = book.add("Einkauf", listOf("Milch")).let { list().id }
        make("section.create", "list_id" to id, "name" to "Rewe")
        val section = core.ask(query("list", "id" to id, "here" to CoreWorkspace.here())).getJSONArray("sections").getJSONObject(0).getString("id")
        make("item.create", "section_id" to section, "title" to "Mehl", "content" to JSONObject().put("quantity", 1.5).put("unit", "kg").put("remark", "Type 405"))
        assertEquals("1,5 kg · Type 405 · Rewe", ListBook(context, Locale.GERMANY).items(listOf(lists.item("Mehl").id)).values.single().detail)
        assertEquals("1.5 kg · Type 405 · Rewe", ListBook(context, Locale.US).items(listOf(lists.item("Mehl").id)).values.single().detail)
        assertEquals("", lists.item("Milch").detail)
    }

    @Test fun savingWithoutAChangeIsNoStep() {
        lists.fill("Milch")
        assertNull((book.save(open("Milch"), "Milch", "Einkauf") as Answer.Done).step)
    }

    @Test fun anEntryIsRenamedAndMovedInOneStep() {
        lists.fill("Milch", "Farbe")
        val step = book.save(open("Farbe"), "Weiße Farbe", "Baumarkt").step()
        assertEquals(listOf("Einkauf" to "Milch", "Baumarkt" to "Weiße Farbe"), lists.items().map { it.first to it.second.title })
        book.undo(step)
        assertEquals(listOf("Einkauf" to "Milch", "Einkauf" to "Farbe"), lists.items().map { it.first to it.second.title })
    }

    @Test fun whatWasWrittenIntoADeletedEntryIsKept() {
        lists.fill("Milch")
        val opened = open("Milch")
        book.delete(listOf(opened.id))
        assertTrue(book.save(opened, "Hafermilch", "Einkauf") is Answer.Done)
        assertEquals(listOf("Hafermilch"), lists.titles())
    }

    @Test fun tickingTakesAlongWhatIsBelowAndShowsItAtTheEnd() {
        lists.fill("Kuchen", "Milch")
        below("Kuchen", "Mehl")
        book.check(lists.item("Kuchen").id, true)
        assertEquals(listOf("Milch" to false, "Kuchen" to true, "Mehl" to true), list().shown.map { it.title to it.done })
        assertEquals(1, list().open)
        book.check(lists.item("Mehl").id, false)
        assertEquals("what is above it opens too", listOf(false, false, false), list().items.map { it.done })
    }

    @Test fun clearingWhatIsDoneNamesNothingTwiceAndCanBeTakenBack() {
        lists.fill("Kuchen", "Milch", "Brot")
        below("Kuchen", "Mehl")
        book.check(lists.item("Kuchen").id, true); book.check(lists.item("Brot").id, true)
        assertEquals(listOf("Kuchen", "Brot"), list().doneOnTop.map { it.title })
        val step = book.delete(list().doneOnTop.map { it.id }).step()
        assertEquals(listOf("Milch"), lists.titles())
        assertTrue(book.undo(step) is Undone.Back)
        assertEquals(setOf("Kuchen" to true, "Mehl" to true, "Milch" to false, "Brot" to true), list().items.map { it.title to it.done }.toSet())
    }

    @Test fun aListGoesWithEverythingOnItAndComesBack() {
        lists.fill("Milch", "Brot")
        val step = book.deleteList(list().id).step()
        assertEquals(emptyList<String>(), lists.names())
        book.undo(step)
        assertEquals(listOf("Milch", "Brot"), list().items.map { it.title })
    }

    @Test fun anUndoThatComesTooLateChangesNothing() {
        lists.fill("Milch")
        val step = book.save(open("Milch"), "Hafermilch", "Einkauf").step()
        book.save(open("Hafermilch"), "Sojamilch", "Einkauf")
        assertEquals(Undone.Late, book.undo(step))
        assertEquals(listOf("Sojamilch"), lists.titles())
    }

    @Test fun whatIsGoneSaysSo() {
        lists.fill("Milch")
        val id = lists.item("Milch").id
        book.delete(listOf(id))
        assertEquals(Answer.Refused(Refusal.Gone), book.check(id, true))
        assertEquals(emptyMap<String, ListItem>(), book.items(listOf(id)))
    }

    /** Pasted text that was cut may end with half an emoji. */
    @Test fun halfACharacterIsStoredAsUnreadable() {
        lists.fill("Eis \uD83C")
        assertEquals(listOf("Eis \uFFFD"), lists.titles())
    }

    @Test fun everyChangeIsHeard() {
        val before = CoreWorkspace.changes.value
        lists.fill("Milch")
        assertTrue(CoreWorkspace.changes.value > before)
        assertTrue(JSONObject(CoreWorkspace.whole(context)!!.query("""{"get":"lists","here":${CoreWorkspace.here()}}""")).getBoolean("ok"))
    }
}
