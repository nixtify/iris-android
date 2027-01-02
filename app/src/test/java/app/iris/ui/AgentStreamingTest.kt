package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.agent.PlainText
import app.iris.agent.host.FakeCalendar
import app.iris.agent.withoutTime
import app.iris.capabilities.HiltTestApp
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.assistant.VoiceOutput
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** The answer appears in its line while the model writes it: one line per answer, and in the end exactly the finished text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentStreamingTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val lists = ListFixtures(context)
    private val shelf = app.iris.notes.NoteFixtures(context)
    private val due = app.iris.agent.Due(context)
    private val model = FakeModel(context)
    private lateinit var chat: HomeViewModel
    private val tomorrow = LocalDate.now().plusDays(1)

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        model.connect()
        chat = HomeViewModel(SpeechInput(context), Assistant(context), VoiceOutput(context), context, AppSettings(context))
    }
    @After fun tearDown() = model.disconnect()

    private fun until(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
        assertTrue("$what: ${chat.lines.map { "${it.speaker} ${it.text} working=${it.working}" }}", done())
    }
    private val line: Line get() = chat.lines.last()
    private fun shows(text: String) = until("shows \"$text\"") { line.text == text }
    private fun answered(text: String) = until("answers \"$text\"") { line.text == text && !line.working }
    private fun answers() = chat.lines.count { it.speaker == Speaker.IRIS }
    /** The user ends the work and asks anew. Sent without that, the words would belong to the work ([AgentSpeakIntoTest]). */
    private fun endAndSend(text: String) { chat.pauseInteraction(); chat.send(text) }

    @Test fun theLineGrowsAndEndsAsTheAnswer() {
        val pen = model.writes()
        chat.send("Was steht morgen an?")
        until("asks the model") { model.asked.isNotEmpty() }
        assertTrue("the ring alone", line.working && line.status == null)
        assertEquals("", line.text)
        val answer = line
        pen.write("Morgen "); shows("Morgen")
        assertTrue(answer.working && !answer.atWork)
        pen.write("um **15"); shows("Morgen um 15")
        pen.write(" Uhr** Zahnarzt."); shows("Morgen um 15 Uhr Zahnarzt.")
        pen.done(); answered("Morgen um 15 Uhr Zahnarzt.")
        assertTrue("it stays the same line", answer === line)
        assertEquals(1, answers())
        assertTrue(answer.streamed)
    }

    @Test fun aSentenceStaysAndTheStepAndTheAnswerFollowBelowIt() {
        val reading = CountDownLatch(1); val goOn = CountDownLatch(1)
        FakeCalendar({ reading.countDown(); goOn.await(20, TimeUnit.SECONDS) }, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        val first = model.writes(); val second = model.writes()
        chat.send("Was habe ich morgen vor?")
        first.write("Ich sehe nach."); shows("Ich sehe nach.")
        assertFalse(line.atWork)
        first.calls("calendar_show", JSONObject().put("date", "$tomorrow"))
        until("reads the calendar") { reading.count == 0L && line.status == "Kalender" }
        assertEquals(listOf("Ich sehe nach.") to "", line.said to line.text)
        assertTrue("the ring stands below it", line.atWork)
        goOn.countDown()
        until("asks again") { model.asked.size == 2 }
        assertTrue(line.atWork)
        assertEquals("the word stays while the model reads the result", "Kalender", line.status)
        second.write("Um 15 Uhr"); shows("Um 15 Uhr")
        assertFalse(line.atWork)
        assertEquals(null, line.status)
        second.write(" der Zahnarzt."); second.done()
        answered("Um 15 Uhr der Zahnarzt.")
        assertEquals(listOf("Ich sehe nach."), line.said)
        assertTrue(line.card is ChatCard.Agenda)
        assertEquals(1, answers())
        // the model reads its answer again in the next turn, what it said on the way it does not
        model.says("Gern."); chat.send("Danke"); answered("Gern.")
        assertTrue(model.messages().contains("Um 15 Uhr der Zahnarzt.") && !model.messages().contains("Ich sehe nach."))
    }

    /** With a tool of its own the model can say something between two actions. Quickly one after the other, two sentences share a bubble. */
    @Test fun whatTheModelSaysBetweenTwoActionsStandsThere() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        fun say(text: String) = "say" to JSONObject().put("text", text)
        model.calls(say("Erst der Kalender."), "calendar_show" to JSONObject().put("date", "$tomorrow"), say("Dann die Liste."))
        val pen = model.writes()
        chat.send("Was habe ich morgen vor, und was fehlt noch?")
        until("both stand") { line.said == listOf("Erst der Kalender. Dann die Liste.") }
        assertTrue(line.atWork)
        pen.write("Um 15 Uhr der Zahnarzt, sonst nichts."); pen.done()
        answered("Um 15 Uhr der Zahnarzt, sonst nichts.")
        assertEquals(listOf("Erst der Kalender. Dann die Liste."), line.said)
    }

    /** Each step has its word, from the core, also one the core carries out itself. A text ends the word of the step before it. */
    @Test fun eachStepIsNamed() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        model.calls("calendar_show" to JSONObject().put("date", "$tomorrow"))
        val second = model.writes(); val third = model.writes()
        chat.send("Was steht morgen an, und setz Milch auf die Einkaufsliste")
        until("the word of the calendar") { line.atWork && line.status == "Kalender" }
        second.write("Um 15 Uhr der Zahnarzt."); shows("Um 15 Uhr der Zahnarzt.")
        assertFalse(line.atWork)
        assertEquals(null, line.status)
        second.calls("list_add", ListFixtures.added("Einkaufsliste", "Milch"))
        until("asks again") { model.asked.size == 3 && line.atWork }
        assertEquals("Listen", line.status)
        third.write("Milch steht drauf."); third.done(); answered("Milch steht drauf.")
    }

    /** Of five days asked for at once the core runs four side by side. They end when the user ends the turn, and the fifth does not begin. */
    @Test fun aCancelledTurnDoesNotSetItsWordBesideTheNextQuestion() {
        val reading = CountDownLatch(4); val goOn = CountDownLatch(1)
        FakeCalendar({ reading.countDown(); goOn.await(20, TimeUnit.SECONDS) }, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        model.calls(*Array(5) { "calendar_show" to JSONObject().put("date", "${tomorrow.plusDays(it.toLong())}") })
        val pen = model.writes()
        chat.send("Was habe ich in den nächsten Tagen vor?")
        until("reads four days") { reading.count == 0L && line.status == "Kalender" }
        endAndSend("Was ist die Hauptstadt von Frankreich?")
        ShadowLooper.idleMainLooper()
        assertEquals(null, line.status)
        val seen = mutableSetOf<String?>()
        until("asks the next question without waiting for the calendar") { seen += line.status; model.asked.size == 2 }
        goOn.countDown()   // what still reads finishes now
        pen.write("Paris."); pen.done(); answered("Paris.")
        assertEquals(setOf<String?>(null), seen)
    }

    /** What the cancelled request still delivers reaches neither the new line nor any other. */
    @Test fun aNewQuestionTakesTheHalfAnswerAway() {
        val old = model.writes(); val new = model.writes()
        chat.send("Erzähl mir eine lange Geschichte über Vulkane")
        old.write("Es war einmal"); shows("Es war einmal")
        endAndSend("Was ist die Hauptstadt von Frankreich?")
        ShadowLooper.idleMainLooper()
        val seen = mutableSetOf<String>()
        old.write("Es war einmal ein Vulkan")
        repeat(20) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2); seen += chat.lines.map { it.text } }
        new.write("Paris"); until("shows the new answer") { seen += chat.lines.map { it.text }; line.text == "Paris" }
        new.write("."); new.done(); answered("Paris.")
        assertTrue(seen.toString(), seen.none { it.startsWith("Es war") })
        assertEquals(listOf("Erzähl mir eine lange Geschichte über Vulkane", "Was ist die Hauptstadt von Frankreich?", "Paris."), chat.lines.map { it.text })
        assertFalse("the model does not hear of the half answer", model.messages().contains("Es war einmal"))
    }

    /** The action is finished in peace, but nobody waits for its answer any more. The ring goes at once; what Iris said before stays said. */
    @Test fun aSentenceStaysWhenTheUserEndsTheTurn() {
        val reading = CountDownLatch(1); val goOn = CountDownLatch(1)
        FakeCalendar({ reading.countDown(); goOn.await(20, TimeUnit.SECONDS) }, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        val pen = model.writes()
        chat.send("Was habe ich morgen vor?")
        pen.write("Ich sehe nach."); shows("Ich sehe nach.")
        pen.calls("calendar_show", JSONObject().put("date", "$tomorrow"))
        until("reads the calendar") { reading.count == 0L }
        chat.pauseInteraction()
        ShadowLooper.idleMainLooper()
        assertEquals(listOf(emptyList(), listOf("Ich sehe nach.")), chat.lines.map { it.said })
        assertTrue(line.text.isEmpty() && !line.atWork)
        goOn.countDown()
    }

    @Test fun leavingTheScreenTakesTheHalfAnswerAway() {
        val pen = model.writes()
        chat.send("Erzähl mir eine lange Geschichte über Vulkane")
        pen.write("Es war einmal"); shows("Es war einmal")
        chat.pauseInteraction()
        until("the line goes") { answers() == 0 }
    }

    @Test fun aBreakInTheMiddleIsSaidInPlaceOfTheText() {
        val pen = model.writes()
        chat.send("Wer hat die Glühbirne erfunden und warum?")
        pen.write("Thomas"); shows("Thomas")
        pen.breaks()
        answered("Dein KI-Server ist gerade nicht erreichbar.")
        assertEquals(1, answers())
    }

    @Test fun afterABreakThePhonesAnswerReplacesTheText() {
        val pen = model.writes()
        chat.send("Setz Brot auf die Einkaufsliste")
        pen.write("Ich setze"); shows("Ich setze")
        pen.breaks()
        until("the phone answers") { !line.working }
        assertFalse(line.text, line.text.contains("Ich setze"))
        assertEquals(listOf("Brot"), lists.titles())
        assertEquals(1, answers())
    }

    @Test fun theQuestionBeforeAnActionIsThePanels() {
        due.add("Zahlencode Fahrradschloss")
        val pen = model.writes()
        chat.send("Lösch die Erinnerung mit dem Fahrradschloss")
        pen.write("Die alte Notiz also."); shows("Die alte Notiz also.")
        pen.calls("reminder_delete", due.named("Zahlencode Fahrradschloss"))
        until("asks") { !line.working }
        assertEquals(listOf("Die alte Notiz also.") to "", line.said to line.text)
        assertEquals("reminder.delete", chat.preview.value?.question?.action)
        assertEquals(1, answers())
        model.decides("yes", "reminder.delete"); model.says("Ist weg.")
        chat.send("Ja, Erinnerung löschen"); answered("Ist weg.")
        assertNull(chat.preview.value)
        // the next request tells the model what it asked, and not what it said before
        model.says("Paris.")
        chat.send("Was ist die Hauptstadt von Frankreich?"); answered("Paris.")
        assertTrue(model.messages(), model.messages().withoutTime().contains("Soll ich die Erinnerung „Zahlencode Fahrradschloss“ löschen?") && !model.messages().contains("Die alte Notiz also."))
    }

    /** The core's own action is named second and shown second, although the phone's cards and the core's reach the app separately. */
    @Test fun theCardsStandInTheOrderOfTheActions() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        val milk = "list_add" to ListFixtures.added("Einkaufsliste", "Milch")
        val calendar = "calendar_show" to JSONObject().put("date", "$tomorrow")
        for (calls in listOf(listOf(milk, calendar), listOf(calendar, milk))) {
            model.calls(*calls.toTypedArray()); model.says("Beides erledigt.")
            chat.send("Was steht morgen an, und setz Milch auf die Einkaufsliste")
            until("shows two cards") { !line.working && line.moreCards.size == 1 }
            assertEquals(calls.map { if (it === milk) ChatCard.LocalItems::class else ChatCard.Agenda::class }, listOf(line.card!!::class, line.moreCards.single()::class))
        }
    }

    /** What came before the question stays with the answer that asked. What stood behind it waits for no yes: the model calls it again. */
    @Test fun afterAYesOnlyTheCardsOfTheRestAreShown() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        due.add("Zahlencode Fahrradschloss")
        fun add(list: String, item: String) = "list_add" to ListFixtures.added(list, item)
        model.calls(add("Einkaufsliste", "Brot"), "reminder_delete" to due.named("Zahlencode Fahrradschloss"))
        chat.send("Setz Brot auf die Einkaufsliste, lösch die Erinnerung mit dem Fahrradschloss, pack den Pass ein und sag, was morgen ansteht")
        until("asks") { !line.working }
        assertEquals("Einkaufsliste", (line.card as ChatCard.LocalItems).title)
        model.decides("yes", "reminder.delete"); model.calls(add("Packliste", "Pass"), "calendar_show" to JSONObject().put("date", "$tomorrow")); model.says("Alles erledigt.")
        chat.send("Ja, Erinnerung löschen"); answered("Alles erledigt.")
        val cards = listOf(line.card!!) + line.moreCards
        assertFalse(cards.toString(), cards.any { it is ChatCard.LocalItems && it.title == "Einkaufsliste" })
        assertEquals("Packliste", (cards[cards.lastIndex - 1] as ChatCard.LocalItems).title)
        assertTrue(cards.last() is ChatCard.Agenda)
    }

    /** The main thread does nothing here while the model writes: the turn goes on without it. */
    @Test fun manyPiecesDoNotWaitForTheScreen() {
        val pen = model.writes()
        chat.send("Zähl bis fünfhundert")
        until("asks the model") { model.asked.size == 1 }
        val whole = (1..500).joinToString(" ") { if (it % 50 == 0) "**$it**" else "$it" }
        whole.split(" ").forEachIndexed { i, word -> pen.write(if (i == 0) word else " $word") }
        val end = System.currentTimeMillis() + 10_000
        while (!pen.empty && System.currentTimeMillis() < end) Thread.sleep(5)
        assertTrue("the core took every piece", pen.empty)
        assertEquals("nothing was drawn meanwhile", "", line.text)
        pen.done()
        answered(PlainText.of(whole))
    }
}
