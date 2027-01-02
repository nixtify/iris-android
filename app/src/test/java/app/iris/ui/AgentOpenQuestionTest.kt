package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.withoutTime
import app.iris.capabilities.HiltTestApp
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.AiMode
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.skills.FavoritesService
import java.util.Locale
import org.json.JSONArray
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
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

/** A question of the model stays open while the user talks on, until it is answered or dismissed, also when the model is gone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentOpenQuestionTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val shelf = app.iris.notes.NoteFixtures(context)
    private val due = app.iris.agent.Due(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        due.add(NOTE)
        model.connect()
        assistant = Assistant(context)
        model.calls("reminder_delete" to due.named(NOTE))
        assertEquals(QUESTION, assistant.say("Lösch die Erinnerung mit dem Fahrradschloss").question?.withoutTime())
    }
    @After fun tearDown() = model.disconnect()

    private fun notes() = due.texts().toList()
    private fun open() = JSONArray(CoreBridge.openConfirmations()).length()
    private fun agrees() { model.decides("yes", "reminder.delete"); model.says("Ist gelöscht."); assertEquals("Ist gelöscht.", assistant.say("Ja, Erinnerung löschen").told); assertTrue(notes().isEmpty()) }

    @Test fun anotherRequestLeavesTheQuestionOpen() {
        model.says("Paris.")
        assertEquals("Paris.", assistant.say("Was ist eigentlich die Hauptstadt von Frankreich?").told)
        assertEquals("the question is not what Iris said last", false to 1, assistant.awaitingAnswer to open())
        // so a bare yes is not taken for it
        model.decides("yes")
        assertTrue(QUESTION in assistant.say("Ja").told.withoutTime())
        assertEquals(listOf(NOTE), notes())
        agrees()
    }

    @Test fun aYesInWordsCountsAfterAnotherRequestToo() {
        model.says("Paris."); assistant.say("Was ist eigentlich die Hauptstadt von Frankreich?")
        agrees()
    }

    /** A phrase of the user's own goes to the phone at once. Right after a question it does not, or the core would not learn that something else was said. */
    @Test fun afterAFavoriteABareYesMeansNothingEither() {
        AiMode.choose(context, Mode.BALANCED)
        FavoritesService(context).save(UserAction("a", "Vereinsseite", listOf("vereinsseite"), UserActionType.OPEN_URL, "https://example.org/", confirm = false))
        model.calls("favorite_run" to JSONObject().put("name", "Vereinsseite")); model.says("Offen.")
        assertEquals("Offen.", assistant.say("Vereinsseite").told)
        assertEquals("https://example.org/", shadowOf(context).nextStartedActivity.dataString)
        assertFalse(assistant.awaitingAnswer)
        // from now on the phrase is the phone's again
        val asked = model.asked.size
        assistant.say("Vereinsseite")
        assertEquals(asked, model.asked.size)
        assertEquals(1, open())
        FavoritesService(context).remove("a")
    }

    /** What points back at the phone's answer could answer the question as well, which only the core can tell. */
    @Test fun whatPointsBackAtThePhonesAnswerGoesToTheModelToo() {
        AiMode.choose(context, Mode.BALANCED)
        model.says("Paris."); assistant.say("Was ist eigentlich die Hauptstadt von Frankreich?")
        model.online(false)
        assertTrue(assistant.say("Erzähl mir einen Witz").ok)
        model.online(true)
        model.says("Meinst du die Notiz?")
        assertEquals("Meinst du die Notiz?", assistant.say("Sag das nochmal").told)
    }

    /** Any sentence may be the answer to a private question, also one the phone gets and does not understand. */
    @Test fun whatIsSaidWhileAQuestionIsOpenStaysOutOfTheLog() {
        ConversationLog.setEnabled(context, true); ConversationLog.clear(context)
        AiMode.choose(context, Mode.AI_FIRST)
        model.says("Paris."); assistant.say("Was ist eigentlich die Hauptstadt von Frankreich?")
        model.online(false)
        assistant.say("Genau, die von Tante Erika")
        val log = ConversationLog.read(context).map { it.user }
        assertEquals(2, log.size)
        assertFalse("$log", log.any { "Erika" in it })
    }

    @Test fun dismissingTheQuestionEndsItInTheCoreToo() {
        assistant.cancelOpenQuestion()
        assertFalse(assistant.awaitingAnswer)
        assertEquals(0, open())
        assertEquals(listOf(NOTE), notes())
    }

    /** The phone cannot judge a yes, and says that it did nothing. The question stays. */
    @Test fun aYesWithoutTheModelDoesNothingAndSaysSo() {
        for (gone in listOf({ model.isUnreachable() }, { model.online(false) })) {
            for (mode in listOf(Mode.AI_FIRST, Mode.ONLY_AI)) {
                AiMode.choose(context, mode)
                gone()
                val reply = assistant.say("Ja")
                assertTrue(reply.told, reply.told.endsWith("Ich habe es deshalb noch nicht gemacht, meine Frage ist noch offen."))
                assertTrue("it can be sent again", reply.retry && !reply.ok)
                assertEquals(listOf(NOTE) to 1, notes() to open())
                model.online(true)
                model.decides("yes"); assistant.say("Ja")
            }
        }
        agrees()
    }

    @Test fun aNoCountsWithoutTheModel() {
        model.isUnreachable()
        assertEquals("Okay, dann mache ich das nicht.", assistant.say("Nein").told)
        assertEquals(0, open())
        assertEquals(listOf(NOTE), notes())
    }

    /** The model understood the no and was gone before it answered. The phone must not take "nein" for a request. */
    @Test fun aNoCountsWhenTheModelGoesAfterIt() {
        model.decides("no"); model.isUnreachable()
        assertEquals("Okay, dann mache ich das nicht.", assistant.say("Nein").told)
        assertEquals(0, open())
    }

    /** Iris said that her question is still open, so the next word answers it. */
    @Test fun aNoCountsAfterAYesThatDidNothing() {
        model.online(false)
        assertTrue(assistant.say("Ja").told.endsWith("meine Frage ist noch offen."))
        assertTrue("the microphone opens for the answer", assistant.awaitingAnswer)
        assertEquals("Okay, dann mache ich das nicht.", assistant.say("Nein").told)
        assertEquals(false to 0, assistant.awaitingAnswer to open())
    }

    /** But not when something else was said in between. */
    @Test fun aReminderOfTheQuestionLastsForOneAnswer() {
        model.online(false)
        assistant.say("Ja"); assertTrue(assistant.say("Wie spät ist es?").ok)
        assertFalse(assistant.awaitingAnswer)
        assistant.say("Nein")
        assertEquals(1, open())
    }

    /** The words she asked to hear are a yes, although the phone's network takes them for a no. */
    @Test fun theWordsSheAskedForAreAYesWithoutTheModelToo() {
        model.online(false)
        for (words in listOf("Ja, löschen", "ja löschen", "Ja, bitte löschen")) {
            val reply = assistant.say(words)
            assertTrue("$words: ${reply.told}", reply.told.endsWith("Ich habe es deshalb noch nicht gemacht, meine Frage ist noch offen."))
        }
        assertEquals(listOf(NOTE) to 1, notes() to open())
        model.online(true)
        agrees()
    }

    @Test fun backingOutCountsWithoutTheModel() {
        for (words in listOf("Stopp", "Halt", "Abbrechen", "Ja nee, lass mal")) {
            model.online(false)
            assertEquals(words, "Okay, dann mache ich das nicht.", assistant.say(words).told)
            assertEquals(words, 0, open())
            model.online(true)
            model.calls("reminder_delete" to due.named(NOTE)); assistant.say("Lösch die Erinnerung mit dem Fahrradschloss")
        }
        assertEquals(listOf(NOTE), notes())
    }

    /** The model took the question back, however old it was, and is gone. The no must not become a request of its own that writes or deletes a note. */
    @Test fun aNoToAnOlderQuestionIsNoRequestWhenTheModelGoesAfterIt() {
        due.add("$NOTE Keller")
        val before = notes()
        for (no in listOf("Nein, die Erinnerung $NOTE nicht löschen", "Lösch die Erinnerung $NOTE doch nicht", "Nein")) {
            model.says("Paris."); assistant.say("Was ist eigentlich die Hauptstadt von Frankreich?")
            model.decides("no"); model.isUnreachable()
            val reply = assistant.say(no)
            assertTrue("$no: ${reply.told}", reply.told.startsWith("Okay, dann mache ich das nicht."))
            assertFalse("without the question it would mean something else", reply.retry)
            assertEquals(no, before to 0, notes() to open())
            model.calls("reminder_delete" to due.named(NOTE)); assistant.say("Lösch die Erinnerung mit dem Fahrradschloss")
        }
    }

    /** A core that breaks takes its questions along. That is no answer to one that was asked some time ago, so the phone does what was said. */
    @Test fun aRequestIsNotTakenForANoWhenTheCoreBreaks() {
        model.says("Paris."); assistant.say("Was ist eigentlich die Hauptstadt von Frankreich?")
        model.onRequest = { model.onRequest = {}; throw AssertionError("the core cannot go on") }
        val reply = assistant.say("Wie spät ist es?")
        assertNull("it is a new core", CoreBridge.openConfirmations()?.takeIf { JSONArray(it).length() > 0 })
        assertTrue(reply.told, reply.ok && ":" in reply.told)
    }

    /** Something else is a request, which the phone takes when the model is gone; the question stays. */
    @Test fun anotherRequestWithoutTheModelIsThePhones() {
        model.isUnreachable()
        val reply = assistant.say("Wie spät ist es?")
        assertTrue(reply.told, reply.ok && ":" in reply.told)
        assertEquals(1, open())
        agrees()
    }

    /** "Ok" tells no language: it is answered in the one Iris asked in, also under an English phone. */
    @Test fun aWordWithoutALanguageTakesTheOneOfTheQuestion() {
        Locale.setDefault(Locale.ENGLISH)
        model.decides("yes")
        assertEquals("Ein einfaches Ja reicht hier nicht. $QUESTION Sag dann „Ja, löschen“.", assistant.say("Ok").told.withoutTime())
    }

    /** After the core was lost nothing is open any more, and nobody trips over it. */
    @Test fun aLostCoreTakesItsQuestionsAlong() {
        CoreBridge.reset()
        assertNull(CoreBridge.openConfirmations())
        assertFalse(assistant.awaitingAnswer)
        model.says("Womit?")
        assertEquals("Womit?", assistant.say("Ja, Erinnerung löschen").told)
        assertEquals(listOf(NOTE), notes())
    }

    private companion object {
        const val NOTE = "Zahlencode Fahrradschloss"
        const val QUESTION = "Soll ich die Erinnerung „$NOTE“ löschen?"
    }
}
