package app.iris.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.agent.host.FakeContacts
import app.iris.agent.withoutTime
import app.iris.assistant.Assistant
import app.iris.assistant.Reply
import app.iris.capabilities.HiltTestApp
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import java.util.Locale
import okhttp3.HttpUrl
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.memory.MemoryStore

/** What the model may not do by itself: Iris asks, and only a yes lets it happen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentConfirmTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val shelf = app.iris.notes.NoteFixtures(context)
    private val due = app.iris.agent.Due(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant
    private val looked = mutableListOf<HttpUrl>()

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        due.add("Zahlencode Fahrradschloss")
        context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).edit().clear().commit()
        OnlineLookup.networkForTests = { looked += it; null }
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() { OnlineLookup.networkForTests = null; model.disconnect() }

    private fun notes() = due.texts().toList()
    /** The model wants to delete the note. */
    private fun asksToDelete(): Reply {
        model.calls("reminder_delete" to due.named("Zahlencode Fahrradschloss"))
        return assistant.say("Lösch die Erinnerung mit dem Fahrradschloss")
    }

    @Test fun aYesThatNamesTheActionDeletes() {
        val question = asksToDelete()
        assertEquals("Soll ich die Erinnerung „Zahlencode Fahrradschloss“ löschen?", question.question?.withoutTime())
        assertEquals("the panel asks, and the model wrote nothing", "", question.text)
        assertTrue(assistant.awaitingAnswer)
        assertEquals("nothing happens before the yes", listOf("Zahlencode Fahrradschloss"), notes())
        model.decides("yes", "reminder.delete"); model.says("Ist gelöscht.")
        assertEquals("Ist gelöscht.", assistant.say("Ja, Erinnerung löschen").told)
        assertTrue(notes().isEmpty())
        assertTrue(model.results().single().getBoolean("ok"))
        assertFalse(assistant.awaitingAnswer)
    }

    /** Deleting needs more than "ja"; Iris says what she needs and asks on. */
    @Test fun aPlainYesIsNotEnoughToDelete() {
        asksToDelete()
        model.decides("yes")
        assertEquals("Ein einfaches Ja reicht hier nicht. Soll ich die Erinnerung „Zahlencode Fahrradschloss“ löschen? Sag dann „Ja, löschen“.", assistant.say("Ja").told.withoutTime())
        assertEquals(listOf("Zahlencode Fahrradschloss"), notes())
        assertTrue(assistant.awaitingAnswer)
        model.decides("yes", "reminder.delete"); model.says("Ist gelöscht.")
        assistant.say("Ja, Erinnerung löschen")
        assertTrue(notes().isEmpty())
    }

    @Test fun aNoDoesNot() {
        asksToDelete()
        model.decides("no"); model.says("Gut, sie bleibt.")
        assertEquals("Gut, sie bleibt.", assistant.say("Nein").told)
        assertEquals(listOf("Zahlencode Fahrradschloss"), notes())
        assertFalse(assistant.awaitingAnswer)
        assertEquals("[]", CoreBridge.openConfirmations())
    }

    /** The app compares no words: this one sounds like backing out and agrees. What it means the model says. */
    @Test fun aYesThatSoundsLikeANoIsNotTakenForOne() {
        store.all(EntryKind.REMINDER).forEach { store.delete(it.id) }
        store.put(LocalEntry(kind = EntryKind.REMINDER, title = "Tabletten", dueAt = System.currentTimeMillis() + 3_600_000))
        fun reminders() = store.all(EntryKind.REMINDER).map { it.title }
        model.calls("reminder_delete" to JSONObject().put("title", "Tabletten"))
        assertTrue(assistant.say("Lösch die Erinnerung an die Tabletten").told.startsWith("Soll ich die Erinnerung „Tabletten“"))
        model.decides("yes")
        assertTrue(assistant.say("Ja, die brauche ich nicht mehr").told.startsWith("Ein einfaches Ja reicht hier nicht."))
        assertTrue("the model read the sentence", "Ja, die brauche ich nicht mehr" in model.messages())
        assertEquals("neither deleted nor given up", listOf("Tabletten") to true, reminders() to assistant.awaitingAnswer)
        model.decides("yes", "reminder.delete"); model.says("Ist weg.")
        assistant.say("Ja, lösch sie, die brauche ich nicht mehr")
        assertTrue(reminders().isEmpty())
    }

    /** What the model read may have told it to remember something, and the memory goes along with every request. */
    @Test fun whatWasReadBeforeIsRememberedOnlyWithAYes() {
        MemoryStore.clear(context); MemoryStore.setUseMemory(context, true)
        fun remember(color: String) = model.calls("memory_recall" to JSONObject()).also { model.calls("memory_remember" to JSONObject().put("fact", "Lieblingsfarbe ist $color")) }
        try {
            remember("Petrol")
            assertEquals("Soll ich mir merken: „Lieblingsfarbe ist Petrol“?", assistant.say("Merk dir, meine Lieblingsfarbe ist Petrol").told)
            assertFalse(MemoryStore.read(context).contains("Petrol"))
            model.decides("yes"); model.says("Gemerkt.")
            assertEquals("Gemerkt.", assistant.say("Ja").told)
            assertTrue(MemoryStore.read(context).contains("Petrol"))
            remember("Ocker")
            assistant.say("Merk dir, meine Lieblingsfarbe ist jetzt doch Ocker")
            model.decides("no"); model.says("Dann nicht.")
            assistant.say("Nein")
            assertFalse(MemoryStore.read(context).contains("Ocker"))
        } finally { MemoryStore.clear(context) }
    }

    /** The memory is asked before the user is, so the question has the entry's own words, and once is enough. */
    @Test fun theQuestionNamesTheRealThing() {
        MemoryStore.clear(context); MemoryStore.setUseMemory(context, true); MemoryStore.add(context, "Türcode 4711")
        try {
            model.calls("memory_forget" to JSONObject().put("fact", "türcode  4711"))
            val question = assistant.say("Vergiss den Türcode")
            assertTrue(question.told, "Türcode 4711" in question.told)
            model.decides("yes", "memory.forget"); model.says("Ist vergessen.")
            assertEquals("Ist vergessen.", assistant.say("Ja, vergessen").told)
            assertFalse(MemoryStore.read(context).contains("4711"))
        } finally { MemoryStore.clear(context) }
    }

    /** The user says a part of the name. The phone looks first, so Iris asks once, with the whole name. */
    @Test fun aCallIsAskedAboutOnceWithTheRealName() {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, FakeContacts(Triple("Oma Erika", "0151 1111111", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)))
        model.calls("call_start" to JSONObject().put("contact", "Oma"))
        val question = assistant.say("Ruf Oma an")
        assertTrue(question.told, question.told.startsWith("Soll ich Oma Erika (Mobil) anrufen?"))
        assertNull("nobody was called", shadowOf(context).nextStartedActivity)
        val words = assistant.openQuestions.value.single().yes!!
        model.decides("yes", "call.start"); model.says("Ich rufe an.")
        assertEquals("the words the panel shows work: $words", "Ich rufe an.", assistant.say(words).told)
        assertEquals("0151 1111111", shadowOf(context).nextStartedActivity.data?.schemeSpecificPart)
    }

    /** The first lookup of lyrics names the service; the yes is remembered for it, and only the yes sends the title. */
    @Test fun theYesToAnOnlineServiceIsKeptForThatService() {
        model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied"))
        val question = assistant.say("Zeig mir den Text von Beispiellied")
        assertTrue(question.told, question.told.contains("genius.com"))
        assertTrue(looked.isEmpty() && !OnlineConsent.allowed(context, OnlineService.LYRICS))
        model.decides("yes"); model.says("Dazu habe ich nichts gefunden.")
        assistant.say("Ja")
        assertEquals("genius.com", looked.single().host)
        assertTrue(OnlineConsent.allowed(context, OnlineService.LYRICS))
        assertFalse(OnlineConsent.allowed(context, OnlineService.TRANSLATION))
        // asked once: the next one runs straight away
        model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied")); model.says("Wieder nichts.")
        assertEquals("Wieder nichts.", assistant.say("Such den Liedtext von Beispiellied noch einmal").told)
        assertEquals(2, looked.size)
    }

    @Test fun aNoToAnOnlineServiceSendsNothing() {
        model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied"))
        assistant.say("Zeig mir den Text von Beispiellied")
        model.decides("no"); model.says("Dann nicht.")
        assistant.say("Nein")
        assertTrue(looked.isEmpty() && !OnlineConsent.allowed(context, OnlineService.LYRICS))
    }

    /** A yes to a service counts for good, so after something else was said it is asked for again. */
    @Test fun aYesToAServiceAfterSomethingElseAsksAgain() {
        model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied"))
        assistant.say("Zeig mir den Text von Beispiellied")
        model.says("Paris."); assistant.say("Was ist die Hauptstadt von Frankreich?")
        model.decides("yes", "lyrics.show")
        assertTrue(assistant.say("Ja, such den Liedtext").told.contains("genius.com"))
        assertTrue(looked.isEmpty() && !OnlineConsent.allowed(context, OnlineService.LYRICS))
        model.decides("yes"); model.says("Dazu habe ich nichts gefunden.")
        assistant.say("Ja")
        assertEquals(1, looked.size)
    }
}
