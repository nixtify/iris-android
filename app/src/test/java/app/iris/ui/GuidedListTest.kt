package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import app.iris.local.LocalActions
import app.iris.local.LocalStore
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The questions Iris asks step by step for lists and reminders, and the ways to end them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class GuidedListTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val de = Locale.GERMAN
    private var actions = LocalActions(context)
    private fun say(text: String) = runBlocking { actions.handle(text, de) }
    private fun titles() = LocalStore(context).all(EntryKind.LIST_ITEM).map { it.title }.sorted()

    private fun clear() { val store = LocalStore(context); EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } }; actions = LocalActions(context) }
    private fun openList() { say("Erstelle einen neuen Eintrag"); say("Einkauf") }

    @Test fun endingWordsEndTheQuestionsAndAreNeverEntries() {
        val words = listOf("Nein", "Das war's", "Das war’s.", "Stop", "Stopp", "Vielen Dank", "Aus", "Das reicht", "Bin zufrieden", "Ist gut so", "Pfui", "Nein, danke", "Ja, das reicht.", "Halt")
        for (word in words) {
            clear(); openList()
            say("Lachs")
            assertTrue("a question is open after an entry", actions.awaitingAnswer)
            say("Und noch Butter auf die Liste")
            say(word)
            assertFalse("“$word” ends the questions", actions.awaitingAnswer)
            assertEquals("“$word” is not an entry", listOf("Butter", "Lachs"), titles())
        }
    }

    @Test fun yesAsksWhatElseAndAQuestionIsNoEntry() {
        clear(); openList(); say("Lachs")
        assertEquals("Was noch?", say("Ja")?.text)
        assertTrue(actions.awaitingAnswer)
        // Asking what is on the list answers the question; it is never added to the list.
        val read = say("Was steht alles auf der Liste Einkauf")
        assertNotNull(read)
        assertFalse(actions.awaitingAnswer)
        assertEquals(listOf("Lachs"), titles())
        assertTrue(read!!.card.toString().contains("Lachs"))
    }

    @Test fun remindersAreMadeFromTheWayTheyAreSpoken() {
        clear()
        val r = say("Ja, stelle mir eine Erinnerung oder erinnere mich an morgen 19.30 Uhr Döner essen gehen.")
        assertNotNull(r)
        val saved = LocalStore(context).all(EntryKind.REMINDER)
        assertEquals(listOf("Döner essen gehen"), saved.map { it.title })
    }

    @Test fun aListNamedInAWholeSentenceIsTheListMeant() {
        clear(); openList(); say("Lachs"); say("Das war's")
        LocalStore(context).put(app.iris.local.LocalEntry(kind = EntryKind.LIST_ITEM, title = "Zelda", collection = "Spiele")); actions = LocalActions(context)
        assertEquals("Auf welche Liste?", say("Setze Brot auf die Liste")?.text)
        say("Einkauf ist das, glaube ich")
        assertEquals(listOf("Brot", "Lachs", "Zelda"), titles())
    }

    @Test fun emptyingAListAsksAndThenEmptiesIt() {
        clear(); openList(); say("Lachs"); say("Das war's")
        val ask = say("Bitte lösche alle Einträge in der Liste Einkauf.")
        println(ask?.text)
        say("Ja")
        assertEquals(emptyList<String>(), titles())
    }

    @Test fun tickingOffEverythingKeepsTheEntriesTickedOff() {
        clear(); openList(); say("Lachs"); say("Das war's")
        say("Hake, bitte, lösche alles auf der Liste Einkauf ab.")
        assertTrue(LocalStore(context).all(EntryKind.LIST_ITEM).none { it.pending })
        assertEquals(listOf("Lachs"), titles())
    }
}
