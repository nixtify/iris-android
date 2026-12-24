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
 * Reads one answer aloud while the model writes it, sentence by sentence. Two rules hold: only a sentence that stands is spoken, and what
 * was spoken stays in the chat. So the texts that later ones replaced live on in [Shown.said] as far as they were given to the voice.
 *
 * Only the sentence being said and the next one are with the speech engine, which has no way to take back a single one. The rest waits
 * here, and goes when a new text or a failure makes it pointless. Everything but the engine's callbacks happens on the main thread.
 */
class LiveReading(/** The voice, once it is this answer's turn; null: nobody reads it. */ private val takeTheVoice: suspend () -> VoiceOutput.Reading?, private val written: AgentText, abbreviations: Set<String>) {
    /** What the chat shows: [said] are the spoken parts of earlier texts, [now] is what the model writes at the moment. */
    data class Shown(val said: List<String>, val now: AgentText.State)

    private var reading: VoiceOutput.Reading? = null
    private val sentences = Sentences(abbreviations)
    private val shownNow = MutableStateFlow(Shown(emptyList(), written.state.value))
    val shown: StateFlow<Shown> = shownNow

    /** One of the model's texts, with what the voice got of it. */
    private class Part { val spoken = mutableListOf<Pair<Sentence, VoiceOutput.Utterance>>() }
    private val parts = mutableListOf(Part())

    private class Waiting(val sentence: Sentence, val language: String?, /** Null for a line that is not in the chat. */ val part: Part?)
    private val waiting = ArrayDeque<Waiting>()
    private val withTheVoice = mutableListOf<VoiceOutput.Utterance>()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val finished = CompletableDeferred<Unit>()
    private val complete: Boolean get() = finished.isCompleted

    private var firstTextAt = 0L
    @Volatile private var firstSound = false

    /** Follows the text and reads it, until the answer is there ([end]) and read to its end. Without a voice only the text goes on. */
    suspend fun run() = coroutineScope {
        val watching = launch { written.state.collect { if (!complete) take(it) } }
        try {
            takeTheVoice()?.let { voice ->
                reading = voice
                if (voice.ready()) for (signal in wake) {
                    withTheVoice.removeAll { it.ended }
                    while (withTheVoice.size < AHEAD) if (!sayNext()) break
                    if (!voice.current || complete && waiting.isEmpty() && withTheVoice.isEmpty()) break
                } else IrisLog.w("Voice", "no speech engine")
            }
        } catch (e: CancellationException) { reading?.stop(); throw e }
        finished.await()
        watching.cancel()
    }

    private fun take(state: AgentText.State, last: Boolean = false) {
        val before = shownNow.value.now
        if (state.part > 0) textIsThere()
        if (!state.continues(before)) {
            if (!last && mayRepeat(state.text)) { shownNow.value = shownNow.value.copy(now = before.copy(working = state.working)); return }
            replaced(state.text)
        }
        shownNow.value = Shown(said(), state)
        say(sentences.next(state.text), null)
    }

    private fun textIsThere() { if (firstTextAt == 0L) firstTextAt = SystemClock.elapsedRealtime() }

    /**
     * Whether [text], a new one, is so far only the beginning of what was spoken. Then it is open whether it says that again and goes on
     * from there, or is another text: until that shows, the chat keeps what it has, so that no sentence stands there twice.
     */
    private fun mayRepeat(text: String): Boolean {
        val spoken = spoken(parts.last()) { true }; val soFar = PlainText.soFar(text)
        return soFar.length < spoken.length && spoken.startsWith(soFar)
    }

    /** Another text takes the place of the current one: what was not spoken of that is dropped, the rest becomes a line of its own. */
    private fun replaced(by: String) {
        val unsaid = waiting.count { it.part != null }
        waiting.removeAll { it.part != null }
        val spoken = spoken(parts.last()) { true }
        if (spoken.isNotEmpty() && !PlainText.soFar(by).startsWith(spoken)) parts += Part()
        sentences.startOver(unsaid)
    }

    private fun say(new: List<Sentence>, language: String?) {
        new.filter { it.text.isNotBlank() }.mapTo(waiting) { Waiting(it, language, parts.last()) }
        wake.trySend(Unit)
    }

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
    fun announce(line: String) { waiting += Waiting(Sentence(line, ""), null, null); wake.trySend(Unit) }

    /**
     * The answer is there: [text] is what is read of it. As far as that goes on from what the model wrote, only the rest is said; anything
     * else (a question before an action, a failure, the phone's answer) follows what is being said, and what still waited is dropped.
     * Returns the spoken lines that stay above [display].
     */
    fun end(text: String, display: String, language: String?): List<String> {
        val last = written.state.value
        if (last != shownNow.value.now) take(last, last = true)
        textIsThere()
        waiting.removeAll { it.part == null }
        // before anything is added: the voice may take it at once
        val spoken = spoken(parts.last()) { true }
        val stays = said(if (display.startsWith(spoken)) parts.dropLast(1) else parts)
        val plain = PlainText.of(last.text)
        // A text that broke off within a sentence is not the beginning of [text], even when the letters happen to fit.
        val brokeOff = plain.lastOrNull()?.isLetterOrDigit() == true && text.startsWith(plain) && text.drop(plain.length).let { it.isNotEmpty() && it[0] != '\n' }
        when {
            // An answer that came in one piece is said in one piece.
            !written.begun -> say(listOf(Sentence(text, "")), language)
            text.startsWith(plain) && !brokeOff -> say(sentences.next(last.text, complete = true) + Sentence(text.substring(plain.length).trim(), text), language)
            else -> {
                sentences.startOver(unsaid = waiting.size)
                waiting.clear()
                say(sentences.next(text, complete = true), language)
            }
        }
        finished.complete(Unit)
        wake.trySend(Unit)
        return stays
    }

    /** What was heard, at least in part, of an answer that will not be finished. */
    fun heardSoFar(): List<String> = said(parts) { it.started }

    private fun said(of: List<Part> = parts.dropLast(1), which: (VoiceOutput.Utterance) -> Boolean = { true }): List<String> =
        of.map { spoken(it, which) }.filter { it.isNotEmpty() }

    private fun spoken(part: Part, which: (VoiceOutput.Utterance) -> Boolean): String = part.spoken.lastOrNull { which(it.second) }?.first?.until.orEmpty()

    private companion object {
        /** The sentence being said and the one after it, so that there is no gap between them. */
        const val AHEAD = 2
    }
}
