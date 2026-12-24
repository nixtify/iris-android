package app.iris.notes

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreBridge
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.core.wellFormed
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import java.io.File
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The notes from before the core kept them move into it, and none is lost on the way, wherever the way ends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TakeoverTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val notes = NoteFixtures(context)
    private val file get() = File(context.filesDir, "core/workspace.db")

    /** As far as the notes go, the app ends here and starts again. */
    private fun restart() = CoreBridge.reset()

    private fun fill() {
        notes.old("a", "Geschenkideen\nPuzzle, Kochbuch", 1_700_000_000_000)
        notes.old("b", "Nur eine Zeile", 1_700_000_100_000)
        notes.old("c", "  \n\n  Eingerückt\n\tund 👩‍👩‍👧 mit „Zeichen“ \u0000 darin", 0)
        notes.old("d", "x".repeat(500), 1_700_000_200_000)
    }

    private val texts = setOf("Geschenkideen\nPuzzle, Kochbuch", "Nur eine Zeile", "  \n\n  Eingerückt\n\tund 👩‍👩‍👧 mit „Zeichen“ \u0000 darin", "x".repeat(500))

    @Before fun empty() { notes.clear(); notes.store.all().forEach { notes.store.delete(it.id) } }
    @After fun leave() = empty()

    @Test fun everyNoteMovesWithItsTextItsTimeAndItsId() {
        fill()
        val shown = notes.book.all()
        assertEquals(Access.Full, shown.access)
        assertEquals(texts, shown.notes.map { it.text }.toSet())
        assertEquals(setOf("a", "b", "c", "d"), shown.notes.map { it.id }.toSet())
        assertEquals(Instant.ofEpochMilli(1_700_000_000_000), shown.notes.first { it.id == "a" }.created)
        assertEquals("Geschenkideen", shown.notes.first { it.id == "a" }.title)
        assertEquals(emptyList<String>(), notes.oldRows())
    }

    @Test fun everythingElseInTheTableStays() {
        val rest = listOf(
            LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Müll", dueAt = 4_000_000_000_000),
            LocalEntry(id = "t", kind = EntryKind.TIMER, title = "Tee", dueAt = 4_000_000_000_000, durationMs = 60_000),
            LocalEntry(id = "l", kind = EntryKind.LIST_ITEM, title = "Milch", collection = "Einkauf"),
        )
        rest.forEach(notes.store::put)
        val before = notes.store.all().toSet()
        fill()
        notes.book.all()
        assertEquals(before, notes.store.all().toSet())
    }

    @Test fun whenTheOldOnesCannotGoAllAreShownOnceAndTheNextStartGoesOn() {
        fill()
        notes.stuck {
            repeat(2) {
                val shown = notes.book.all()
                assertEquals(Access.ReadOnly, shown.access)
                assertEquals(texts.size, shown.notes.size)
                assertEquals(texts, shown.notes.map { it.text }.toSet())
                assertNull("nobody may change notes that are in two places", CoreWorkspace.ready(context))
                restart()
            }
            assertEquals(4, notes.oldRows().size)
            assertThrows(NotesFailed::class.java) { notes.shelf.delete(setOf("a")) }
        }
        val shown = notes.book.all()
        assertEquals(Access.Full, shown.access)
        assertEquals(texts.size, shown.notes.size)
        assertEquals(texts, shown.notes.map { it.text }.toSet())
        assertEquals(emptyList<String>(), notes.oldRows())
    }

    /** Half an emoji, as pasted text that was cut can end with. The old table kept it, the way into the core cannot. */
    @Test fun halfACharacterHoldsNothingUp() {
        notes.old("a", "Gut 👍"); notes.old("b", "Kaputt \uD83D")
        val shown = notes.book.all()
        assertEquals(Access.Full, shown.access)
        assertEquals(mapOf("a" to "Gut 👍", "b" to "Kaputt \uFFFD"), shown.notes.associate { it.id to it.text })
        assertEquals(emptyList<String>(), notes.oldRows())
    }

    @Test fun onlyHalvesOfCharactersBecomeUnreadable() {
        assertEquals("\uFFFD auch \uFFFD\uFFFD so 👍", "\uDC4D auch \uDC4D\uD83D so 👍".wellFormed())
        assertEquals("", "".wellFormed()); assertEquals("👩‍👩‍👧 Zeile\n\u0000", "👩‍👩‍👧 Zeile\n\u0000".wellFormed())
    }

    @Test fun aSecondStartDoublesNothingAndBringsNothingBack() {
        fill()
        notes.book.all()
        notes.shelf.delete(setOf("b"))
        notes.book.save(notes.book.all().notes.first { it.id == "a" }, null, "", "Geschenkideen\nGutschein")
        restart()
        assertEquals(texts - "Nur eine Zeile" - "Geschenkideen\nPuzzle, Kochbuch" + "Geschenkideen\nGutschein", notes.texts())
        assertEquals(3, notes.book.all().notes.size)
    }

    @Test fun aFileThatDoesNotOpenLeavesTheOldNotesInSight() {
        fill()
        // a file lies where the directory should be
        File(context.filesDir, "core").apply { deleteRecursively(); writeText("") }
        val shown = notes.book.all()
        assertEquals(Access.Closed, shown.access)
        assertEquals(texts, shown.notes.map { it.text }.toSet())
        assertEquals(4, notes.oldRows().size)
        File(context.filesDir, "core").delete()
        assertEquals("tried again without a restart", Access.Full, notes.book.all().access)
        assertEquals(texts, notes.texts())
    }

    @Test fun aFileOfANewerAppIsLeftAsItIs() {
        notes.add("Schon im Speicher")
        restart()
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version = 9_999 }
        notes.old("a", "Noch im alten")
        val shown = notes.book.all()
        assertEquals(Access.Newer, shown.access)
        assertEquals(listOf("Noch im alten"), shown.notes.map { it.text })
        assertEquals(listOf("a"), notes.oldRows())
    }

    @Test fun theOldTableTakesNoNoteAnyMore() {
        assertThrows(IllegalArgumentException::class.java) { notes.store.put(LocalEntry(kind = EntryKind.NOTE, title = "Verirrt")) }
        assertTrue(notes.oldRows().isEmpty())
    }

    @Test fun theCoreGetsTheNotesOnceTheyHaveMoved() {
        fill()
        assertNotNull(CoreBridge.agent(context))
        assertEquals("loading the core moves them", emptyList<String>(), notes.oldRows())
    }
}
