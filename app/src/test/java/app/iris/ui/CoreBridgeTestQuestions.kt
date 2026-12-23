package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.local.Phone.allowNotifications
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The core's own questions through the app's bridge to the real Rust core. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CoreBridgeTestQuestions {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)

    @Before fun empty() { allowNotifications(context); CoreBridge.reset(); EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } } }

    @Test fun dismissingAQuestionKeepsTheTimers() {
        assertTrue(CoreBridge.ask(context, "Stell einen Timer auf 10 Minuten", "de")!!.ok)
        CoreBridge.ask(context, "Erstelle eine Erinnerung", "de")
        assertTrue(CoreBridge.awaitingAnswer())
        assertTrue(CoreBridge.cancelQuestion())
        assertFalse(CoreBridge.awaitingAnswer())
        assertEquals(1, store.all(EntryKind.TIMER).size)
        assertTrue(store.all(EntryKind.REMINDER).isEmpty())
    }
}
