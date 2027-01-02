package app.iris.ui.chat

import app.iris.agent.AgentText
import app.iris.assistant.LiveReading
import app.iris.assistant.Reply
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker

/**
 * What Iris says to one request, as lines of the conversation [all]. It is one line until the user speaks into the work: what she said by
 * then stays above that, and she goes on in a line of her own below it (docs/DESIGN.md, section 4).
 */
internal class TurnLines(private val all: MutableList<Line>, private val nextId: () -> Long) {
    /** [until]: the last of the model's texts that stands in [line]. */
    private class Part(val line: Line, var until: Int = Int.MAX_VALUE)
    private val parts = mutableListOf(Part(working()))
    /** The user's line that was put above [current] last, and whether that began a new part. */
    private var spoken: Line? = null
    private var divided = false
    private var textId = 0

    /** Where the work is shown and the answer will be. */
    val current: Line get() = parts.last().line

    private fun working() = Line(nextId(), Speaker.IRIS, "", fresh = true).also { it.working = true }

    /** The line comes last. */
    fun begin() { all += current }

    /** The line comes below what was there when it was made, but also below [other], where Iris still answers something else. */
    fun appear(other: Line?) {
        if (current in all) return
        val above = if (spoken != null) all.lastIndex else maxOf(all.indexOfLast { it.id < current.id }, other?.let(all::indexOf) ?: -1)
        all.add(above + 1, current)
    }

    /** The user said [words], a line of the conversation, while Iris was at [written]: the work goes on below. */
    fun interrupted(written: AgentText, words: Line) {
        if (spoken === words) return
        spoken = words
        val state = written.state.value
        val above = written.interrupted()
        val part = parts.last(); val line = part.line; val before = parts.getOrNull(parts.lastIndex - 1)?.until ?: 0
        divided = line.card != null || line.said.isNotEmpty() || state.interims.any { it.id > before } || state.text.isNotEmpty() && state.id > before
        if (divided) {
            part.until = above
            line.working = false
            all += working().also { it.status = line.status; parts += Part(it) }
        } else if (all.remove(line)) all += line
    }

    /** Nobody took the [words] in, so they get an answer of their own: they stand below this one, and so does what was said after them. */
    fun notTaken(words: Line) {
        if (spoken === words) spoken = null
        val at = all.indexOf(words); val was = all.indexOf(current)
        if (at < 0 || was < at) return
        val below = all.removeAt(was)
        all.add(at, below)
        // what was divided by these words is one again
        if (divided && parts.size > 1 && all.getOrNull(at - 1) === parts[parts.lastIndex - 1].line) {
            parts.removeAt(parts.lastIndex)
            all.remove(below)
            parts.last().until = Int.MAX_VALUE
            current.working = true; current.status = below.status
        }
        divided = false
    }

    /** The answer asks something, and [words] came too late for it: they are kept, to be sent again with a tap. */
    fun missed(words: String) {
        all += Line(nextId(), Speaker.IRIS, "", fresh = true).also { it.unanswered = words }
    }

    /** Shows what the model has written so far. True when that is another text than before. */
    fun grow(shown: LiveReading.Shown): Boolean {
        eachWithItsOwn(shown.said) { part, before, said ->
            part.line.grow(if (part === parts.last() || shown.now.id in before + 1..part.until) shown.now.takeIf { it.id > before } ?: NOTHING else NOTHING, said)
        }
        return (shown.now.id != textId).also { textId = shown.now.id }
    }

    /**
     * The [reply] is there. [said]: what stays above it of what Iris said before. [now]: the model's text as it stands, if it wrote one.
     * [sendAgain]: the user's words, when they got no answer.
     */
    fun finish(reply: Reply, said: List<LiveReading.Bubble>, now: AgentText.State?, sendAgain: String?) {
        val cards = listOfNotNull(reply.card) + reply.moreCards
        eachWithItsOwn(said) { part, _, own ->
            // a card that was shown early comes with the answer
            if (part !== parts.last()) { part.line.leaveOff(own, part.line.card?.takeIf { it !in cards }); if (part.line.isBlank) all.remove(part.line) }
            else finishLast(reply, own, now, sendAgain)
        }
    }

    private fun finishLast(reply: Reply, said: List<String>, now: AgentText.State?, sendAgain: String?) {
        val line = current
        // Why the phone answers stands above its answer, below what was heard of the model's.
        val heard = said.takeIf { reply.notice != null && it.isNotEmpty() }?.let { above -> Line(nextId(), Speaker.IRIS, "").also { it.breakOff(above) } }
        val notice = reply.notice?.let { Line(nextId(), Speaker.IRIS, it, fresh = true, notice = true) }
        all.addAll(all.indexOf(line).coerceAtLeast(0), listOfNotNull(heard, notice))
        val kept = if (heard == null) said else emptyList()
        // The working line itself becomes the reply: nothing is removed and added, so nothing can be left behind.
        val at = all.indexOf(line)
        var stays = true
        if (reply.text.isNotBlank() || reply.card != null) {
            if (now != null) line.grow(now, kept)
            line.finish(reply, kept, sendAgain)
        } else if (kept.isEmpty()) stays = !all.remove(line) else line.breakOff(kept)
        // what became of a draft stands below the answer, or in its place when there is none
        reply.rebuilt?.let { all.add(if (at < 0) all.size else if (stays) at + 1 else at, rebuilt(nextId(), it)) }
    }

    /**
     * There will be no answer, and what was written of it goes: the model does not know it either. The sentences the user has [heard] stay,
     * and so does a card already on screen, which says what was done (the app that was opened).
     */
    fun giveUp(heard: List<LiveReading.Bubble>) = eachWithItsOwn(heard) { part, _, own -> part.line.breakOff(own); if (part.line.isBlank) all.remove(part.line) }

    /** There is nothing to say. */
    fun remove() { parts.forEach { all.remove(it.line) } }

    private val Line.isBlank: Boolean get() = said.isEmpty() && card == null

    private inline fun eachWithItsOwn(said: List<LiveReading.Bubble>, act: (Part, before: Int, List<String>) -> Unit) {
        var before = 0
        for (part in parts.toList()) {
            val last = part === parts.last()
            act(part, before, said.filter { it.id > before && (last || it.id <= part.until) }.map { it.text })
            before = part.until
        }
    }

    companion object {
        private val NOTHING = AgentText.State()

        /** The line that says what became of a draft. */
        fun rebuilt(id: Long, rebuilt: app.iris.draft.RebuildNotice) = Line(id, Speaker.IRIS, "", fresh = true, notice = true).also { it.rebuilt = rebuilt }
    }
}
