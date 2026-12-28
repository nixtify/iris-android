package app.iris.voice.conversation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The rules of a conversation without hands: it is started once, then Iris listens again after every answer, unless the microphone is muted
 * or the conversation is held because something else speaks.
 * It ends with its button, with a farewell said on its own, after [QUIET_MS] without a word, or when the recogniser fails [MAX_FAILURES]
 * times in a row. Nothing of Android is here, so that the rules are tested as they are.
 */
class Conversation(farewells: () -> Collection<String>, private val now: () -> Long) {
    private val farewells by lazy { farewells().map(::plain).toSet() }
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on.asStateFlow()
    val isOn: Boolean get() = _on.value
    private val _muted = MutableStateFlow(false)
    /** The conversation goes on, but the microphone stays closed until it is unmuted. */
    val muted: StateFlow<Boolean> = _muted.asStateFlow()
    val isMuted: Boolean get() = _muted.value
    private val _held = MutableStateFlow(false)
    /** A call, an alarm or another voice is heard: Iris does not listen until it is over. */
    val held: StateFlow<Boolean> = _held.asStateFlow()
    val isHeld: Boolean get() = _held.value

    /** Counts up with every start and end, so that what belongs to an earlier conversation changes nothing in this one. */
    private var number = 0
    private var ticks = 0
    /** A confirmed action is being carried out and its answer not yet said: the microphone stays closed. */
    val isTicking: Boolean get() = ticks > 0

    /** A tick of this conversation begins; the returned call says that its answer is over. */
    fun tick(): () -> Unit {
        if (!isOn) return {}
        val here = number
        ticks++
        var over = false
        return { if (!over && here == number) ticks--; over = true }
    }

    private var quietSince = 0L
    private var failures = 0
    /** The answer that is being given is the last one. */
    private var closing = false

    fun start() { number++; ticks = 0; quietSince = now(); failures = 0; closing = false; _muted.value = false; _held.value = false; _on.value = true }
    fun end() { number++; ticks = 0; _on.value = false; _muted.value = false; _held.value = false }

    fun mute() { if (isOn) { _muted.value = true; _held.value = false } }

    fun hold() { if (isOn && !isMuted) _held.value = true }

    /** What held the conversation is over, or the user wants to speak anyway: the time it took does not count as quiet. */
    fun release() {
        if (!isHeld) return
        quietSince = now()
        failures = 0
        _held.value = false
    }

    /** The microphone is open again: what was quiet while it was closed does not count. */
    fun unmute() {
        if (!isMuted) return
        quietSince = now()
        failures = 0
        _muted.value = false
    }

    /** [words] were understood. A farewell still gets its answer, then the conversation is over. */
    fun heard(words: String) { failures = 0; closing = plain(words) in farewells }

    /** Something else wants the speaker: the conversation is over after the answer that is being given. */
    fun closeAfterAnswer() { closing = true }

    /** The answer is there and said. Whether to listen again. */
    fun answered(): Boolean {
        if (closing) end()
        quietSince = now()
        return isOn && !isMuted && !isHeld
    }

    /** A listening of [lasted] milliseconds ended without words. Whether to listen again. */
    fun silence(lasted: Long): Boolean {
        // a recogniser that gives up at once, over and over, is broken and not a quiet room
        if (lasted < TOO_SHORT_MS) return failed()
        failures = 0
        if (now() - quietSince >= QUIET_MS) end()
        return isOn
    }

    /** The recogniser failed. Whether to try again. */
    fun failed(): Boolean {
        if (++failures >= MAX_FAILURES) end()
        return isOn
    }

    companion object {
        const val QUIET_MS = 10 * 60_000L
        const val TOO_SHORT_MS = 1_000L
        const val MAX_FAILURES = 3
        /** The pause before the next try after a listening without words. */
        const val RESTART_MS = 300L

        /** How words are compared: no capitals, no punctuation, "war's" like "wars". */
        private fun plain(text: String) = text.lowercase().replace(Regex("['’]"), "").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.joinToString(" ")
    }
}
