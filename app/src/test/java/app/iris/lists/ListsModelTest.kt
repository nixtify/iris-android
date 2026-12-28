package app.iris.lists

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.test.core.app.ApplicationProvider
import app.iris.notes.Refusal
import app.iris.ui.settle
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The page of the lists: what a tap does to the store, what the page shows then, and the bar that takes a delete back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ListsModelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val lists = ListFixtures(context)
    private val scope = MainScope()
    private val bar = SnackbarHostState()
    private val model = ListsModel(lists.book, scope, bar, ListsModel.Words("Gelöscht", "Liste gelöscht", "Rückgängig", "Zu spät", "Weg", "Fehler"))

    @Before fun empty() { lists.clear(); lists.fill("Milch", "Brot"); scope.launch { model.reload() }; settle("read") { model.loaded } }
    @After fun leave() { scope.cancel(); lists.clear() }

    private fun titles() = model.lists.flatMap { list -> list.shown.map { it.title } }
    private fun item(title: String) = model.lists.flatMap { it.items }.single { it.title == title }
    private fun said() = bar.currentSnackbarData?.visuals?.message

    @Test fun aTapTicksAndAnotherOneOpensAgain() {
        model.check(item("Milch"))
        settle("ticked") { item("Milch").done }
        assertEquals(1 to listOf("Brot", "Milch"), model.open to titles())
        model.check(item("Milch"))
        settle("open again") { !item("Milch").done }
        assertEquals(listOf("Milch", "Brot"), lists.titles())
    }

    @Test fun newEntriesAreShownAndADoubleTapAddsThemOnce() {
        var done = 0
        repeat(2) { model.save(null, listOf("Eier"), "Einkauf", { error(it) }) { done++ } }
        settle("added") { "Eier" in titles() }
        assertEquals(1, done)
        assertEquals(listOf("Milch", "Brot", "Eier"), lists.titles())
    }

    @Test fun aTitleThatCannotBeKeepsTheEditorOpen() {
        var why: Refusal? = null
        model.save(null, listOf("x".repeat(501)), "Einkauf", { why = it }) { error("closed") }
        settle("refused") { why != null }
        assertEquals(Refusal.TitleTooLong, why)
    }

    @Test fun aDeletedEntryComesBackWithANewKey() {
        val before = model.generation
        model.delete(item("Milch").id)
        settle("offered back") { said() == "Gelöscht" }
        assertEquals(listOf("Brot"), titles())
        bar.currentSnackbarData!!.performAction()
        settle("back") { titles().size == 2 }
        settle("a new key") { model.generation != before }
        assertNotEquals(before, model.generation)
    }

    @Test fun aWholeListAndEverythingDoneCanGo() {
        model.check(item("Milch"))
        settle("ticked") { item("Milch").done }
        model.clearDone(model.lists.single())
        settle("cleared") { titles() == listOf("Brot") }
        model.delete(model.lists.single())
        settle("the list is gone") { model.lists.isEmpty() && said() == "Liste gelöscht" }
        bar.currentSnackbarData!!.performAction()
        settle("back") { titles() == listOf("Brot") }
    }

    @Test fun whatSomebodyElseDeletedIsToldAndLeavesThePage() {
        val milk = item("Milch")
        lists.book.delete(listOf(milk.id))
        model.check(milk)
        settle("told") { said() == "Weg" }
        assertTrue("Milch" !in titles())
    }
}
