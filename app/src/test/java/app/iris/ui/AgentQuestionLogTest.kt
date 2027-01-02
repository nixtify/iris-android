package app.iris.ui

import android.Manifest
import android.app.Application
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import app.iris.capabilities.HiltTestApp
import app.iris.agent.FakeModel
import app.iris.agent.host.FakeContacts
import app.iris.assistant.Assistant
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import java.util.Locale
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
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

/** The names and facts Iris finds before she asks stay out of the conversation log, also when several fit and nothing is asked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentQuestionLogTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val shelf = app.iris.notes.NoteFixtures(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        ConversationLog.setEnabled(context, true); ConversationLog.clear(context)
        MemoryStore.clear(context)
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() { model.disconnect(); MemoryStore.clear(context); ConversationLog.clear(context); ConversationLog.setEnabled(context, false) }

    /** [lines] lines were kept, and none holds one of the [words]. */
    private fun kept(lines: Int, vararg words: String) {
        // without the time of each line: its digits can hold a word like "4712" by chance
        val log = ConversationLog.read(context).map { line -> line.json().apply { remove("t") }.toString() }
        assertEquals(lines, log.size)
        assertEquals(emptyList<String>(), log.filter { line -> words.any { it in line } })
    }

    private fun contacts(vararg people: Pair<String, String>) {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, FakeContacts(*people.map { (name, number) -> Triple(name, number, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE) }.toTypedArray()))
    }

    /** What Iris says on the way is in the chat, so it is in the log, and it is held back exactly when the answer is. */
    @Test fun aSentenceBeforeTheAnswerIsKeptLikeTheAnswer() {
        fun say(text: String) = "say" to JSONObject().put("text", text)
        model.calls(say("Ich rechne kurz."), "calculator_compute" to JSONObject().put("expression", "17*23")); model.says("Das sind 391.")
        assistant.say("Was ist 17 mal 23, ausführlich erklärt?")
        assertEquals("Ich rechne kurz. Das sind 391.", ConversationLog.read(context).single().reply)
        ConversationLog.clear(context)
        contacts("Oma Erika" to "0151 1111111")
        model.calls(say("Ich suche Bert."), "call_start" to JSONObject().put("contact", "Beispiel Bert")); model.says("Er steht nicht in deinen Kontakten.")
        assistant.say("Ruf Beispiel Bert an")
        kept(1, "Bert", "Kontakten")
    }

    @Test fun whoIsToBeCalled() {
        contacts("Oma Erika" to "0151 1111111")
        model.calls("call_start" to JSONObject().put("contact", "Oma"))
        assertTrue(assistant.say("Ruf Oma an").told.startsWith("Soll ich Oma Erika (Mobil) anrufen?"))
        model.decides("no"); model.says("Gut, ich rufe Oma Erika nicht an.")
        assistant.say("Nein, doch nicht Oma Erika")
        kept(2, "Erika", "Oma", "1111111")
    }

    @Test fun whoCouldBeMeant() {
        contacts("Beispiel Anna" to "0151 1111111", "Beispiel Bert" to "0151 2222222")
        model.calls("call_start" to JSONObject().put("contact", "Beispiel")); model.says("Meinst du Beispiel Anna oder Beispiel Bert?")
        assertEquals("Meinst du Beispiel Anna oder Beispiel Bert?", assistant.say("Ruf Beispiel an").told)
        kept(1, "Beispiel", "Anna", "Bert")
    }

    @Test fun whoWasNotFound() {
        contacts("Oma Erika" to "0151 1111111")
        model.calls("call_start" to JSONObject().put("contact", "Beispiel Bert")); model.says("Beispiel Bert steht nicht in deinen Kontakten.")
        assistant.say("Ruf Beispiel Bert an")
        kept(1, "Beispiel", "Bert")
    }

    /** The model looked and was gone before it could ask; the phone answers. */
    @Test fun whoCouldBeMeantWhenTheModelGoesAfterIt() {
        contacts("Beispiel Anna" to "0151 1111111", "Beispiel Bert" to "0151 2222222")
        model.calls("call_start" to JSONObject().put("contact", "Beispiel")); model.isUnreachable()
        assistant.say("Sag Beispiel Anna Bescheid")
        kept(1, "Beispiel", "Anna", "Bert")
    }

    @Test fun whichFactIsToBeForgotten() {
        MemoryStore.setUseMemory(context, true)
        MemoryStore.add(context, "Türcode 4711"); MemoryStore.add(context, "Türcode Keller 4712")
        model.calls("memory_forget" to JSONObject().put("fact", "Türcode")); model.says("Meinst du 4711 oder den Keller mit 4712?")
        assertEquals("Meinst du 4711 oder den Keller mit 4712?", assistant.say("Vergiss den Türcode").told)
        kept(1, "4711", "4712", "Türcode")
    }

    /** Reminders are looked up in the core, not by the phone. */
    @Test fun whichReminderIsToBeDeleted() {
        val tomorrow = System.currentTimeMillis() + 86_400_000
        for (title in listOf("Geschenk Anna", "Geschenk Bert")) store.put(LocalEntry(kind = EntryKind.REMINDER, title = title, dueAt = tomorrow))
        model.calls("reminder_delete" to JSONObject().put("title", "Geschenk")); model.says("Meinst du Anna oder Bert?")
        assertEquals("Meinst du Anna oder Bert?", assistant.say("Lösch die Erinnerung an das Geschenk").told)
        assertEquals("ambiguous", model.results().single().getString("error"))
        kept(1, "Geschenk", "Anna", "Bert")
    }

    /** Nothing was looked up: the log is there to be read. */
    @Test fun whatIsNotPrivateIsKept() {
        shelf.add("Geschenkidee")
        model.says("Paris."); assistant.say("Was ist die Hauptstadt von Frankreich?")
        assertEquals("Was ist die Hauptstadt von Frankreich?" to "Paris.", ConversationLog.read(context).single().let { it.user to it.reply })
    }
}
