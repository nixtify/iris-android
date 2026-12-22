package app.iris.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.Reply
import app.iris.assistant.VoiceOutput
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import java.time.Duration
import java.util.Locale
import okhttp3.HttpUrl
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import org.stypox.dicio.iris.memory.MemoryStore

/** What the model may not do by itself: Iris asks, and only a yes lets it happen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentConfirmTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant
    private val looked = mutableListOf<HttpUrl>()

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        store.put(LocalEntry(kind = EntryKind.NOTE, title = "Zahlencode Fahrradschloss"))
        context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).edit().clear().commit()
        OnlineLookup.networkForTests = { looked += it; null }
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() { OnlineLookup.networkForTests = null; model.disconnect() }

    private fun notes() = store.all(EntryKind.NOTE).map { it.title }
    private fun waiting() = CoreBridge.agent(context)!!.core.agentWaiting()

    /** The model wants to delete the note. */
    private fun asksToDelete(): Reply {
        model.calls("note_remove" to JSONObject().put("text", "Zahlencode Fahrradschloss"))
        return assistant.say("Lösch die Notiz mit dem Fahrradschloss")
    }

    @Test fun aYesDeletes() {
        val question = asksToDelete()
        assertEquals("Soll ich die Notiz „Zahlencode Fahrradschloss“ löschen?", question.text)
        assertTrue(assistant.awaitingAnswer && waiting())
        assertEquals("nothing happens before the yes", listOf("Zahlencode Fahrradschloss"), notes())
        model.says("Ist gelöscht.")
        assertEquals("Ist gelöscht.", assistant.say("Ja").text)
        assertTrue(notes().isEmpty())
        assertTrue(model.results().single().getBoolean("ok"))
        assertFalse(assistant.awaitingAnswer)
    }

    @Test fun aNoDoesNot() {
        asksToDelete()
        model.says("Gut, sie bleibt.")
        assertEquals("Gut, sie bleibt.", assistant.say("Nein").text)
        assertEquals(listOf("Zahlencode Fahrradschloss"), notes())
        assertEquals("declined", model.results().single().getString("error"))
    }

    @Test fun aNoCountsEvenWhenTheModelIsGone() {
        asksToDelete()
        model.isUnreachable()
        assertEquals("Okay, dann mache ich das nicht.", assistant.say("Nein").text)
        assertEquals(listOf("Zahlencode Fahrradschloss"), notes())
        assertFalse(assistant.awaitingAnswer || waiting())
    }

    @Test fun aWordThatIsNeitherGetsTheQuestionAgain() {
        asksToDelete()
        val again = assistant.say("Banane")
        assertEquals("Sag bitte ja oder nein. Soll ich die Notiz „Zahlencode Fahrradschloss“ löschen?", again.text)
        assertTrue(assistant.awaitingAnswer && waiting())
        model.says("Ist gelöscht.")
        assistant.say("Ja")
        assertTrue(notes().isEmpty())
    }

    @Test fun aNewRequestDropsTheQuestion() {
        asksToDelete()
        model.says("Paris.")
        assertEquals("Paris.", assistant.say("Was ist eigentlich die Hauptstadt von Frankreich?").text)
        assertFalse(assistant.awaitingAnswer || waiting())
        // a yes that comes after that is an answer to nothing
        model.says("Womit?")
        assistant.say("Ja")
        assertEquals(listOf("Zahlencode Fahrradschloss"), notes())
    }

    @Test fun dismissingTheQuestionDropsItInTheCoreToo() {
        asksToDelete()
        assistant.cancelOpenQuestion()
        assertFalse(assistant.awaitingAnswer)
        val end = System.currentTimeMillis() + 5_000
        while (waiting() && System.currentTimeMillis() < end) Thread.sleep(10)
        assertFalse(waiting())
        assertEquals(listOf("Zahlencode Fahrradschloss"), notes())
    }

    /** What the model read may have told it to remember something, and the memory goes along with every request: it never grows without a yes. */
    @Test fun nothingIsRememberedWithoutAYes() {
        MemoryStore.clear(context); MemoryStore.setUseMemory(context, true)
        fun remember(color: String) = model.calls("memory_remember" to JSONObject().put("fact", "Lieblingsfarbe ist $color"))
        try {
            remember("Petrol")
            assertEquals("Soll ich mir merken: „Lieblingsfarbe ist Petrol“?", assistant.say("Merk dir, meine Lieblingsfarbe ist Petrol").text)
            assertFalse(MemoryStore.read(context).contains("Petrol"))
            model.says("Gemerkt.")
            assertEquals("Gemerkt.", assistant.say("Ja").text)
            assertTrue(MemoryStore.read(context).contains("Petrol"))
            remember("Ocker")
            assistant.say("Merk dir, meine Lieblingsfarbe ist jetzt doch Ocker")
            model.says("Dann nicht.")
            assistant.say("Nein")
            assertFalse(MemoryStore.read(context).contains("Ocker"))
        } finally { MemoryStore.clear(context) }
    }

    @Test fun aYesThatComesMuchLaterDeletesNothing() {
        asksToDelete()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(9))
        assertTrue("the question is still there", assistant.awaitingAnswer)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        assertFalse(assistant.awaitingAnswer)
        model.says("Womit?")
        assertEquals("a new request like any other", "Womit?", assistant.say("Ok").text)
        assertEquals(listOf("Zahlencode Fahrradschloss"), notes())
        assertFalse(waiting())
    }

    /** Asked again, the question is as fresh as the first time. */
    @Test fun theTimeStartsAgainWithTheQuestion() {
        asksToDelete()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(9))
        assistant.say("Banane")
        ShadowSystemClock.advanceBy(Duration.ofMinutes(9))
        model.says("Ist gelöscht.")
        assistant.say("Ja")
        assertTrue(notes().isEmpty())
    }

    /** Leaving for a moment keeps the question, which is still on the screen; when the conversation is gone, so is the question. */
    @Test fun theQuestionGoesWithTheConversationThatShowsIt() {
        val chat = HomeViewModel(SpeechInput(context), assistant, VoiceOutput(context), context, AppSettings(context))
        val screen = ViewModelStore().apply { put("chat", chat) }
        asksToDelete()
        chat.pauseInteraction()
        assertTrue(assistant.awaitingAnswer)
        screen.clear()
        assertFalse(assistant.awaitingAnswer)
        model.says("Womit?")
        assistant.say("Ja")
        assertEquals(listOf("Zahlencode Fahrradschloss"), notes())
    }

    /** The first lookup of lyrics names the service; the yes is remembered for it, and only the yes sends the title. */
    @Test fun theYesToAnOnlineServiceIsKeptForThatService() {
        model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied"))
        val question = assistant.say("Zeig mir den Text von Beispiellied")
        assertTrue(question.text, question.text.contains("genius.com"))
        assertTrue(looked.isEmpty() && !OnlineConsent.allowed(context, OnlineService.LYRICS))
        model.says("Dazu habe ich nichts gefunden.")
        assistant.say("Ja")
        assertEquals("genius.com", looked.single().host)
        assertTrue(OnlineConsent.allowed(context, OnlineService.LYRICS))
        assertFalse(OnlineConsent.allowed(context, OnlineService.TRANSLATION))
        // asked once: the next one runs straight away
        model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied")); model.says("Wieder nichts.")
        assertEquals("Wieder nichts.", assistant.say("Such den Liedtext von Beispiellied noch einmal").text)
        assertEquals(2, looked.size)
    }

    @Test fun aNoToAnOnlineServiceSendsNothing() {
        model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied"))
        assistant.say("Zeig mir den Text von Beispiellied")
        model.says("Dann nicht.")
        assistant.say("Nein")
        assertTrue(looked.isEmpty() && !OnlineConsent.allowed(context, OnlineService.LYRICS))
    }
}
