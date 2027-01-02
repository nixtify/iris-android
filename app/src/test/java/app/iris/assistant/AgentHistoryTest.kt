package app.iris.assistant

import android.app.Application
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentHistoryTest {
    private var now = 1_000_000L
    private val history = AgentHistory { now }
    private fun JSONArray.texts() = List(length()) { getJSONObject(it).run { getString("role") + ": " + getString("content") } }

    @Test fun theLastTurnsComeOldestFirst() {
        history.forModel("a")
        for (i in 1..AgentHistory.MAX_MESSAGES / 2 + 2) history.add(listOf("Frage $i"), "Antwort $i", emptySet())
        val told = history.forModel("a").texts()
        assertEquals(AgentHistory.MAX_MESSAGES, told.size)
        assertEquals(listOf("user: Frage 3", "assistant: Antwort 3"), told.take(2))
    }

    /** What was said while Iris worked stands between the request and the answer, and counts among the twelve. */
    @Test fun whatWasSaidIntoTheWorkStandsBeforeTheAnswer() {
        history.forModel("a")
        for (i in 1..5) history.add(listOf("Frage $i"), "Antwort $i", emptySet())
        history.add(listOf("Trag Mittwoch ein", "Nein, lieber Donnerstag", " "), "Donnerstag steht.", emptySet())
        val told = history.forModel("a").texts()
        assertEquals(listOf("user: Trag Mittwoch ein", "user: Nein, lieber Donnerstag", "assistant: Donnerstag steht."), told.takeLast(3))
        assertEquals("a turn goes as a whole", listOf("user: Frage 2", 11), listOf(told.first(), told.size))
    }

    @Test fun halfAnHourOfQuietEndsTheConversation() {
        history.forModel("a"); history.add(listOf("Wie geht es dir?"), "Gut.", setOf("untis"))
        now += AgentHistory.QUIET_MS
        assertEquals(2, history.forModel("a").length())
        assertEquals(setOf("untis"), history.holds())
        now += 1
        assertEquals(0, history.forModel("a").length())
        assertTrue(history.holds().isEmpty())
    }

    /** "Undo" goes back as far as the conversation, whoever answered in it. */
    @Test fun theConversationBeginsWithTheFirstLineAfterHalfAnHourOfQuiet() {
        now = 10_000_000; history.line(); assertEquals(10_000_000, history.beganAt)
        now += AgentHistory.QUIET_MS; history.line(); assertEquals("still the same", 10_000_000, history.beganAt)
        now += AgentHistory.QUIET_MS; history.add(listOf("Wie geht es dir?"), "Gut.", emptySet())
        now += AgentHistory.QUIET_MS; history.line(); assertEquals("an answer that took long is no quiet", 10_000_000, history.beganAt)
        now += AgentHistory.QUIET_MS + 1; history.line(); assertEquals(now, history.beganAt)
    }

    /** What was said to one provider is not handed to another one the user switches to. */
    @Test fun anotherModelStartsWithNothing() {
        history.forModel("a"); history.add(listOf("Wie geht es dir?"), "Gut.", emptySet())
        assertEquals(0, history.forModel("b").length())
        assertEquals(0, history.forModel("a").length())
    }

    /** The core takes a missing `informed` for a yes; one answer's never stands for another's. */
    @Test fun eachAnswerKeepsWhatTheCoreSaidOfIt() {
        history.forModel("a")
        history.add(listOf("Wer hat geschrieben?"), "Samira.", emptySet(), informed = true)
        history.add(listOf("Danke"), "Gern.", emptySet(), informed = false)
        history.add(listOf("Wie spät ist es?"), "Es ist acht.", emptySet())
        val told = history.forModel("a").let { all -> List(all.length()) { all.getJSONObject(it) } }
        assertEquals(listOf(true, false, null), told.filter { it.getString("role") == "assistant" }.map { it.opt("informed") })
        assertTrue(told.filter { it.getString("role") == "user" }.none { it.has("informed") })
    }
}
