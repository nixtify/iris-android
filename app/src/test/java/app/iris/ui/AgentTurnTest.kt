package app.iris.ui

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings
import app.iris.agent.AiConsent
import app.iris.agent.FakeModel
import app.iris.agent.TestKeystore
import app.iris.agent.host.FakeCalendar
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.local.Phone.allowNotifications
import java.time.LocalDate
import java.util.Locale
import org.json.JSONArray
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
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** A sentence from the chat to the answer: the assistant, the real core and the phone's actions. Only the model is a [FakeModel]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentTurnTest {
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
    @After fun tearDown() = model.disconnect()

    private fun ownKey(key: String) = IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", key)
    private fun args(vararg values: Pair<String, Any>) = JSONObject(mapOf(*values))
    private fun titles(kind: EntryKind) = store.all(kind).map { it.title }

    @Test fun theModelLooksSomethingUpAndTheAnswerIsItsOwn() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        model.calls("calendar_show" to args("date" to "$tomorrow"))
        model.says("Morgen um **15 Uhr** bist du beim Zahnarzt.")
        val reply = assistant.say("Was habe ich morgen vor?")
        assertEquals("Morgen um 15 Uhr bist du beim Zahnarzt.", reply.text)
        assertTrue(reply.card.toString(), reply.card is ChatCard.Agenda)
        // the core offered the calendar, passed the sentence on, and gave the model what the phone found
        assertTrue("calendar_show" in model.tools())
        assertTrue(model.messages(0).contains("Was habe ich morgen vor?"))
        assertEquals("Zahnarzt", model.results().single().getJSONArray("events").getJSONObject(0).getString("title"))
        assertEquals(2, model.asked.size)
    }

    @Test fun twoThingsAtOnceAreBothDoneAndBothShown() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        model.calls("calendar_show" to args("date" to "$tomorrow"), "list_add" to args("list" to "Einkaufsliste", "items" to JSONArray(listOf("Milch", "Eier"))))
        model.says("Morgen ist der Zahnarzt, Milch und Eier stehen auf der Liste.")
        val reply = assistant.say("Was steht morgen an, und setz Milch und Eier auf die Einkaufsliste")
        assertEquals(setOf("Milch", "Eier"), titles(EntryKind.LIST_ITEM).toSet())
        assertEquals(listOf(true, true), model.results().map { it.getBoolean("ok") })
        assertEquals(setOf(ChatCard.Agenda::class, ChatCard.LocalItems::class), (listOf(reply.card!!) + reply.moreCards).map { it::class }.toSet())
    }

    @Test fun theConversationGoesAlongWithTheNextRequest() {
        model.says("Paris."); model.says("Etwa zwei Millionen.")
        assistant.say("Was ist die Hauptstadt von Frankreich?")
        assertEquals("Etwa zwei Millionen.", assistant.say("Und wie viele Leute wohnen da?").text)
        assertTrue(model.messages(), model.messages().contains("Paris."))
    }

    @Test fun whatThePhoneAnsweredGoesAlongOnlyWhenItIsNotPrivate() {
        store.put(app.iris.local.LocalEntry(kind = EntryKind.NOTE, title = "Zahlencode Fahrradschloss"))
        IrisCloudPreferences.setAiLevel(context, 2)
        assistant.say("Zeig meine Notizen")
        assertTrue("the phone answers this one itself: ${assistant.lastLogNote()}", model.asked.isEmpty())
        IrisCloudPreferences.setAiLevel(context, 3)
        model.says("Gern.")
        assistant.say("Danke dir, das war gut so.")
        assertFalse(model.messages(), model.messages().contains("Fahrradschloss"))
    }

    /** "KI-Einsatz": 1 and 2 leave a plain command to the phone, 3 gives everything to the model, 4 all but the easiest. */
    @Test fun theLevelDecidesWhoAnswers() {
        for (level in listOf(1, 2, 4)) {
            IrisCloudPreferences.setAiLevel(context, level)
            assistant.say("Timer für 5 Minuten")
            assertTrue("level $level: ${assistant.lastLogNote()}", model.asked.isEmpty())
        }
        assertEquals(3, titles(EntryKind.TIMER).size)
        IrisCloudPreferences.setAiLevel(context, 3)
        model.says("Läuft schon.")
        assertEquals("Läuft schon.", assistant.say("Timer für 5 Minuten").text)
        // two requests in one sentence are the model's at every level
        for (level in 1..4) {
            IrisCloudPreferences.setAiLevel(context, level)
            model.says("Erledigt.")
            assertEquals("level $level", "Erledigt.", assistant.say("Stell einen Timer auf 5 Minuten und setz danach Milch auf die Einkaufsliste").text)
        }
    }

    @Test fun theYesOfAnEarlierVersionSendsNothing() {
        AiConsent.withdraw(context)
        context.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE).edit().putBoolean("or-consent", true).commit()
        for (sentence in listOf("Setz Brot auf die Einkaufsliste", "Wer hat die Glühbirne erfunden?", "Erzähl mir etwas über Vulkane und stell einen Timer auf 5 Minuten")) assistant.say(sentence)
        assertTrue(model.asked.isEmpty())
        assertTrue("Brot" in titles(EntryKind.LIST_ITEM))
    }

    @Test fun theYesIsForTheProviderThatIsChosen() {
        AiConsent.withdraw(context); AiConsent.give(context, CloudProviderId.VENICE)
        assistant.say("Setz Brot auf die Einkaufsliste")
        assertTrue(model.asked.isEmpty())
        assertEquals(AgentSettings.Mode.LOCAL, AgentSettings.mode(context))
    }

    @Test fun thePhoneStepsInWhenTheModelCannotBeReached() {
        model.isUnreachable()
        val quiet = assistant.say("Setz Brot auf die Einkaufsliste")
        assertEquals(listOf("Brot"), titles(EntryKind.LIST_ITEM))
        assertFalse("level 3 needs no word about it: ${quiet.text}", quiet.text.contains("erreichbar"))
        IrisCloudPreferences.setAiLevel(context, 4)
        model.isUnreachable()
        val told = assistant.say("Setz Milch auf die Einkaufsliste und danach Eier")
        assertTrue(told.text, told.text.startsWith("Dein KI-Server war nicht erreichbar, darum habe ich ohne KI geantwortet."))
        assertTrue("Milch" in titles(EntryKind.LIST_ITEM))
    }

    @Test fun aFailureTheUserCanFixIsSaidWithTheLocalAnswer() {
        model.fails(401)
        val reply = assistant.say("Setz Brot auf die Einkaufsliste")
        assertEquals(listOf("Brot"), titles(EntryKind.LIST_ITEM))
        assertTrue(reply.text, reply.text.contains("hat den Schlüssel abgelehnt"))
    }

    /** What was done before the failure is not done a second time by the phone. */
    @Test fun afterAnActionTheFailureItselfIsTheAnswer() {
        model.calls("list_add" to args("list" to "Einkaufsliste", "items" to JSONArray(listOf("Brot"))))
        model.isUnreachable()
        val reply = assistant.say("Setz Brot auf die Einkaufsliste")
        assertEquals(listOf("Brot"), titles(EntryKind.LIST_ITEM))
        assertFalse(reply.ok)
        assertTrue(reply.text, reply.text.startsWith("Dein KI-Server war nicht erreichbar. Davor erledigt:"))
        assertTrue(reply.card is ChatCard.LocalItems)
    }

    /** A key with a character no request can carry fails the turn and nothing after it. */
    @Test fun aKeyThatCannotBeSentDoesNotLockTheNextTurns() {
        TestKeystore.install(); ownKey("schlüssel-beispiel")
        try {
            assertEquals("Dein KI-Server war nicht erreichbar.", assistant.say("Wer hat die Glühbirne erfunden und warum?").text)
            assertTrue(model.asked.isEmpty())
            ownKey("example-key")
            model.says("Thomas Edison.")
            assertEquals("Thomas Edison.", assistant.say("Wer hat die Glühbirne erfunden und warum?").text)
        } finally { IrisCloudPreferences.clearCustomKey(context) }
    }

    /** The phone takes over, and does not make the user wait for the same model a second time just to tidy up the new entry. */
    @Test fun anEntryMadeAfterAFailureIsNotTidiedUpOnline() {
        model.isUnreachable()
        assistant.say("Setz Brot auf die Einkaufsliste")
        assertEquals(listOf("Brot"), titles(EntryKind.LIST_ITEM))
        assertEquals(1, model.asked.size)
    }

    /** Where the phone answers a plain command itself, no model failed before: only the missing connection says not to ask. */
    @Test fun anEntryMadeOfflineIsNotTidiedUpOnline() {
        IrisCloudPreferences.setAiLevel(context, 2)
        model.online(false)
        assistant.say("Setz Brot auf die Einkaufsliste")
        assertEquals(listOf("Brot"), titles(EntryKind.LIST_ITEM))
        assertTrue(model.asked.isEmpty())
    }

    @Test fun offlineThePhoneAnswersWithoutTryingTheNetwork() {
        model.online(false)
        assistant.say("Setz Brot auf die Einkaufsliste")
        assertEquals(listOf("Brot"), titles(EntryKind.LIST_ITEM))
        val knowledge = assistant.say("Wer hat die Glühbirne erfunden?")
        assertFalse(knowledge.ok)
        assertTrue(knowledge.text, knowledge.text.contains("du bist gerade offline"))
        assertTrue(model.asked.isEmpty())
    }

    /** The core asked the model already; the phone does not send the same question again. */
    @Test fun aQuestionThePhoneCannotAnswerIsAskedOnce() {
        IrisCloudPreferences.setAiLevel(context, 2)
        model.isUnreachable()
        val reply = assistant.say("Wer hat die Glühbirne erfunden und warum?")
        assertEquals(1, model.asked.size)
        assertFalse(reply.ok)
        assertEquals("Dein KI-Server war nicht erreichbar.", reply.text)
    }
}
