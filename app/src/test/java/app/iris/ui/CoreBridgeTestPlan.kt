package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The action plan through the app's bridge to the real Rust core: routing, validation, carrying out, dismissing a question. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CoreBridgeTestPlan {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)

    @org.junit.Before fun empty() { CoreBridge.reset(); EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } } }

    @Test fun theCoreDecidesWhereASentenceGoes() {
        val reference = "Ja, aber wann wollte ich den denn haben?"
        assertEquals("local", CoreBridge.route(context, 1, reference, "de"))
        assertEquals("talk", CoreBridge.route(context, 2, reference, "de"))
        assertEquals("local", CoreBridge.route(context, 4, "Stell einen Timer auf 5 Minuten", "de"))
        assertEquals("plan", CoreBridge.route(context, 4, "Erinnere mich morgen an den Zahnarzt", "de"))
    }

    @Test fun theCoreGivesThePlannerItsPromptWithTheTurnsClock() {
        val prompt = CoreBridge.planPrompt(context, "de")
        assertNotNull(prompt)
        assertTrue(prompt!!.contains(LocalDate.now().toString()))
        assertEquals(null, CoreBridge.planPrompt(context, "fr"))
    }

    @Test fun aValidProposalBecomesASentenceTheEngineCarriesOut() {
        val tomorrow = LocalDate.now().plusDays(1)
        val raw = """Plan: {"version":1,"actions":[{"type":"reminder.create","title":"Schuhhaus Müller","date":"$tomorrow","time":"16:00"}]}"""
        val outcome = CoreBridge.planValidate(context, raw, "de")!!
        assertEquals("actions", outcome.getString("kind"))
        val sentence = outcome.getJSONArray("actions").getJSONObject(0).getString("sentence")
        val reply = CoreBridge.ask(context, sentence, "de")!!
        assertTrue(reply.text, reply.ok)
        val reminders = store.all(EntryKind.REMINDER)
        assertEquals(1, reminders.size)
        assertEquals("Schuhhaus Müller", reminders[0].title)
    }

    @Test fun aRejectedProposalChangesNothing() {
        val past = """{"version":1,"actions":[{"type":"note.add","text":"x"},{"type":"reminder.create","title":"Oma","date":"2020-01-01","time":"09:00"}]}"""
        assertEquals("rejected", CoreBridge.planValidate(context, past, "de")!!.getString("kind"))
        assertEquals("rejected", CoreBridge.planValidate(context, "kein json", "de")!!.getString("kind"))
        assertTrue(store.all(EntryKind.NOTE).isEmpty())
    }

    @Test fun aClarificationIsATurnOfItsOwn() {
        val outcome = CoreBridge.planValidate(context, """{"version":1,"ask":{"slot":"time"}}""", "de")!!
        assertEquals("ask", outcome.getString("kind"))
        assertEquals("Um wie viel Uhr?", outcome.getString("question"))
    }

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
