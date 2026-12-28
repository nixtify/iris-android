package app.iris.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.iris_ffi.Phone

/** Half an emoji, as pasted text that was cut can end with, has no UTF-8. It must not stop the core on any way into it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class HalfCharactersTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = LocalStore(context)
    private val cut = "🥛".take(1)

    @Before @After fun clear() {
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        CoreBridge.reset()
    }

    @Test fun anEntryThatHoldsHalfOfOneIsStillRead() {
        store.put(LocalEntry(kind = EntryKind.LIST_ITEM, title = "Hafermilch$cut", collection = "Einkauf"))
        assertTrue(store.all(EntryKind.LIST_ITEM).single().title.last().isSurrogate())
        val answer = CoreBridge.ask(context, "Was steht auf der Einkaufsliste?", "de")
        assertNotNull("the core answers", answer)
        assertTrue(answer!!.text, "Hafermilch" in answer.text)
    }

    @Test fun aSentenceThatHoldsHalfOfOneIsStillUnderstood() {
        val answer = CoreBridge.ask(context, "Setz Brot$cut auf die Einkaufsliste", "de")
        assertNotNull("the core answers", answer)
        assertTrue(store.all(EntryKind.LIST_ITEM).single().title.startsWith("Brot"))
    }

    /** A method of the phone that returns text and is only handed on would bring the fault back. */
    @Test fun everyTextOfThePhoneGoesThroughTheCheck() {
        val text = Phone::class.java.declaredMethods.filter { it.returnType == String::class.java }.map { it.name }.toSet()
        assertTrue("$text", "entries" in text)
        // to reflection a delegated method looks like an override: only the source tells them apart
        val source = File("src/main/java/app/iris/core/WellFormedPhone.kt").readText()
        assertEquals(emptyList<String>(), text.filterNot { "override fun $it(" in source })
    }
}
