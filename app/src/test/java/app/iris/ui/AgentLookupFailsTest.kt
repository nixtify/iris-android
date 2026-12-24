package app.iris.ui

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.AiMode
import app.iris.agent.FakeModel
import app.iris.agent.TestKeystore
import app.iris.agent.host.FakeCalendar
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.capabilities.HiltTestApp
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.local.Phone.allowNotifications
import app.iris.skills.CalDavTasks
import java.io.IOException
import java.time.LocalDate
import java.util.Locale
import okhttp3.OkHttpClient
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.memory.ConversationLog

/** The model is gone after it called something: a lookup may simply run again, a change may not. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentLookupFailsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant
    private val tomorrow = LocalDate.now().plusDays(1)

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        allowNotifications(context)
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() { CoreBridge.eventWriterForTests = null; model.disconnect() }

    private fun args(vararg values: Pair<String, Any>) = JSONObject(mapOf(*values))
    private val timer = "timer_set" to args("seconds" to 300)
    private val calendar = "calendar_show" to args("date" to "$tomorrow")

    @Test fun afterALookupThePhoneAnswers() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        model.calls(calendar); model.isUnreachable()
        val reply = assistant.say("Was habe ich morgen vor?")
        assertTrue(reply.text, reply.ok)
        assertTrue(reply.card.toString(), reply.card is ChatCard.Agenda)
    }

    @Test fun afterAChangeItDoesNot() {
        model.calls(timer); model.isUnreachable()
        val reply = assistant.say("Stell einen Timer auf 5 Minuten")
        assertFalse(reply.ok)
        assertTrue(reply.text, "Davor erledigt:" in reply.text)
        assertEquals(1, store.all(EntryKind.TIMER).size)
    }

    /** The server has the task, only its answer got lost in the same outage: nobody knows, so the phone does not enter it again. */
    @Test fun afterAChangeNobodyKnowsAboutItDoesNotEither() {
        TestKeystore.install()
        val server = mutableListOf<String>()
        CalDavTasks.clientForTests = OkHttpClient.Builder().addInterceptor { chain ->
            server += Buffer().also { chain.request().body!!.writeTo(it) }.readUtf8()
            throw IOException("the answer is lost")
        }.build()
        val tasks = CalDavTasks(context).apply { save("https://tasks.example.org/home", "example", "example") }
        try {
            CoreBridge.reset()
            model.calls("task_create" to args("title" to "Steuer abgeben")); model.isUnreachable()
            val reply = assistant.say("Erstelle eine Aufgabe morgen um 16:30 Uhr Steuer abgeben")
            assertFalse("the core only knows that it did not hear back", model.results().single().getBoolean("ok"))
            assertFalse(reply.ok)
            assertTrue(reply.text, reply.text.endsWith(MAYBE))
            assertEquals(1, server.size)
            assertTrue(server.single(), "SUMMARY:Steuer abgeben" in server.single())
            assertEquals(emptyList<String>(), EntryKind.entries.flatMap { kind -> store.all(kind) }.map { it.title })
        } finally { tasks.clear(); CalDavTasks.clientForTests = null }
    }

    /** The line asked for the user's notes, and the phone took it over without understanding it: the log must not show it either way. */
    @Test fun whatWasLookedUpStaysOutOfTheLog() {
        ConversationLog.setEnabled(context, true)
        try {
            for (mode in listOf(Mode.AI_FIRST, Mode.ONLY_AI)) {
                AiMode.choose(context, mode); ConversationLog.clear(context)
                model.calls("note_show" to JSONObject()); model.fails(429)
                assistant.say("Was hatte ich mir nochmal zu Samira Muster und ihrer Diagnose aufgeschrieben, weißt du das")
                val kept = ConversationLog.read(context).single().json().toString()
                assertFalse("$mode: $kept", "Samira" in kept || "Diagnose" in kept)
            }
        } finally { ConversationLog.clear(context); ConversationLog.setEnabled(context, false) }
    }

    /** The phone does not step in here, so Iris says why; after a lookup, whether it worked or not, there is nothing to check. */
    @Test fun afterALookupTheFailureStandsAlone() {
        AiMode.choose(context, Mode.ONLY_AI)
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        model.calls(calendar); model.fails(429)
        val worked = assistant.say("Was habe ich morgen vor?")
        assertTrue("the lookup worked", model.results().single().getBoolean("ok"))
        model.calls("music_playing" to JSONObject()); model.fails(429)
        val failed = assistant.say("Was läuft da gerade für ein Lied?")
        assertFalse("the lookup failed", model.results().single().getBoolean("ok"))
        for (reply in listOf(worked, failed)) {
            assertFalse(reply.ok)
            assertFalse(reply.text, "Teil" in reply.text || "erledigt" in reply.text)
            assertTrue("the same line can be sent again", reply.retry)
        }
        assertEquals(worked.text, failed.text)
    }

    /** What a lookup said is not something that was done. */
    @Test fun besidesALookupOnlyTheChangeIsNamed() {
        AiMode.choose(context, Mode.ONLY_AI)
        model.calls("timer_show" to JSONObject(), timer); model.fails(429)
        val both = assistant.say("Läuft ein Timer? Stell noch einen auf 5 Minuten")
        assertTrue(both.text, both.text.substringAfter("Davor erledigt: ").startsWith("Timer für 5 Minuten läuft"))

        // the change waits for a yes and is refused by the calendar: it was begun, but nothing is known to be done
        CoreBridge.eventWriterForTests = { null }
        shadowOf(context).grantPermissions(Manifest.permission.WRITE_CALENDAR)
        model.calls("timer_show" to JSONObject(), "calendar_event" to args("title" to "Zahnarzt", "date" to "$tomorrow", "time" to "15:00")); model.decides("yes"); model.fails(429)
        assistant.say("Läuft ein Timer? Und trag morgen um 15 Uhr den Zahnarzt ein")
        assertTrue(assistant.awaitingAnswer)
        val refused = assistant.say("Ja")
        assertTrue(refused.text, refused.text.endsWith(MAYBE))
    }

    private companion object {
        const val MAYBE = "Vielleicht ist ein Teil davon trotzdem erledigt. Sieh bitte kurz nach, bevor du es noch einmal sagst."
    }
}
