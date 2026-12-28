package app.iris.lists

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreBridge
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.core.CoreWorkspace.Part
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.notes.NoteFixtures
import app.iris.notes.NotesFailed
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The lists from before the core kept them move into it, and nothing on them is lost on the way, wherever the way ends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ListTakeoverTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val lists = ListFixtures(context)
    private val notes = NoteFixtures(context)
    private val store = LocalStore(context)

    /** As far as the lists go, the app ends here and starts again. */
    private fun restart() = CoreBridge.reset()

    /** In the old table the last one made stood on top. */
    private fun fill() {
        lists.old("a", "Milch", at = 1_700_000_000_000)
        lists.old("b", "Brot, geschnitten (2 Stück)", at = 1_700_000_100_000)
        lists.old("c", "Eier", done = true, at = 1_700_000_200_000)
        lists.old("d", "Kreppband 🎨", "Baumarkt", at = 1_700_000_300_000)
        lists.old("e", "Milch", "Packliste Sommer", at = 0)
    }

    private val everything = setOf(
        Triple("Einkauf", "Milch", false), Triple("Einkauf", "Brot, geschnitten (2 Stück)", false), Triple("Einkauf", "Eier", true),
        Triple("Baumarkt", "Kreppband 🎨", false), Triple("Packliste Sommer", "Milch", false),
    )

    private fun shown() = lists.items().map { (list, item) -> Triple(list, item.title, item.done) }

    private fun assertAllThere() { assertEquals(everything, shown().toSet()); assertEquals("each once", everything.size, shown().size) }

    @Before fun empty() { lists.clear(); store.all().forEach { store.delete(it.id) } }
    @After fun leave() = empty()

    @Test fun everyEntryMovesToItsListWithItsStateAndItsId() {
        fill()
        assertEquals(Access.Full, lists.book.all().access)
        assertAllThere()
        assertEquals(setOf("a", "b", "c", "d", "e"), lists.items().map { it.second.id }.toSet())
        assertEquals(emptyList<String>(), lists.oldRows())
    }

    @Test fun whatWasOnTopStaysOnTopAndWhatIsDoneGoesBelow() {
        fill()
        val before = store.all(EntryKind.LIST_ITEM).filter { it.collection == "Einkauf" }.sortedByDescending { it.pending }.map { it.title }
        assertEquals(before, lists.book.all().lists.single { it.name == "Einkauf" }.shown.map { it.title })
    }

    @Test fun everythingElseInTheTableStays() {
        val rest = listOf(
            LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Müll", dueAt = 4_000_000_000_000),
            LocalEntry(id = "t", kind = EntryKind.TIMER, title = "Tee", dueAt = 4_000_000_000_000, durationMs = 60_000),
        )
        rest.forEach(store::put)
        fill()
        lists.book.all()
        assertEquals(rest.map { it.id }.toSet(), store.all().map { it.id }.toSet())
    }

    @Test fun whenTheOldOnesCannotGoAllAreShownOnceAndTheNextStartGoesOn() {
        fill()
        notes.stuck {
            repeat(2) {
                assertEquals(Access.ReadOnly, lists.book.all().access)
                assertAllThere()
                assertNull("nobody may change lists that are in two places", CoreWorkspace.ready(context, Part.Lists))
                restart()
            }
            assertEquals(5, lists.oldRows().size)
            assertThrows(NotesFailed::class.java) { lists.book.check("a", true) }
        }
        assertEquals(Access.Full, lists.book.all().access)
        assertAllThere()
        assertEquals(emptyList<String>(), lists.oldRows())
    }

    /** With the lists still outside, the core would call them empty and begin a second one of the same name. */
    @Test fun aPartThatIsStuckKeepsTheCoreOutButNotThePageOfTheOther() {
        notes.old("n", "Geschenkideen")
        assertEquals(Access.Full, notes.book.all().access)
        fill()
        restart()
        notes.stuck {
            assertEquals(Access.ReadOnly, lists.book.all().access)
            assertEquals(Access.Full, notes.book.all().access)
            assertEquals(listOf("Geschenkideen"), notes.add("Geschenkideen und mehr").let { notes.texts().filter { text -> text == "Geschenkideen" } })
            assertNull(CoreWorkspace.whole(context))
        }
        assertNotNull(CoreWorkspace.whole(context))
        assertAllThere()
    }

    /** Half an emoji, as pasted text that was cut can end with. The old table kept it, the way into the core cannot. */
    @Test fun halfACharacterHoldsNothingUp() {
        lists.old("a", "Gut 👍"); lists.old("b", "Kaputt \uD83D")
        assertEquals(Access.Full, lists.book.all().access)
        assertEquals(mapOf("a" to "Gut 👍", "b" to "Kaputt \uFFFD"), lists.items().associate { it.second.id to it.second.title })
        assertEquals(emptyList<String>(), lists.oldRows())
    }

    @Test fun aSecondStartDoublesNothingAndBringsNothingBack() {
        fill()
        lists.book.delete(listOf("a"))
        lists.book.check("b", true)
        restart()
        assertEquals(everything - Triple("Einkauf", "Milch", false) - Triple("Einkauf", "Brot, geschnitten (2 Stück)", false) + Triple("Einkauf", "Brot, geschnitten (2 Stück)", true), shown().toSet())
        assertEquals(4, shown().size)
    }

    @Test fun aFileThatDoesNotOpenLeavesTheOldListsInSight() {
        fill()
        // a file lies where the directory should be
        File(context.filesDir, "core").apply { deleteRecursively(); writeText("") }
        assertEquals(Access.Closed, lists.book.all().access)
        assertAllThere()
        assertEquals(5, lists.oldRows().size)
        File(context.filesDir, "core").delete()
        assertEquals("tried again without a restart", Access.Full, lists.book.all().access)
        assertAllThere()
    }

    @Test fun aFileOfANewerAppIsLeftAsItIs() {
        lists.fill("Schon im Speicher")
        restart()
        SQLiteDatabase.openDatabase(File(context.filesDir, "core/workspace.db").path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version = 9_999 }
        lists.old("a", "Noch im alten")
        assertEquals(Access.Newer, lists.book.all().access)
        assertEquals(listOf("Noch im alten"), lists.titles())
        assertEquals(listOf("a"), lists.oldRows())
    }

    @Test fun theCoreGetsTheListsOnceTheyHaveMoved() {
        fill()
        assertNotNull(CoreBridge.agent(context))
        assertEquals("loading the core moves them", emptyList<String>(), lists.oldRows())
    }
}
