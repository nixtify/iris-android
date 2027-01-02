package app.iris.ui

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.ReminderScheduler
import com.anisync.android.presentation.home.LibraryModel
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * "Undo" may come before the page has read the delete. Then nothing in its list changes, and only a row under a new key forgets that it
 * slid away. Here the page never reads anything, which is the slowest it can be.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LibraryUndoTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val scope = MainScope()
    private val bar = SnackbarHostState()
    private val model = LibraryModel(store, ReminderScheduler(context), scope, bar, LibraryModel.Messages("Gelöscht", "Rückgängig", "", "", { "" }, { "" }))
    private val item = LocalEntry(kind = EntryKind.REMINDER, title = "Pflanzen gießen", dueAt = System.currentTimeMillis() + 86_400_000)

    @After fun tearDown() { scope.cancel(); store.delete(item.id) }

    private fun until(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(5) }
        assertTrue(what, done())
    }

    private fun deletes() {
        store.put(item)
        model.delete(item)
        until("the delete is offered back") { bar.currentSnackbarData != null }
        assertNull(store.get(item.id))
    }

    @Test fun anUndoneDeleteGivesTheRowANewKey() {
        val before = model.generation
        deletes()
        bar.currentSnackbarData!!.performAction()
        until("it is back") { store.get(item.id) != null && model.generation != before }
        assertNotEquals(before, model.generation)
    }

    /** All rows would be composed afresh for nothing, and the page would lose its motion. */
    @Test fun aDeleteThatStaysDoesNot() {
        val before = model.generation
        deletes()
        bar.currentSnackbarData!!.dismiss()
        until("the bar is gone") { bar.currentSnackbarData == null }
        assertNull(store.get(item.id))
        assertEquals(before, model.generation)
    }
}
