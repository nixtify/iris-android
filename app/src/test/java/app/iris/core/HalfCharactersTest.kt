package app.iris.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.history.KeptHistory
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import java.io.File
import kotlinx.coroutines.runBlocking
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

    private val lists = ListFixtures(context)

    @Before @After fun clear() {
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        lists.clear()
        File(context.filesDir, "history").deleteRecursively()
        CoreBridge.reset()
    }

    /** Reminders are the phone's: the core reads them through [WellFormedPhone]. */
    @Test fun anEntryThatHoldsHalfOfOneIsStillRead() {
        store.put(LocalEntry(kind = EntryKind.REMINDER, title = "Blumen gießen$cut", dueAt = System.currentTimeMillis() + 3_600_000))
        assertTrue(store.all(EntryKind.REMINDER).single().title.last().isSurrogate())
        val answer = CoreBridge.ask(context, "Welche Erinnerungen habe ich?", "de")
        assertNotNull("the core answers", answer)
        assertTrue(answer!!.text, "Blumen gießen" in answer.text)
    }

    @Test fun aSentenceThatHoldsHalfOfOneIsStillUnderstood() {
        val answer = CoreBridge.ask(context, "Setz Brot$cut auf die Einkaufsliste", "de")
        assertNotNull("the core answers", answer)
        assertTrue("${lists.titles()}", lists.titles().single().startsWith("Brot"))
    }

    @Test fun aSentenceThatHoldsHalfOfOneIsKeptInTheHistory() = runBlocking {
        val history = KeptHistory.of(context)
        val place = history.asked("Setz Brot$cut auf die Einkaufsliste", null)!!.place
        history.answered(place, KeptHistory.Answer("Brot$cut steht drauf.", byModel = false))
        val talk = history.talkBefore(null)!!
        assertEquals(listOf("Setz Brot\uFFFD auf die Einkaufsliste", "Brot\uFFFD steht drauf."), history.page(talk.id, null, 10).messages.map { it.text })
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
