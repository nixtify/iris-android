package com.anisync.android.presentation.settings.memory

import android.content.Context
import androidx.lifecycle.ViewModel
import app.iris.undo.Deleted
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.memory.ConversationLogFormat
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.memory.Remembered

data class MemoryUiState(
    val facts: List<String> = emptyList(),
    val logEnabled: Boolean = false,
    val useMemory: Boolean = true,
    val logCount: Int = 0,
    /** What was deleted last, while it can still be taken back. */
    val deleted: Deleted<String>? = null,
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
    )

    fun refresh() { _state.value = read().copy(deleted = _state.value.deleted) }
    fun add(typed: String): Remembered = MemoryStore.add(context, typed).also { refresh() }
    fun remove(fact: String) = offer(MemoryStore.remove(context, fact))
    fun clearMemory() = offer(MemoryStore.clear(context))
    private fun offer(deleted: Deleted<String>) { _state.value = read().copy(deleted = deleted.takeIf { it.gone.isNotEmpty() }) }
    /** Brings back what was deleted last and answers how many entries found no place any more. */
    fun undo(): Int = (_state.value.deleted?.let { MemoryStore.putBack(context, it) } ?: 0).also { refresh() }
    fun undoIsOver() { _state.value = _state.value.copy(deleted = null) }
    fun setUseMemory(on: Boolean) { MemoryStore.setUseMemory(context, on); org.stypox.dicio.iris.provider.CloudBrain.memoryChanged(); refresh() }
    fun setLogEnabled(on: Boolean) { ConversationLog.setEnabled(context, on); refresh() }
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
