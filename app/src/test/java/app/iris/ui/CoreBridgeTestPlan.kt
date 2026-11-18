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

    @org.junit.Before fun empty() { org.robolectric.Shadows.shadowOf(context.packageManager).setSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH, true); CoreBridge.reset(); EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } } }

    @Test fun theCoreDecidesWhereASentenceGoes() {
        val reference = "Ja, aber wann wollte ich den denn haben?"
        assertEquals("local", CoreBridge.route(context, 1, reference, "de"))
        assertEquals("talk", CoreBridge.route(context, 2, reference, "de"))
        assertEquals("local", CoreBridge.route(context, 4, "Stell einen Timer auf 5 Minuten", "de"))
        assertEquals("plan", CoreBridge.route(context, 4, "Erinnere mich morgen an den Zahnarzt", "de"))
    }

    @Test fun aPlainCommandStaysLocalAtEveryLevel() {
        // the local network is sure of it: no level asks an assistant (and no word of it is in the code)
        for (level in 1..4) assertEquals("level $level", "local", CoreBridge.route(context, level, "Mach bitte mal die Taschenlampe an für mich", "de"))
        // inside a larger order the assistant is asked and gets the flashlight as a tool
        val mixed = "Mach die Taschenlampe an und danach stelle mir einen Timer auf zehn Minuten für die Nudeln bitte"
        assertEquals("plan", CoreBridge.route(context, 4, mixed, "de"))
        val prompt = CoreBridge.planPrompt(context, "de", mixed)!!
        assertTrue(prompt, prompt.contains("flashlight.set") && prompt.contains("timer.set") && !prompt.contains("calendar.event"))
    }

    @Test fun aLongVagueSentenceIsNeverReadAsAPlainCommand() {
        // from the acceptance log: the network read "show me what entries I have" as "show the alarms" and opened the clock app
        val vague = "Können Sie bitte gucken, mir zeigen, welche Einträge ich habe?"
        for (level in 3..4) assertTrue("level $level", CoreBridge.route(context, level, vague, "de") != "local")
    }

    @Test fun theCoreGivesThePlannerItsPromptWithTheTurnsClock() {
        val prompt = CoreBridge.planPrompt(context, "de", "Erinnere mich morgen an den Zahnarzt")
        assertNotNull(prompt)
        assertTrue(prompt!!.contains(LocalDate.now().toString()))
        assertEquals(null, CoreBridge.planPrompt(context, "fr", "Erinnere mich morgen"))
    }

    @Test fun aValidProposalReachesTheExecutorWithItsCheckedValues() {
        val tomorrow = LocalDate.now().plusDays(1)
        CoreBridge.planPrompt(context, "de", "Erinnere mich morgen um 16 Uhr an Schuhhaus Müller")
        val raw = """Plan: {"version":2,"actions":[{"type":"reminder.create","title":"Schuhhaus Müller","date":"$tomorrow","time":"16:00"}]}"""
        val outcome = CoreBridge.planValidate(context, raw, "de")!!
        assertEquals("actions", outcome.getString("kind"))
        val reply = CoreBridge.planRun(context, outcome.getJSONArray("actions"), "de")!!
        assertTrue(reply.text, reply.ok)
        val reminders = store.all(EntryKind.REMINDER)
        assertEquals(1, reminders.size)
        assertEquals("Schuhhaus Müller", reminders[0].title)
    }

    @Test fun aRejectedProposalChangesNothing() {
        CoreBridge.planPrompt(context, "de", "Notiere etwas und erinnere mich an Oma")
        val past = """{"version":2,"actions":[{"type":"note.add","text":"x"},{"type":"reminder.create","title":"Oma","date":"2020-01-01","time":"09:00"}]}"""
        assertEquals("rejected", CoreBridge.planValidate(context, past, "de")!!.getString("kind"))
        CoreBridge.planPrompt(context, "de", "Notiere etwas")
        assertEquals("rejected", CoreBridge.planValidate(context, "kein json", "de")!!.getString("kind"))
        assertTrue(store.all(EntryKind.NOTE).isEmpty())
    }

    @Test fun aClarificationIsATurnOfItsOwn() {
        val outcome = run { CoreBridge.planPrompt(context, "de", "Erinnere mich morgen"); CoreBridge.planValidate(context, """{"version":2,"ask":{"slot":"time"}}""", "de")!! }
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
