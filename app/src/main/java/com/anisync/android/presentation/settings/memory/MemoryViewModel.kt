package com.anisync.android.presentation.settings.memory

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.iris.agent.AgentResult
import app.iris.core.CoreBridge
import app.iris.history.KeptHistory
import app.iris.undo.Deleted
import app.iris.undo.Undo
import app.iris.undo.offer
import app.iris.undo.taken
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.memory.ConversationLogFormat
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.memory.Remembered
import org.stypox.dicio.iris.memory.SharedTurns
import org.stypox.dicio.iris.provider.CloudBrain

data class MemoryUiState(
    val facts: List<String> = emptyList(),
    val logEnabled: Boolean = false,
    val useMemory: Boolean = true,
    val logCount: Int = 0,
    /** What was deleted last, while it can still be taken back. */
    val undo: Undo<String>? = null,
    /** Whether the conversations are kept. */
    val historySaved: Boolean = true,
    /** What came of deleting the conversations: null as long as nothing was tried. */
    val historyDeleted: Boolean? = null,
)

/** Backs the Memory screen: what Iris remembers about you, and the optional on-device conversation log. */
@HiltViewModel
class MemoryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<MemoryUiState> = _state

    private fun read() = MemoryUiState(
        facts = MemoryDoc.bullets(MemoryStore.read(context)),
        logEnabled = ConversationLog.enabled(context),
        useMemory = MemoryStore.useMemory(context),
        logCount = ConversationLog.read(context).size,
        historySaved = KeptHistory.of(context).saves,
    )

    fun refresh() { _state.value = read().copy(undo = _state.value.undo, historyDeleted = _state.value.historyDeleted) }
    fun add(typed: String): Remembered = MemoryStore.add(context, typed).also { refresh() }
    fun remove(fact: String) = offer(MemoryStore.remove(context, fact))
    fun clearMemory() = offer(MemoryStore.clear(context))
    private fun offer(deleted: Deleted<String>) { _state.value = read().copy(undo = deleted.offer()) }
    /** Brings back what was deleted last. */
    fun undo() { val after = _state.value.undo.taken { MemoryStore.putBack(context, it) }; _state.value = read().copy(undo = after) }
    fun undoIsOver() { _state.value = _state.value.copy(undo = null) }
    fun setUseMemory(on: Boolean) { MemoryStore.setUseMemory(context, on); CloudBrain.memoryChanged(); refresh() }
    fun setLogEnabled(on: Boolean) { ConversationLog.setEnabled(context, on); refresh() }
    fun setHistorySaved(on: Boolean) { KeptHistory.of(context).save(on); refresh() }
    fun deleteHistory() {
        // a yes to a question that is still open would send what was said before once more
        CoreBridge.openConfirmations()?.let { open -> AgentResult.questions(JSONArray(open)).forEach { CoreBridge.cancelConfirmation(it.id) } }
        // what the other ways to the online AI still remember of the talk goes too
        CloudBrain.forgetConversation()
        SharedTurns.clear()
        // the log quotes what was said too
        clearLog()
        viewModelScope.launch { val done = KeptHistory.of(context).deleteAll(); _state.value = _state.value.copy(historyDeleted = done) }
    }
    fun clearLog() { ConversationLog.clear(context); refresh() }
    fun exportMarkdown(): String {
        val stt = app.iris.voice.SpeechChoice.recognizerName(context)
        val tts = app.iris.voice.SpeechChoice.engineName(context)
        val contract = kotlinx.coroutines.runBlocking {
            kotlinx.coroutines.withTimeoutOrNull(1500) { runCatching { app.iris.skills.TrackerService(context).capabilities().version }.getOrNull() }
        }
        return ConversationLogFormat.markdown(ConversationLog.read(context), versions = org.stypox.dicio.iris.memory.VersionInfo.block(context, stt, tts, contract))
    }
}
