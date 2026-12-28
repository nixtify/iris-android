package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.local.Phone.allowNotifications
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Rust core inside the app: a sentence goes through the assistant into the core, and what the core stores is in the app's own database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class CoreBridgeTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val lists = ListFixtures(context)
    @Before fun allow() = allowNotifications(context)


    // Robolectric makes a new Application per test: the core must talk to this one
    @org.junit.Before fun empty() { lists.clear(); EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } } }

    private fun say(assistant: Assistant, text: String): app.iris.assistant.Reply {
        val out = java.util.concurrent.atomic.AtomicReference<app.iris.assistant.Reply>()
        val t = Thread { out.set(runBlocking { assistant.respond(text) }) }
        t.start()
        val end = System.currentTimeMillis() + 30_000
        while (t.isAlive && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); t.join(10) }
        return out.get()
    }

    @Test fun theCoreAnswersFirst() {
        java.util.Locale.setDefault(java.util.Locale.GERMAN)
        val assistant = Assistant(context)

        val reminder = say(assistant, "Erinnere mich morgen um 8 Uhr an den Zahnarzt")
        assertTrue(reminder.text, reminder.text.contains("Zahnarzt") && reminder.text.contains("8:00"))
        assertTrue(assistant.lastLogNote(), assistant.lastLogNote().contains("rust core reminder/create"))
        assertEquals(listOf("Zahnarzt"), store.all(EntryKind.REMINDER).map { it.title })

        say(assistant, "Füge Milch und Brot zur Einkaufsliste hinzu")
        assertEquals(setOf("Milch", "Brot"), lists.titles().toSet())
        assertEquals("Einkauf", lists.names().single())

        // a guided flow keeps its question inside the core
        say(assistant, "Erstelle einen Timer")
        say(assistant, "10 Minuten")
        say(assistant, "ohne Namen")
        assertEquals(600_000L, store.all(EntryKind.TIMER).single().durationMs)

        // the core also answers the time, and sets an alarm through the host
        val time = say(assistant, "Wie spät ist es")
        assertTrue(time.text, time.text.startsWith("Es ist ") && assistant.lastLogNote().contains("rust core clock/time"))

        // what the core does not claim still gets the app's own answer
        val other = say(assistant, "Taschenlampe an")
        assertTrue(other.text, other.text.isNotBlank() && !assistant.lastLogNote().contains("rust core"))
    }

    /** The old Kotlin fallback rules are gone: what they knew is answered by the core's skills, through AndroidPhone. */
    @Test fun formerFallbacksAreCoreSkills() {
        // a German phone: short sentences with English-looking words ("in") are taken as German there
        java.util.Locale.setDefault(java.util.Locale.GERMAN)
        val assistant = Assistant(context)
        val watch = say(assistant, "Starte die Stoppuhr")
        assertTrue(watch.text, watch.text.contains("läuft") && assistant.lastLogNote().contains("rust core stopwatch/start"))
        // the stopwatch keeps its start where the host keeps values across restarts
        assertTrue(context.getSharedPreferences("iris-local", android.content.Context.MODE_PRIVATE).contains("stopwatch.started"))
        val stopped = say(assistant, "Stoppe die Stoppuhr")
        assertTrue(stopped.text, stopped.text.contains("angehalten"))

        val miles = say(assistant, "Fünf Meilen in Kilometer")
        assertTrue(miles.text, miles.text.contains("8,04672 Kilometer") && assistant.lastLogNote().contains("rust core convert/convert"))

        val help = say(assistant, "Befehle")
        assertTrue(help.text, help.text.contains("Stoppuhr") && assistant.lastLogNote().contains("rust core help/examples"))

        // a device change reaches Android: the media volume is set and reported back
        val volume = say(assistant, "Lautstärke auf 100 Prozent")
        assertTrue(volume.text, assistant.lastLogNote().contains("rust core device/volume"))
    }
}
