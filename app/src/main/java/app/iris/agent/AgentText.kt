package app.iris.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * The model's answer to one line of the user's while the model writes it. Every line has its own, so what a cancelled turn still
 * delivers cannot reach the next answer. Only the newest state is kept: writing never waits for the screen, which takes what is there
 * when it draws. The text goes nowhere else, neither into the log nor into the conversation the model gets.
 */
class AgentText {
    /**
     * [text] is all of the current part so far, as the model wrote it. The model starts a new [part] when it writes on after an action;
     * the new part replaces the old one. [working]: something is being done since the last piece (a request, an action), and [text]
     * stays only until the next part begins.
     */
    data class State(val text: String = "", val part: Int = 0, val working: Boolean = true) {
        /** Whether this only adds to [before]; otherwise it replaces what [before] said. */
        fun continues(before: State): Boolean = part == before.part && text.startsWith(before.text)
    }

    private val now = MutableStateFlow(State())
    val state: StateFlow<State> = now

    /** The model wrote something for this line, whether or not it is still shown. */
    val begun: Boolean get() = now.value.part > 0

    /** The whole text of the current part so far (`Phone::agent_text`). Returns at once. */
    fun write(text: String) = now.update {
        when {
            !it.working -> it.copy(text = text)
            text.isBlank() -> it
            else -> State(text, it.part + 1, working = false)
        }
    }

    /** A request goes out or an action begins: what the model writes next is a new part. */
    fun working() = now.update { it.copy(working = true) }
}
