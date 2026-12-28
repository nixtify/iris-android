package app.iris.ui

import android.Manifest
import app.iris.assistant.ChatCard
import app.iris.capabilities.HiltTestApp
import app.iris.skills.OnlineService
import app.iris.ui.ChatStage.Companion.NOTE
import app.iris.ui.preview.ActionPreview
import app.iris.ui.preview.ActionPreviews
import app.iris.ui.preview.PanelPhase
import java.time.LocalDate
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

/** What a sentence does to the panel, line by line as in `docs/DESIGN.md` section 6, and that it shows what the core checked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class, qualifiers = "de-rDE")
class AgentPanelTest {
    private val stage = ChatStage()
    private val model get() = stage.model
    private val tomorrow = LocalDate.now().plusDays(1)

    @Before fun setUp() = stage.open()
    @After fun tearDown() = stage.close()

    private fun words(preview: ActionPreview) = (listOf(preview.title) + preview.lines.map { it.toString() }).joinToString(" | ")
    private fun shown() = words(ActionPreviews(stage.context).of(stage.question!!))

    @Test fun aYesInWordsClosesIt() = with(stage) {
        asksToDelete()
        model.decides("yes", "note.remove"); model.says("Ist gelöscht.")
        say("Ja, löschen")
        assertNull(panel); assertTrue(notes().isEmpty())
        assertEquals("Ist gelöscht.", texts.last())
    }

    /** While she writes that it is done, nothing asks any more whether to do it. */
    @Test fun itIsGoneWhenIrisBeginsToSaySo() = with(stage) {
        asksToDelete()
        model.decides("yes", "note.remove"); val answer = model.writes()
        chat.send("Ja, löschen")
        answer.write("Ist"); until("she writes") { texts.last() == "Ist" }
        assertNull(panel)
        answer.write(" gelöscht."); answer.done(); quiet()
        // what is still open keeps its look until the answer is over
        store.put(app.iris.local.LocalEntry(kind = app.iris.local.EntryKind.NOTE, title = NOTE))
        asksToDelete()
        val paris = model.writes()
        chat.send("Was ist die Hauptstadt von Frankreich?")
        paris.write("Paris"); until("she writes") { texts.last() == "Paris" }
        assertEquals(PanelPhase.ASKED, phase)
        paris.write("."); paris.done(); quiet()
        assertEquals(PanelPhase.WAITING, phase)
    }

    @Test fun aNoClosesIt() = with(stage) {
        asksToDelete()
        model.decides("no"); model.says("Gut, sie bleibt.")
        say("Nein")
        assertNull(panel); assertEquals(listOf(NOTE), notes())
    }

    /** The old version stays until the new one is there; where none comes, it closes. */
    @Test fun aChangeShowsTheNewVersion() = with(stage) {
        fun event(time: String) = "calendar_event" to JSONObject().put("title", "Friseur").put("date", "$tomorrow").put("time", time)
        shadowOf(context).grantPermissions(Manifest.permission.WRITE_CALENDAR)
        // read first, so that the core wants a yes for the event
        app.iris.agent.host.FakeCalendar({}, app.iris.agent.host.FakeCalendar.event("Zahnarzt", tomorrow, 9, 10)).install(context)
        model.calls("calendar_show" to JSONObject().put("date", "$tomorrow"), event("15:00"))
        say("Schau, ob morgen um drei frei ist, und trag den Friseur ein")
        assertTrue(shown(), "15:00" in shown())
        val first = question!!.id
        model.decides("change"); model.calls(event("17:00"))
        say("Lieber um 17 Uhr")
        assertTrue(shown(), "17:00" in shown() && "15:00" !in shown())
        assertFalse(first == question!!.id)
        assertEquals(PanelPhase.ASKED, phase)
        model.decides("change"); model.says("Welcher Tag passt dir?")
        say("Lieber an einem anderen Tag")
        assertNull(panel)
    }

    @Test fun somethingElseLeavesItWaiting() = with(stage) {
        asksToDelete()
        model.says("Paris."); say("Was ist die Hauptstadt von Frankreich?")
        assertEquals(PanelPhase.WAITING, phase)
        // a bare yes is not taken for it: it is asked again
        model.decides("yes"); say("Ja")
        assertEquals(PanelPhase.ASKED, phase); assertEquals(listOf(NOTE), notes())
        // the tick counts in both states
        model.says("Paris, wie gesagt."); say("Und noch einmal die Hauptstadt von Frankreich?")
        assertEquals(PanelPhase.WAITING, phase)
        model.says("Ist gelöscht.")
        chat.confirmQuestion(question!!.id)
        until("it is done") { notes().isEmpty() && panel == null }
    }

    @Test fun aYesThatDoesNotNameItSaysHow() = with(stage) {
        asksToDelete()
        assertFalse("not from the beginning", question!!.needsNamed)
        model.decides("yes"); say("Ja")
        assertEquals(true to "Ja, löschen", question!!.needsNamed to question!!.yesText)
        assertEquals(PanelPhase.ASKED, phase)
        model.says("Paris."); say("Was ist die Hauptstadt von Frankreich?")
        assertFalse("it goes with the next result", question!!.needsNamed)
    }

    /** Whatever the model writes about it, the panel shows what will really happen. */
    @Test fun theModelsWordsDoNotReachThePanel() = with(stage) {
        val pen = model.writes()
        chat.send("Lösch die Notiz mit dem Fahrradschloss")
        pen.write("Ich lösche gleich die Notiz „Einkaufszettel“ von 08:00 Uhr.")
        pen.calls("note_remove", JSONObject().put("text", NOTE))
        quiet()
        assertTrue(shown(), NOTE in shown())
        assertFalse(shown(), "Einkaufszettel" in shown() || "08:00" in shown())
        assertEquals("what it wrote stays in the chat as it is", listOf("Ich lösche gleich die Notiz „Einkaufszettel“ von 08:00 Uhr."), chat.lines.last().said)
    }

    /** A service is asked for in the panel too, which says where the title goes. */
    @Test fun aServiceIsNamed() = with(stage) {
        context.getSharedPreferences("iris-online", 0).edit().clear().commit()
        model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied"))
        say("Zeig mir den Text von Beispiellied")
        assertEquals(OnlineService.LYRICS.host, question!!.consent)
        assertTrue(shown(), "genius.com" in shown() && "Beispiellied" in shown())
        chat.cancelQuestion(question!!.id)
        assertFalse(app.iris.skills.OnlineConsent.allowed(context, OnlineService.LYRICS))
    }

    /** Each window shows its own question only, and only one is open: the newer takes the place of the older. */
    @Test fun eachWindowShowsItsOwn() = with(stage) {
        val overlay = window("overlay")
        asksToDelete()
        assertNull(overlay.preview.value)
        model.calls("note_remove" to JSONObject().put("text", NOTE))
        overlay.send("Lösch die Notiz mit dem Fahrradschloss")
        until("it moves") { overlay.preview.value != null && panel == null }
    }

    /** What was done before the question is shown in the chat, the question is not. */
    @Test fun theCardsOfTheSameRequestStandInTheChat() = with(stage) {
        model.calls("list_add" to JSONObject().put("list", "Einkaufsliste").put("items", org.json.JSONArray(listOf("Brot"))), "note_remove" to JSONObject().put("text", NOTE))
        say("Setz Brot auf die Einkaufsliste und lösch die Notiz mit dem Fahrradschloss")
        assertTrue(chat.lines.last().card is ChatCard.LocalItems)
        assertEquals("", texts.last())
        assertEquals(PanelPhase.ASKED, phase)
    }
}
