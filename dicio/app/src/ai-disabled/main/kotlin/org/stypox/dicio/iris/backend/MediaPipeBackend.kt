package org.stypox.dicio.iris.backend

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.stypox.dicio.iris.agent.ChatMessage
import org.stypox.dicio.iris.agent.ChatTemplate
import org.stypox.dicio.iris.agent.TextProtocolBackend
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Local on-device inference with MediaPipe LLM Inference (LiteRT `.task` bundles). One engine is
 * kept in memory; a fresh session is created for every request because the full history is
 * re-sent (keeps context bounded and makes cancelling trivial).
 */
class MediaPipeBackend(
    private val context: Context,
    private val modelFile: File,
    private val modelName: String,
    private val gpu: Boolean,
    override val template: ChatTemplate,
    private val maxTokens: Int,
    private val temperature: Float = 0.2f // low: tool calls must be exact, the persona still comes through,
) : TextProtocolBackend() {
    override val label get() = "lokal: $modelName (${if (gpu) "GPU" else "CPU"})"
    override val isCloud = false

    override suspend fun rawGenerate(messages: List<ChatMessage>, onChunk: (String) -> Unit): String =
        mutex.withLock { withContext(Dispatchers.Default) { run(messages, onChunk) } }

    private suspend fun run(messages: List<ChatMessage>, onChunk: (String) -> Unit): String {
        val engine = engineFor(this)
        val session = LlmInferenceSession.createFromOptions(
            engine,
            LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTopK(40).setTopP(0.9f).setTemperature(temperature).setRandomSeed(0).build(),
        )
        try {
            session.addQueryChunk(template.format(messages))
            val out = StringBuilder()
            return suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { runCatching { session.cancelGenerateResponseAsync() } }
                session.generateResponseAsync { partial, done ->
                    if (partial.isNotEmpty()) { out.append(partial); onChunk(partial) }
                    if (done && cont.isActive) cont.resume(out.toString())
                }
            }
        } finally {
            runCatching { session.close() }
        }
    }

    companion object {
        private val mutex = Mutex()
        private var engine: LlmInference? = null
        private var engineKey: String? = null

        private fun engineFor(b: MediaPipeBackend): LlmInference {
            val key = "${b.modelFile.absolutePath}:${b.modelFile.length()}:${b.modelFile.lastModified()}:${b.gpu}:${b.maxTokens}"
            engine?.takeIf { engineKey == key }?.let { return it }
            runCatching { engine?.close() }
            engine = null; engineKey = null
            val created = LlmInference.createFromOptions(
                b.context.applicationContext,
                LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(b.modelFile.absolutePath)
                    .setMaxTokens(b.maxTokens)
                    .setPreferredBackend(if (b.gpu) LlmInference.Backend.GPU else LlmInference.Backend.CPU)
                    .build(),
            )
            engine = created; engineKey = key
            return created
        }

        /** Frees the model (memory) e.g. when the user switches the model. */
        fun release() { runCatching { engine?.close() }; engine = null; engineKey = null }
    }
}
