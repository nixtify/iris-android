package com.anisync.android.presentation.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where a talk begins: when, and what it is about. [topic]: which one can go on from here, if it belongs to any. */
data class TalkStart(val at: java.time.Instant, val title: String, val topic: String? = null)

/** What a notice says that is not why the phone answers: the topic Iris has taken up. [title]: null when it has none. */
data class TopicTaken(val title: String?)

/** One line of the conversation. [fresh] is true only until its entrance animation has played. */
class Line(
    val id: Long, val speaker: Speaker, text: String, var fresh: Boolean = false,
    /** A result card shown under the bubble (song, shows, weather, opened app). */
    card: app.iris.assistant.ChatCard? = null,
    /** Not an answer but why the next line comes from the phone: small, without a bubble. */
    val notice: Boolean = false,
    /** When it was said; for an answer, when it was asked for. Only a screen reader names it. */
    val at: java.time.Instant = java.time.Instant.now(),
    past: Boolean = false,
) {
    /** From an earlier talk: its cards show how things were then, and nothing on them can be tapped. */
    var past by mutableStateOf(past)
    /** The line is the first of this talk. */
    var opens by mutableStateOf<TalkStart?>(null)
    var text by mutableStateOf(text)
    /** A [notice] of its own kind, whose words are made from this; [text] is then empty. */
    var taken by mutableStateOf<TopicTaken?>(null)
    /** Takes back what the notice says, as long as that is possible. */
    var takeBack by mutableStateOf<(() -> Unit)?>(null)
    var card by mutableStateOf(card)
    /** Further cards of an answer about several things. */
    var moreCards by mutableStateOf<List<app.iris.assistant.ChatCard>>(emptyList())
    /** True while the answer is being made; the line then shows what is happening and becomes the reply itself. */
    var working by mutableStateOf(false)
    var status by mutableStateOf<String?>(null)
    /** Where the user can fix what kept the model from answering. */
    var remedy by mutableStateOf<app.iris.assistant.Remedy?>(null)
    /** The user's words that got no answer, to be sent again with a tap; only the newest line offers it. */
    var unanswered by mutableStateOf<String?>(null)
    /** The answer has been growing in [text] since the model began to write it: it does not type itself in once more. */
    var streamed by mutableStateOf(false)
        private set
    /** While [working] with some [text] there: something is being done again (an action, the next request), shown below the text. */
    var busy by mutableStateOf(true)
        private set

    /** Earlier texts of this answer, as far as they were read aloud: what was heard stays, each in a bubble of its own above [text]. */
    var said by mutableStateOf<List<String>>(emptyList())
        private set

    /** Which of the model's texts it shows, counted from 1; 0 before the first. */
    var part = 0
        private set

    /** Shows what the model has written up to now, below what was [said] of its earlier texts. */
    fun grow(written: app.iris.agent.AgentText.State, said: List<String>) {
        streamed = true
        part = written.part
        this.said = said
        text = app.iris.agent.PlainText.soFar(written.text)
        busy = written.working
    }

    /** The line becomes the answer, below what was [said] of texts it replaces. [sendAgain]: the user's words, when they got none. */
    fun finish(reply: app.iris.assistant.Reply, said: List<String>, sendAgain: String?) {
        status = null; working = false
        this.said = said
        text = shownOf(reply)
        card = reply.card; moreCards = reply.moreCards
        remedy = reply.remedy; unanswered = sendAgain
    }

    /** There will be no answer; only what was heard of it is left, and a card already on screen. */
    fun breakOff(said: List<String>) { status = null; working = false; text = ""; remedy = null; unanswered = null; this.said = said }

    companion object {
        /** What the bubble shows of [reply]. */
        fun shownOf(reply: app.iris.assistant.Reply): String = if (reply.quiet) "" else reply.text
    }
}
