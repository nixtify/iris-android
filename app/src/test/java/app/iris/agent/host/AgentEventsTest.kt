package app.iris.agent.host

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentText
import app.iris.assistant.ChatCard
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The core's events as the turn hears them: in their order, for the turn they name, and only while somebody waits for it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentEventsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val actions = HostActions(context)
    private val words = mutableListOf<String?>()
    private val turn = turn()
    private var seq = 0

    private fun turn() = HostTurn(context, "de", object : TurnView {
        override fun status(text: String?) { words += text }
        override fun leaving(card: ChatCard) = Unit
    })
    private fun event(kind: String, id: Int, state: String, of: HostTurn = turn, number: Int = ++seq) = JSONObject().put("turn", of.id).put("seq", number).put("kind", kind).put("id", id).put("state", state)
    private fun says(id: Int, state: String, text: String, of: HostTurn = turn) = actions.hear(event("say", id, state, of).put("text", text).toString())
    private fun step(id: Int, state: String, word: String? = null) = actions.hear(event("step", id, state).put("action", "example.show").putOpt("word", word).toString())
    private fun during(what: () -> Unit) = actions.during(turn, what)
    private val shown get() = turn.text.state.value

    @Test fun aSentenceThenAStepThenTheAnswer() = during {
        says(1, "open", "Ich sehe"); says(1, "open", "Ich sehe nach."); says(1, "interim", "Ich sehe nach.")
        step(2, "started", "Kalender"); step(2, "finished", "Kalender")
        assertEquals("its word stays while the model reads the result", "Kalender", words.last())
        says(3, "open", "Um 15 Uhr"); says(3, "answer", "Um 15 Uhr der Zahnarzt.")
        assertEquals(AgentText.State(listOf(AgentText.Interim(1, "Ich sehe nach.")), 3, "Um 15 Uhr der Zahnarzt."), shown)
        assertEquals("with the next text it is over", listOf(null, "Kalender", null), words)
    }

    /** Of several at once the one begun last is named, and when that is over, one that still runs. */
    @Test fun ofSeveralStepsTheLastOneIsNamed() = during {
        step(1, "started", "Stundenplan"); step(2, "started", "Hausaufgaben"); step(3, "started", "Wetter")
        assertEquals("Wetter", words.last())
        step(3, "finished"); assertEquals("Hausaufgaben", words.last())
        step(1, "finished"); assertEquals("Hausaufgaben", words.last())
        step(2, "finished"); assertEquals("Hausaufgaben", words.last())
    }

    /** A module this version of the app and its core have no word for: the ring alone, and not the word of the step before. */
    @Test fun aStepWithoutAWordShowsNone() = during { step(1, "started", "Wetter"); step(2, "started"); assertEquals(null, words.last()) }

    /** Nobody saw it being written: it comes with the result of the turn, in one piece. */
    @Test fun anAnswerInOnePieceIsNotShownBeforeTheResult() = during { says(1, "answer", "Paris."); assertEquals("", shown.text) }

    @Test fun whatBrokeOffIsGone() = during {
        says(1, "interim", "Ich sehe nach."); says(2, "open", "Thom"); says(2, "dropped", "Thom")
        assertEquals("" to listOf("Ich sehe nach."), shown.text to shown.interims.map { it.text })
    }

    @Test fun eventsOfAnotherTurnReachNobodyElse() {
        val old = turn()
        actions.during(old) { says(1, "open", "Es war einmal", old) }
        during {
            says(2, "open", "Es war einmal ein Vulkan", old)
            assertEquals("the turn is over", "Es war einmal", old.text.state.value.text)
            says(3, "open", "Paris")
            // a tick waits behind this turn, and each hears its own
            val tick = turn()
            Thread { actions.during(tick) { says(4, "open", "Ist gelöscht.", tick) } }.run { start(); join() }
            assertEquals("Paris" to "Ist gelöscht.", shown.text to tick.text.state.value.text)
        }
    }

    @Test fun whatIsOlderUnknownOrTooLateHasNoEffect() = during {
        says(1, "open", "Paris")
        actions.hear(event("say", 1, "open", number = 1).put("text", "Par").toString())
        actions.hear(event("applause", 2, "open").toString()); actions.hear(event("say", 2, "sung").put("text", "La").toString())
        assertEquals("Paris", shown.text)
        turn.stop()
        says(1, "open", "Paris."); step(5, "started", "Wetter")
        assertEquals("Paris" to listOf<String?>(null), shown.text to words)
    }
}
