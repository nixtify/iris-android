package app.iris.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The model's answer while it writes it (`Phone::agent_text`): the whole text so far each time, on the thread that runs the turn.
 * Only the last state is kept; the conversation shows the finished answer.
 */
class AgentText {
    private val written = MutableStateFlow("")
    val soFar: StateFlow<String> = written

    /** A new turn begins with nothing written. */
    fun begin() { written.value = "" }
    fun update(text: String) { written.value = text }
}
