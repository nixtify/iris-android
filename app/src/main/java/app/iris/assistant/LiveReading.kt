package app.iris.assistant

import android.os.SystemClock
import app.iris.agent.AgentText
import app.iris.agent.PlainText
import app.iris.log.IrisLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Reads what the model says to one line of the user's while the model writes it, sentence by sentence: what it says on the way, then the
 * answer. Only a sentence that stands is spoken, and what was spoken stays in the chat, also of a text that broke off.
 *
 * Only the sentence being said and the next one are with the speech engine, which has no way to take back a single one. The rest waits
 * here, and goes when the answer is there or a failure makes it pointless. When the user speaks into the work, she falls silent ([hush])
 * and goes on with what she says after that ([goOn]). Everything but the engine's callbacks happens on the main thread.
 */
class LiveReading(
    /** The voice, once it is this answer's turn; null: nobody reads it. */
    private val takeTheVoice: suspend () -> VoiceOutput.Reading?,
    /** The voice once more, after it was given up. */
    private val takeItAgain: () -> VoiceOutput.Reading,
    private val written: AgentText, abbreviations: Set<String>,
) {
    /** What the model said in one bubble. [id]: its text, or the first of those that share it. */
    data class Bubble(val id: Int, val text: String)
    /** What the chat shows: [said] stands above, a bubble each, [now] is what the model writes at the moment. */
    data class Shown(val said: List<Bubble>, val now: AgentText.State)

    private var reading: VoiceOutput.Reading? = null
    private val sentences = Sentences(abbreviations)
    private val shownNow = MutableStateFlow(Shown(emptyList(), written.state.value))
    val shown: StateFlow<Shown> = shownNow

    /** One of the model's texts, with what the voice got of it. */
    private class Part(val id: Int, /** The user did not want to hear it to its end. */ var silent: Boolean) { val spoken = mutableListOf<Pair<Sentence, VoiceOutput.Utterance>>(); var complete = false }
    private val parts = mutableListOf<Part>()

    private class Waiting(val sentence: Sentence, val language: String?, /** Null for a line that is not in the chat. */ val part: Part?)
    private val waiting = ArrayDeque<Waiting>()
    private val withTheVoice = mutableListOf<VoiceOutput.Utterance>()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val finished = CompletableDeferred<Unit>()
    private val complete: Boolean get() = finished.isCompleted

    private var firstTextAt = 0L
    @Volatile private var firstSound = false
    private var hushed = false
    /** The voice was taken once more and is not known to be ready. */
    private var takenAgain = false

    /** Follows the text and reads it, until the answer is there ([end]) and read to its end. Without a voice only the text goes on. */
    suspend fun run() = coroutineScope {
        val watching = launch { written.state.collect { if (!complete) take(it) } }
        try {
            takeTheVoice()?.let { voice ->
                if (reading == null) reading = voice
                if (voice.ready()) for (signal in wake) {
                    if (takenAgain) { takenAgain = false; if (reading?.ready() != true) break }
                    withTheVoice.removeAll { it.ended }
                    while (!hushed && withTheVoice.size < AHEAD) if (!sayNext()) break
                    if (!hushed && reading?.current != true || complete && waiting.isEmpty() && withTheVoice.isEmpty()) break
                } else IrisLog.w("Voice", "no speech engine")
            }
        } catch (e: CancellationException) { reading?.stop(); throw e }
        finished.await()
        watching.cancel()
    }

    /** The user says something: nothing of what Iris said up to now is read any further, and nothing new until [goOn]. */
    fun hush() {
        if (!complete) take(written.state.value)
        hushed = true
        parts.forEach { it.silent = true }
        waiting.clear()
        reading?.stop()
        wake.trySend(Unit)
    }

    /** What Iris says from now on is read again. */
    fun goOn() {
        if (!hushed) return
        hushed = false
        if (complete) return
        reading = takeItAgain(); takenAgain = true
        wake.trySend(Unit)
    }

    private fun take(state: AgentText.State) {
        if (state.begun) textIsThere()
        val open = parts.lastOrNull()?.takeIf { !it.complete }
        // what broke off is not read any further
        if (open != null && (open.id != state.id || state.text.isEmpty()) && state.interims.none { it.id == open.id }) {
            open.complete = true
            sentences.startOver(unsaid = takeBack { it.part === open })
        }
        state.interims.forEach { follow(it.id, it.text, complete = true) }
        if (state.text.isNotEmpty()) follow(state.id, state.text, complete = false)
        shownNow.value = Shown(said(state), state)
    }

    private fun textIsThere() { if (firstTextAt == 0L) firstTextAt = SystemClock.elapsedRealtime() }

    /** Queues what is new of the text [id]. The core only ever adds to a text; the next one has another id. */
    private fun follow(id: Int, text: String, complete: Boolean) {
        val part = parts.lastOrNull { it.id == id } ?: Part(id, hushed).also { parts += it; sentences.startOver() }
        if (part.complete) return
        part.complete = complete
        say(sentences.next(text, complete), null, part)
    }

    private fun say(new: List<Sentence>, language: String?, part: Part) {
        if (!part.silent) new.filter { it.text.isNotBlank() }.mapTo(waiting) { Waiting(it, language, part) }
        wake.trySend(Unit)
    }

    /** Drops what waits and is no longer to be said; returns how much that was. */
    private fun takeBack(which: (Waiting) -> Boolean): Int = waiting.count(which).also { waiting.removeAll(which) }

    /** False when nothing waits. */
    private fun sayNext(): Boolean {
        val next = waiting.removeFirstOrNull() ?: return false
        val utterance = reading?.say(next.sentence.text, next.language, next.sentence.listed) { if (it.started && next.part != null) heard(); wake.trySend(Unit) } ?: return true
        withTheVoice += utterance
        next.part?.spoken?.add(next.sentence to utterance)
        return true
    }

    private fun heard() {
        if (firstSound) return
        firstSound = true
        IrisLog.d("Voice", "first sound ${SystemClock.elapsedRealtime() - firstTextAt} ms after the first text, answer complete=$complete")
    }

    /** A short line said while something begins, behind what is already being said. */
    fun announce(line: String) { if (hushed) return; waiting += Waiting(Sentence(line, ""), null, null); wake.trySend(Unit) }

    /**
     * The answer is there: [text] is what is read of it. As far as that goes on from what the model was writing, only the rest is said;
     * anything else (a question before an action, a failure, the phone's answer) follows what is being said. What was said on the way and
     * still waits is dropped, unless nothing follows. Returns what stays above [display].
     */
    fun end(text: String, display: String, language: String?): List<Bubble> {
        val last = written.state.value
        if (last != shownNow.value.now) take(last)
        textIsThere()
        val current = parts.lastOrNull()?.takeIf { last.text.isNotEmpty() }
        val unsaid = if (current != null || text.isBlank()) 0 else takeBack { it.part != null && it.part === parts.lastOrNull() }
        takeBack { it.part == null || it.part !== current && text.isNotBlank() }
        // before anything is added: the voice may take it at once
        val stays = said(last, alsoNow = current != null && !display.startsWith(spoken(current)))
        val plain = PlainText.of(last.text)
        when {
            // An answer that came in one piece is said in one piece.
            parts.isEmpty() -> say(listOf(Sentence(text, "")), language, Part(0, hushed))
            current != null && text.startsWith(plain) -> say(sentences.next(last.text, complete = true) + Sentence(text.substring(plain.length).trim(), text), language, current)
            else -> {
                sentences.startOver(unsaid + takeBack { current != null && it.part === current })
                say(sentences.next(text, complete = true), language, Part(0, hushed))
            }
        }
        finished.complete(Unit)
        wake.trySend(Unit)
        return stays
    }

    /** What stays of an answer that will not be finished: what was said on the way, and what was heard, at least in part, of the rest. */
    fun heardSoFar(): List<Bubble> { take(written.state.value); return said(shownNow.value.now, alsoNow = true) { it.started } }

    /** What stands above the text that is being written, a bubble each; [alsoNow]: with what the voice got of that text. */
    private fun said(state: AgentText.State, alsoNow: Boolean = false, which: (VoiceOutput.Utterance) -> Boolean = { true }): List<Bubble> {
        val interims = state.interims.associateBy { it.id }
        val bubbles = mutableListOf<Bubble>()
        for (part in parts) {
            val interim = interims[part.id]
            val text = when {
                interim != null -> PlainText.of(interim.text)
                part.id == state.id && state.text.isNotEmpty() && !alsoNow -> ""
                else -> spoken(part, which)
            }
            if (interim?.joins == true && bubbles.isNotEmpty()) bubbles += bubbles.removeAt(bubbles.lastIndex).let { it.copy(text = "${it.text} $text") } else if (text.isNotEmpty()) bubbles += Bubble(part.id, text)
        }
        return bubbles
    }

    private fun spoken(part: Part, which: (VoiceOutput.Utterance) -> Boolean = { true }): String = part.spoken.lastOrNull { which(it.second) }?.first?.until.orEmpty()

    private companion object {
        /** The sentence being said and the one after it, so that there is no gap between them. */
        const val AHEAD = 2
    }
}
