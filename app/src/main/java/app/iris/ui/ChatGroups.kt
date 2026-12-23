package app.iris.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker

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
)

/** Whether the line has a text of its own to show; a notice is one too. */
val Line.written: Boolean get() = text.isNotBlank()
/** Whether the ring stands in the line. */
val Line.atWork: Boolean get() = working && (!written || busy)
/** Whether somebody says something in the line. A notice is not said by anybody. */
val Line.speaks: Boolean get() = said.isNotEmpty() || (written && !notice)

private val Line.isEmpty: Boolean get() = !written && !atWork && said.isEmpty() && card == null && moreCards.isEmpty() && remedy == null && unanswered == null

/**
 * Puts the [lines], oldest first, into groups: what one side says or shows in a row belongs together. Everything within one line is of
 * one side, so a group is decided where a line begins. The app's own words stand on Iris's side.
 */
fun groupLines(lines: List<Line>): List<LineInGroup> {
    var above: Line? = null
    var bubbles = false
    return lines.map { line ->
        if (line.isEmpty) return@map LineInGroup()
        val sameSide = above?.let { (it.speaker == Speaker.USER) == (line.speaker == Speaker.USER) }
        if (sameSide != true) bubbles = false
        val gap = when (sameSide) { null -> 0.dp; true -> ChatMeasures.WithinGroup; false -> ChatMeasures.BetweenGroups }
        LineInGroup(gap, continuesBubbles = bubbles).also { above = line; bubbles = bubbles || line.speaks }
    }
}
