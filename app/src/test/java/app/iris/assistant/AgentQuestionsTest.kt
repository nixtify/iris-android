package app.iris.assistant

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentResult
import app.iris.draft.DraftConflicts
import app.iris.ui.preview.PanelStack
import app.iris.skills.OnlineService
import com.anisync.android.data.AppSettings
import java.time.Duration
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** What the app keeps of open questions: of the model's only where each was asked, of the phone's own how long it waits. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentQuestionsTest {
    /** What the core has open, as `agent_open` lists it. */
    private var open: String? = "[]"
    private val closed = mutableListOf<String>()
    private val questions = AgentQuestions({ open }, { closed += it })
    private val chat = Any()
    private val overlay = Any()

    private fun asked(id: String, window: Any, lang: String = "de", yes: String? = null) = AgentQuestions.Asked(AgentResult.Question(id, "note.remove", JSONObject(), yesText = yes), lang, window)

    @Test fun theCoreSaysWhatIsOpen() {
        open = """[{"id":"a","asked":true}]"""
        questions.ask(asked("a", chat, "de"))
        assertEquals("a" to "de", questions.last()?.let { it.id to it.lang })
        open = """[{"id":"a","asked":false}]"""
        assertNull("something else was said", questions.last())
        assertTrue(questions.waiting && questions.isOpen("a"))
        // carried out, closed or too old
        open = "[]"
        assertFalse(questions.waiting || questions.isOpen("a"))
        // the core is gone
        open = null
        assertFalse(questions.waiting)
    }

    @Test fun aWindowTakesOnlyItsOwnQuestionsAlong() {
        open = """[{"id":"a","asked":false},{"id":"b","asked":true}]"""
        questions.ask(asked("a", chat, "de")); questions.ask(asked("b", overlay, "en"))
        questions.cancelIn(Any())
        assertEquals(emptyList<String>(), closed)
        questions.cancelIn(overlay)
        assertEquals(listOf("b"), closed)
        assertNull("gone at once, whatever the core still lists", questions.last())
        assertTrue(questions.isOpen("a"))
    }

    /** Asked again somewhere else, it belongs there. */
    @Test fun aQuestionBelongsToTheWindowThatShowedItLast() {
        open = """[{"id":"a","asked":true}]"""
        questions.ask(asked("a", chat, "de")); questions.ask(asked("a", overlay, "de"))
        questions.cancelIn(chat)
        assertTrue(questions.isOpen("a"))
    }

    /** The core asked in a turn that nobody saw the end of. */
    @Test fun whatWasNeverShownIsClosed() {
        open = """[{"id":"a","asked":false},{"id":"b","asked":true}]"""
        questions.ask(asked("a", chat, "de"))
        assertNull(questions.last())
        questions.begin()
        assertEquals(listOf("b"), closed)
        open = null
        questions.begin()
    }

    /** What came after a tick while the user had said something new already: [AgentQuestions.begin] closed it, and it is not shown any more. */
    @Test fun whatIsClosedBeforeItIsShownStaysAway() {
        open = """[{"id":"a","asked":true}]"""
        assertTrue(questions.ask(asked("a", chat)))
        assertFalse(questions.ask(asked("b", chat)))
        assertEquals("a", shown().id)
    }

    /** Without the core the app can remind of a question; to the core it is an old one then. */
    @Test fun aReminderMakesItTheLastThingSaid() {
        open = """[{"id":"a","asked":false,"yes_text":"Ja, löschen"}]"""
        questions.ask(asked("a", chat, yes = "Ja, löschen"))
        assertNull(questions.last())
        questions.said("a")
        assertEquals("Ja, löschen", questions.last()?.yes)
        questions.said(null)
        assertNull(questions.last())
        questions.said("a"); open = "[]"
        assertNull("it is closed", questions.last())
    }

    /** The panel says "confirmed" at once, whatever a turn that still runs reports about the question. */
    @Test fun aTickCountsOnceAndAtOnce() {
        open = """[{"id":"a","asked":true}]"""
        questions.ask(asked("a", chat))
        assertEquals("a", questions.tick("a")?.id)
        assertTrue(shown().question.confirmed)
        assertNull("twice", questions.tick("a"))
        questions.update(AgentResult.questions(JSONArray("""[{"id":"a","asked":false,"confirmed":false}]""")))
        assertTrue(shown().question.confirmed)
        assertNull("nobody is asked any more", questions.last())
        assertNull("unknown", questions.tick("b"))
        questions.over("a")
        assertTrue(questions.shown.value.isEmpty())
    }

    /** It stays to say why nothing happens, until something new is said. */
    @Test fun whatWasTickedTooLateSaysSo() {
        open = """[{"id":"a","asked":true}]"""
        questions.ask(asked("a", chat)); questions.tick("a")
        open = "[]"; questions.expire("a"); questions.update(emptyList())
        assertTrue(shown().expired && !shown().question.confirmed)
        assertNull(questions.tick("a"))
        assertFalse(questions.waiting)
        questions.begin()
        assertTrue(questions.shown.value.isEmpty())
        assertTrue("there is nothing left to close", closed.isEmpty())
    }

    /** What the core does not list any more goes without a word. */
    @Test fun whatLapsedMeanwhileGoes() {
        open = """[{"id":"a","asked":true}]"""
        questions.ask(asked("a", chat))
        open = "[]"; questions.update(null)
        assertTrue(questions.shown.value.isEmpty())
    }

    private fun shown() = questions.shown.value.single()

    @Test fun aQuestionOfThePhoneWaitsTenMinutes() {
        val conversation = Conversation(AppSettings(ApplicationProvider.getApplicationContext()))
        conversation.pending = Pending.Online("Zeig mir den Text von Beispiellied", OnlineService.LYRICS)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(9))
        assertTrue(conversation.pending is Pending.Online)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        assertNull(conversation.pending)
    }

    private fun draft(id: String, asked: Boolean, revision: Int = 1) = """{"id":"$id","action":"entry.draft","asked":$asked,"draft":{"id":"d1","revision":$revision,"step":"s$revision"}}"""

    /** After a restart nobody asked it: it is shown, in no window of its own, and neither a new sentence nor a closed window throws it away. */
    @Test fun aDraftWaitsForTheUser() {
        open = "[${draft("a", asked = false)}]"
        questions.update(null)
        assertEquals(listOf("a" to null), questions.shown.value.map { it.id to it.window })
        assertEquals("s1", questions.draftStep)
        questions.begin(); questions.cancelIn(null)
        assertEquals(emptyList<String>(), closed)
        assertNull("a bare yes does not mean it", questions.last())
        assertEquals("a", PanelStack.of(questions.shown.value, chat, null).open?.question?.id)
    }

    @Test fun aDraftGoesToTheWindowIrisAsksIn() {
        open = "[${draft("a", asked = true)}]"
        questions.update(null)
        assertEquals("a", questions.claim(chat)?.id)
        assertNull(PanelStack.of(questions.shown.value, overlay, null).open)
        assertEquals("a", PanelStack.of(questions.shown.value, chat, null).open?.question?.id)
        // closing that window gives it up, not the draft
        questions.cancelIn(chat)
        assertEquals(listOf("a" to null), questions.shown.value.map { it.id to it.window })
    }

    /** Worked on again, or something stood in the way: the core asks under a new id, and it is the same draft in the same place. */
    @Test fun aDraftKeepsItsPlaceUnderANewId() {
        open = "[${draft("a", asked = true)}]"
        questions.update(null); questions.claim(chat)
        questions.blocked(DraftConflicts(listOf(DraftConflicts.Row("note", "Ahorn", "changed"))))
        open = "[${draft("b", asked = false, revision = 2)}]"
        questions.update(null)
        val now = questions.shown.value.single()
        assertEquals(Triple("b", chat as Any?, "Ahorn"), Triple(now.id, now.window, now.conflicts?.rows?.single()?.title))
        assertEquals("s2", questions.draftStep)
    }

    /** One draft and one single action: the asked one is open, the other waits beside it. */
    @Test fun twoAreShownAsTwo() {
        open = """[${draft("a", asked = false)},{"id":"n","action":"note.remove","asked":true}]"""
        questions.update(null)
        questions.ask(asked("n", chat))
        val stack = PanelStack.of(questions.shown.value, chat, null)
        assertEquals("n" to "a", stack.open?.question?.id to stack.beside?.question?.id)
        val picked = PanelStack.of(questions.shown.value, chat, PanelStack.Pick("a", over = "n"))
        assertEquals("a" to "n", picked.open?.question?.id to picked.beside?.question?.id)
        // what Iris asks after that comes first again
        assertEquals("n", PanelStack.of(questions.shown.value, chat, PanelStack.Pick("a", over = "earlier")).open?.question?.id)
        // ticked too late: that says why before the draft takes its place, and goes with the next sentence
        questions.expire("n"); open = "[${draft("a", asked = false)}]"; questions.update(null)
        val late = PanelStack.of(questions.shown.value, chat, null)
        assertEquals(Triple("n", true, "a"), Triple(late.open?.question?.id, late.open?.expired, late.beside?.question?.id))
        questions.begin()
        // the other one lapses, the draft stays
        open = "[${draft("a", asked = false)}]"
        questions.update(null)
        assertEquals("a", PanelStack.of(questions.shown.value, chat, null).open?.question?.id)
    }
}
