package app.iris.ui.chat

import app.iris.agent.AgentText
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where Iris's lines and the user's stand when words were not taken into the work: below what she is at, in the order they were said. */
class TurnLinesTest {
    private var id = 0L
    private val all = mutableListOf<Line>()
    private fun user(text: String) = Line(id++, Speaker.USER, text).also { all += it }
    private fun order() = all.map { it.text.ifEmpty { "…" } }

    @Test fun twoSentencesThatWereNotTakenStandBelowTheAnswer() {
        user("Anfrage")
        val lines = TurnLines(all) { id++ }.also { it.begin() }
        val written = AgentText()
        val b = user("B"); lines.interrupted(written, b)
        val c = user("C"); lines.interrupted(written, c)
        lines.notTaken(b)
        lines.notTaken(c)
        assertEquals(listOf("Anfrage", "…", "B", "C"), order())
    }
}
