package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.assistant.Reply
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The AI-use plan flow at the real `Assistant` entry, with a fake provider: dismissing a question, a rejected plan, a failing action. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AssistantPlanTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private lateinit var assistant: Assistant
    private val replies = ArrayDeque<String>()
    private var providerCalls = 0

    @Before fun setUp() {
        app.iris.core.CoreBridge.reset()
        java.util.Locale.setDefault(java.util.Locale.GERMAN)
        EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } }
        org.stypox.dicio.iris.provider.IrisCloudPreferences.setOpenRouterConsent(context, true)
        org.stypox.dicio.iris.lumo.LumoPreferences.setEnabled(context, true)
        org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiLevel(context, 4)
        replies.clear(); providerCalls = 0
        assistant = Assistant(context)
        assistant.planTransport = { _, _ -> providerCalls++; replies.removeFirst() }
    }

    private fun say(text: String): Reply {
        val out = java.util.concurrent.atomic.AtomicReference<Reply>()
        val t = Thread { out.set(try { runBlocking { assistant.respond(text) } } catch (e: Throwable) { Reply("<<CRASH ${e.javaClass.simpleName}: ${e.message?.take(80)}>>") }) }
        t.start()
        val end = System.currentTimeMillis() + 30_000
        while (t.isAlive && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); t.join(10) }
        return out.get() ?: Reply("<<TIMEOUT>>")
    }

    @Test fun aLongDismissalEndsTheQuestionWithoutAnotherProviderCall() {
        say("Stell mir einen Timer auf zehn Minuten für die Nudeln")
        val timers = store.all(EntryKind.TIMER).size
        assertEquals(1, timers)
        val before = providerCalls
        replies += """{"version":1,"ask":{"slot":"time"}}"""
        val asked = say("Erinnere mich bitte morgen an den Termin beim Zahnarzt")
        assertEquals(asked.text, before + 1, providerCalls)
        val r = say("Es reicht, ich brauche keinen Timer mehr")
        assertEquals("the dismissal must not reach the provider", before + 1, providerCalls)
        assertFalse(r.text, assistant.awaitingAnswer)
        assertEquals(timers, store.all(EntryKind.TIMER).size)
        assertTrue(store.all(EntryKind.REMINDER).isEmpty())
    }

    @Test fun aRejectedPlanCreatesNothingAndIsNotReadLocally() {
        replies += "das ist kein json"
        val r = say("Erinnere mich morgen um neun Uhr an den Zahnarzt bitte")
        assertEquals(1, providerCalls)
        assertFalse(r.text, r.ok)
        assertTrue(store.all(EntryKind.REMINDER).isEmpty())
    }

    @Test fun anActionThatDoesNotWorkStopsTheRest() {
        // the first action's sentence is no note for the notes skill (it reads as a question about the time): not carried out
        replies += """{"version":1,"actions":[{"type":"note.add","text":"wie spät ist es"},{"type":"timer.set","seconds":600,"label":"Nudeln"}]}"""
        val r = say("Notiere wie spät ist es und mach danach einen Timer für die Nudeln bitte")
        assertEquals(r.text, 1, providerCalls)
        assertTrue(r.text, store.all(EntryKind.TIMER).isEmpty())
        assertFalse(r.text, r.ok)
        assertTrue(r.text, r.text.contains("Noch offen"))
    }

    @Test fun theActionsAreCarriedOutThroughTheCoreWithoutBeingReadAgain() {
        replies += """{"version":1,"actions":[{"type":"timer.set","seconds":600,"label":"Nudeln"},{"type":"timer.set","seconds":300,"label":"Eier"}]}"""
        val r = say("Mach einen Timer für zehn Minuten Nudeln und einen für fünf Minuten Eier bitte")
        assertTrue(r.text, r.ok)
        val timers = store.all(EntryKind.TIMER)
        assertEquals(r.text, 2, timers.size)
        assertEquals(setOf(600_000L, 300_000L), timers.map { it.durationMs }.toSet())
    }
}
