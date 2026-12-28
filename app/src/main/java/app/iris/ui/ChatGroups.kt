package app.iris.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.home.TalkStart

/** The measures of the conversation (docs/DESIGN.md, section 4), the same in the chat and in the assistant window. */
object ChatMeasures {
    /** Between what one side says in a row, and between a bubble and the cards below it. */
    val WithinGroup = 4.dp
    val BetweenGroups = 16.dp
    /** What a bubble leaves free on the other side. Cards need that room on a narrow phone and take it. */
    val FreeBesideBubble = 48.dp
    /** Bubbles and cards get no wider, so that a line of text stays readable in a wide window. */
    val MaxWidth = 560.dp
    val OuterCorner = 24.dp
    val InnerCorner = 6.dp
}

/** How a line of the conversation joins the ones above it. */
data class LineInGroup(
    /** The room above the line. */
    val gapAbove: Dp = 0.dp,
    /** A bubble of the same group stands above: the line's first bubble goes on from it instead of opening the group. */
    val continuesBubbles: Boolean = false,
    /** A talk begins here, and the divider that says so stands above the line, below [gapAbove]. */
    val opens: TalkStart? = null,
)

/** Whether the line has a text of its own to show; a notice is one too. */
val Line.written: Boolean get() = text.isNotBlank() || taken != null || rebuilt != null
/** Whether the ring stands in the line. */
val Line.atWork: Boolean get() = working && !written
/** Whether somebody says something in the line. A notice is not said by anybody. */
val Line.speaks: Boolean get() = said.isNotEmpty() || (written && !notice)

private val Line.isEmpty: Boolean get() = !written && !atWork && said.isEmpty() && card == null && moreCards.isEmpty() && remedy == null && unanswered == null

/** What [groupLines] says about the line at [index], without a look at more than its group. A long talk has thousands of them. */
fun groupAt(lines: List<Line>, index: Int): LineInGroup {
    val line = lines[index]
    var from = index
    while (from > 0) if (!lines[--from].isEmpty && !sameSide(lines[from], line)) break
    return groupLines(lines.subList(from, index + 1)).last()
}

/** Which topic goes on is said by nobody and belongs to neither side. */
private fun sameSide(one: Line, other: Line) = (one.speaker == Speaker.USER) == (other.speaker == Speaker.USER) && one.taken == null && other.taken == null

/**
 * Puts the [lines], oldest first, into groups: what one side says or shows in a row belongs together. Everything within one line is of
 * one side, so a group is decided where a line begins. A talk that begins ends the group; the one of now says so only when something
 * stands [above] it.
 */
fun groupLines(lines: List<Line>, above: List<Line> = emptyList()): List<LineInGroup> {
    var last = above.lastOrNull { !it.isEmpty }
    // the last group of what stands above, which may go on
    var bubbles = last?.let { end -> above.asReversed().asSequence().filter { !it.isEmpty }.takeWhile { sameSide(it, end) }.any { it.speaks } } == true
    return lines.map { line ->
        val opens = line.opens.takeIf { last != null || line.past }
        if (line.isEmpty && opens == null) return@map LineInGroup()
        val sameSide = last?.let { opens == null && sameSide(it, line) }
        if (sameSide != true) bubbles = false
        val gap = when (sameSide) { null -> 0.dp; true -> ChatMeasures.WithinGroup; false -> ChatMeasures.BetweenGroups }
        LineInGroup(gap, continuesBubbles = bubbles, opens).also { last = line; bubbles = bubbles || line.speaks }
    }
}
