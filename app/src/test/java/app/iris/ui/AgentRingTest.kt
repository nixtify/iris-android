package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings
import app.iris.agent.AgentTexts
import app.iris.agent.AiMode
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.assistant.Reply
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.closeChannel
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.restrictBattery
import app.iris.local.Phone.shown
import app.iris.local.RingFinding
import app.iris.local.RingOutcome
import java.time.LocalDate
import java.util.Locale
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

/** From the sentence to the card: a timer or reminder the user would not notice is never passed off as set, whatever the model says. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentRingTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val shelf = app.iris.notes.NoteFixtures(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant
    private val tomorrow = LocalDate.now().plusDays(1)

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        allowNotifications(context, false); exactAlarms(true)
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() = model.disconnect()

    private val timer = "timer_set" to JSONObject().put("seconds", 300)
    private val reminder = "reminder_create" to JSONObject().put("title", "Pflanzen gießen").put("date", "$tomorrow").put("time", "08:00")
    private fun cards(reply: Reply) = listOfNotNull(reply.card) + reply.moreCards
    private fun ring(reply: Reply) = cards(reply).filterIsInstance<ChatCard.Ring>().also { assertTrue("one card at most: $it", it.size <= 1) }.singleOrNull()?.findings
    private fun titles(kind: EntryKind) = store.all(kind).map { it.title }

    @Test fun aTimerNobodyWouldHearIsNotSet() {
        model.calls(timer)
        model.says("Dein Timer läuft, ich melde mich in fünf Minuten.")
        val reply = assistant.say("Stell einen Timer auf fünf Minuten")
        assertEquals("the card stands beside whatever the model claims", setOf(RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET)), ring(reply))
        assertFalse(model.results().single().getBoolean("ok"))
        assertTrue("no timer, no alarm, no countdown", titles(EntryKind.TIMER).isEmpty() && alarms(context).isEmpty() && shown(context).isEmpty())
    }

    /** The server is gone after the timer was refused: nothing was done, so the phone takes the request, and says why there is no timer. */
    @Test fun afterARefusedTimerThePhoneStepsIn() {
        model.calls(timer); model.isUnreachable()
        val reply = assistant.say("Stell einen Timer auf fünf Minuten")
        assertFalse(reply.ok)
        assertTrue(reply.text, reply.text.startsWith("Den Timer für 5 Minuten habe ich nicht gestellt."))
        assertEquals(setOf(RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET)), ring(reply))
    }

    @Test fun aReminderIsKeptAndTheCardSaysItIsSilent() {
        model.calls(reminder)
        model.says("Ist notiert.")
        val reply = assistant.say("Erinnere mich morgen um acht ans Pflanzengießen")
        assertEquals(setOf(RingFinding(EntryKind.REMINDER, RingOutcome.SILENT)), ring(reply))
        assertTrue("its own card is there too", cards(reply).any { it is ChatCard.LocalItems })
        assertEquals(listOf("Pflanzen gießen"), titles(EntryKind.REMINDER))
        assertEquals("planned, for when the user allows it", 1, alarms(context).size)
    }

    @Test fun severalResultsShareOneCard() {
        model.calls(timer, reminder, "timer_set" to JSONObject().put("seconds", 600))
        model.says("Alles gestellt.")
        assertEquals(setOf(RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET), RingFinding(EntryKind.REMINDER, RingOutcome.SILENT)),
            ring(assistant.say("Zwei Timer und eine Erinnerung ans Pflanzengießen, bitte")))
    }

    @Test fun onlyTheTimerChannelIsOff() {
        allowNotifications(context); closeChannel(context, "iris-timer-alarm")
        model.calls(timer, reminder)
        model.says("Beides steht.")
        assertEquals(setOf(RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET)), ring(assistant.say("Timer auf fünf Minuten, und erinnere mich morgen um acht ans Gießen")))
        assertEquals(1, titles(EntryKind.REMINDER).size)
    }

    @Test fun thereIsNoCardWhenAllIsWell() {
        allowNotifications(context)
        model.calls(timer, reminder); model.says("Beides steht.")
        assertEquals(null, ring(assistant.say("Timer auf fünf Minuten, und erinnere mich morgen um acht ans Gießen")))
        assertEquals(2, alarms(context).size)
    }

    @Test fun whatWasAllowedMeanwhileNeedsNoCard() {
        model.calls(timer)
        model.calls("list_add" to JSONObject().put("list", "Einkauf").put("items", org.json.JSONArray(listOf("Tee"))))
        model.says("Probier es noch einmal.")
        // the timer is refused in the first round; by the time the list is written the user has allowed it
        model.onRequest = { if (model.asked.size == 2) allowNotifications(context) }
        assertEquals(null, ring(assistant.say("Timer auf fünf Minuten und Tee auf die Liste Einkauf")))
        assertTrue("it was refused all the same", titles(EntryKind.TIMER).isEmpty())
    }

    @Test fun withRestrictedBatteryUseItMayBeLate() {
        allowNotifications(context); restrictBattery(context)
        model.calls(timer); model.says("Läuft.")
        assertEquals(setOf(RingFinding(EntryKind.TIMER, RingOutcome.LATE)), ring(assistant.say("Stell einen Timer auf fünf Minuten")))
        assertTrue(model.results().single().getBoolean("may_ring_late"))
        assertEquals(1, titles(EntryKind.TIMER).size)
    }

    /** Undoing brings a reminder back: its kind stands in the result, because the action does not name it. */
    @Test fun whatUndoingBringsBackIsCheckedToo() {
        model.calls(reminder); model.says("Ist notiert.")
        assistant.say("Erinnere mich morgen um acht ans Pflanzengießen")
        model.calls("reminder_move" to JSONObject().put("title", "Pflanzen gießen").put("date", "$tomorrow").put("time", "09:00")); model.says("Verschoben.")
        assertEquals("a moved reminder is silent as well", setOf(RingFinding(EntryKind.REMINDER, RingOutcome.SILENT)), ring(assistant.say("Verschieb sie auf neun")))
        model.calls("entry_undo" to JSONObject()); model.says("Zurückgenommen.")
        val undone = assistant.say("Mach das rückgängig")
        assertEquals("${model.results()}", setOf(RingFinding(EntryKind.REMINDER, RingOutcome.SILENT)), ring(undone))
        assertEquals("reminder", model.results().last().getJSONArray("undone").getJSONObject(0).getString("kind"))
    }

    /** Reading what other apps show is another permission on another page. */
    @Test fun theNotificationsOfOtherAppsHaveTheirOwnCard() {
        allowNotifications(context)
        model.calls("music_playing" to JSONObject()); model.says("Das sehe ich gerade nicht.")
        val reply = assistant.say("Welches Lied läuft gerade?")
        assertEquals(listOf<ChatCard>(ChatCard.NotificationAccess), cards(reply))
        allowNotifications(context, false)
        model.calls("music_playing" to JSONObject(), timer); model.says("Beides ging nicht.")
        val both = cards(assistant.say("Welches Lied läuft, und stell einen Timer auf fünf Minuten"))
        assertEquals(setOf(ChatCard.NotificationAccess, ChatCard.Ring(setOf(RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET)))), both.toSet())
    }

    /** What was done before a question is shown with the question, and not again with the answer to it. */
    @Test fun aQuestionInBetweenShowsTheCardOnce() {
        shelf.add("Beispielnotiz")
        model.calls(timer)
        model.calls("note_delete" to shelf.named("Beispielnotiz"))
        val question = assistant.say("Timer auf fünf Minuten, und lösch die Beispielnotiz")
        assertTrue(question.text, question.text.contains("Beispielnotiz") && assistant.awaitingAnswer)
        assertEquals(setOf(RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET)), ring(question))
        model.decides("yes", "note.delete"); model.says("Die Notiz ist weg.")
        assertEquals(null, ring(assistant.say("Ja, Notiz löschen")))
    }

    /** Without the model the core writes the sentence itself; the card is the same. */
    @Test fun thePhonesOwnAnswerHasTheCardToo() {
        AiMode.choose(context, AgentSettings.Mode.BALANCED)
        val refused = assistant.say("Timer für 5 Minuten")
        assertEquals(setOf(RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET)), ring(refused))
        assertTrue(titles(EntryKind.TIMER).isEmpty() && shown(context).isEmpty())
        val silent = assistant.say("Erinnere mich morgen um 8 Uhr an Pflanzen gießen")
        assertEquals(silent.text, setOf(RingFinding(EntryKind.REMINDER, RingOutcome.SILENT)), ring(silent))
        assertEquals(1, titles(EntryKind.REMINDER).size)
        allowNotifications(context)
        assertEquals(null, ring(assistant.say("Timer für 5 Minuten")))
        assertEquals(1, titles(EntryKind.TIMER).size)
        assertTrue("no turn of the model; it may only tidy the entry", model.asked.none { it.has("tools") })
    }

    /** The core names what a question is about; the question says it, so the user knows what the yes is for. */
    @Test fun aQuestionNamesWhatItIsAbout() {
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
        val texts = AgentTexts(context, "de")
        fun args(vararg values: Pair<String, Any>) = JSONObject(mapOf(*values))
        assertEquals("Soll ich die Erinnerung „Müll“ löschen?", texts.question("reminder.delete", args("title" to "Müll")))
        val dated = texts.question("reminder.delete", args("title" to "Müll", "at" to "${tomorrow}T16:05"))
        assertTrue(dated, dated.contains("16:05") && dated.contains("„Müll“") && !dated.contains("T16"))
        assertEquals("Soll ich alle 3 offenen Erinnerungen löschen?", texts.question("reminder.clear", args("count" to 3)))
        assertEquals("Soll ich alle 12 Notizen löschen?", texts.question("note.clear", args("count" to 12)))
        assertEquals("Soll ich deine Notiz löschen?", texts.question("note.clear", args("count" to 1)))
        assertEquals("Soll ich alle Notizen löschen?", texts.question("note.clear", args()))
        assertEquals("Soll ich deine offene Erinnerung löschen?", texts.question("reminder.clear", args("count" to 1)))
        assertEquals("Soll ich Mia in Signal antworten: „Bis gleich“?", texts.question("notification.reply", args("from" to "Mia", "app" to "Signal", "message" to "Bis gleich")))
        assertEquals("Soll ich Mia antworten: „Bis gleich“?", texts.question("notification.reply", args("from" to "Mia", "message" to "Bis gleich")))
    }
}
