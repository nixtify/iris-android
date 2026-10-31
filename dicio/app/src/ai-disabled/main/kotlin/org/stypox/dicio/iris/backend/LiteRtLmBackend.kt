package org.stypox.dicio.iris.backend

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.tool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.stypox.dicio.iris.agent.ChatMessage
import org.stypox.dicio.iris.agent.LlmBackend
import org.stypox.dicio.iris.agent.LlmRequest
import org.stypox.dicio.iris.agent.LlmResponse
import org.stypox.dicio.iris.agent.PromptBuilder
import org.stypox.dicio.iris.agent.Role
import org.stypox.dicio.iris.agent.Tool
import org.stypox.dicio.iris.agent.ToolCall
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.google.ai.edge.litertlm.Role as LRole
import com.google.ai.edge.litertlm.ToolCall as LToolCall

/**
 * On-device inference with Google's LiteRT-LM (`.litertlm` bundles such as Gemma 4). The runtime
 * renders the model's own chat template and returns tool calls as structured data
 * (`automaticToolCalling = false`): they are executed by the Iris agent, never by the runtime.
 * One engine is kept in memory; every request builds a fresh conversation from the history.
 * GPU is tried first when requested and falls back to CPU if it cannot be initialised.
 */
class LiteRtLmBackend(
    private val context: Context,
    private val modelFile: File,
    private val modelName: String,
    private val preferGpu: Boolean,
    private val maxTokens: Int = 4096,
    private val temperature: Double = 0.3,
) : LlmBackend {
    override val label get() = "lokal: $modelName (${engineBackendName ?: if (preferGpu) "GPU" else "CPU"})"
    override val isCloud = false

    override suspend fun warmUp() { mutex.withLock { withContext(Dispatchers.Default) { engineFor(this@LiteRtLmBackend) } } }

    override suspend fun generate(request: LlmRequest, onText: (String) -> Unit): LlmResponse =
        mutex.withLock { withContext(Dispatchers.Default) { run(request, onText) } }

    private suspend fun run(request: LlmRequest, onText: (String) -> Unit): LlmResponse {
        val engine = engineFor(this)
        require(request.messages.isNotEmpty()) { "Leere Anfrage" }
        val system = PromptBuilder.nativeSystem(request.persona, request.tools, request.now, request.facts)
        val config = ConversationConfig(
            Contents.of(system),
            request.messages.dropLast(1).map(::toNative),
            request.tools.map { tool(SchemaOnlyTool(it)) },
            SamplerConfig(40, 0.95, temperature, 0),
            false, // automaticToolCalling: the Iris agent validates and runs tools itself
        )
        val conversation = engine.createConversation(config)
        try {
            return suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { runCatching { conversation.cancelProcess() } }
                val text = StringBuilder()
                val calls = ArrayList<ToolCall>()
                conversation.sendMessageAsync(toNative(request.messages.last()), object : MessageCallback {
                    override fun onMessage(message: Message) {
                        for (c in message.contents.contents) if (c is Content.Text && c.text.isNotEmpty()) {
                            text.append(c.text); onText(c.text)
                        }
                        for (tc in message.toolCalls) calls.add(ToolCall(tc.name, JSONObject(tc.arguments)))
                    }
                    override fun onDone() { if (cont.isActive) cont.resume(LlmResponse(text.toString(), calls)) }
                    override fun onError(throwable: Throwable) { if (cont.isActive) cont.resumeWithException(throwable) }
                })
            }
        } finally {
            runCatching { conversation.close() }
        }
    }

    private fun toNative(m: ChatMessage): Message = when (m.role) {
        Role.SYSTEM -> Message.system(m.content)
        Role.USER -> Message.user(m.content)
        Role.ASSISTANT -> if (m.toolCalls.isEmpty()) Message.model(m.content)
        else Message.model(
            Contents.of(m.content),
            m.toolCalls.map { LToolCall(it.name, it.arguments.keys().asSequence().associateWith { k -> it.arguments.get(k) }) },
            emptyMap(),
        )
        Role.TOOL -> Message.tool(Contents.of(Content.ToolResponse(
            m.toolName ?: "tool", mapOf("ok" to m.toolOk, "result" to m.content),
        )))
    }

    /** Only describes the tool to the runtime; execution never happens here. */
    private class SchemaOnlyTool(private val t: Tool) : OpenApiTool {
        override fun getToolDescriptionJsonString(): String = t.schema().getJSONObject("function").toString()
        override fun execute(paramsJsonString: String): String =
            error("Tools are executed by the Iris agent, not by the runtime")
    }

    companion object {
        private val mutex = Mutex()
        private var engine: Engine? = null
        private var engineKey: String? = null
        @Volatile private var engineBackendName: String? = null

        private fun engineFor(b: LiteRtLmBackend): Engine {
            val key = "${b.modelFile.absolutePath}:${b.modelFile.length()}:${b.preferGpu}:${b.maxTokens}"
            engine?.takeIf { engineKey == key }?.let { return it }
            release()
            val cache = File(b.context.cacheDir, "litertlm").apply { mkdirs() }.absolutePath
            fun create(gpu: Boolean): Engine = Engine(
                EngineConfig(b.modelFile.absolutePath, if (gpu) Backend.GPU() else Backend.CPU(), null, null, b.maxTokens, null, cache),
            ).also { it.initialize() }
            val created = if (b.preferGpu) {
                try { create(true).also { engineBackendName = "GPU" } }
                catch (_: Throwable) { create(false).also { engineBackendName = "CPU, GPU nicht verfügbar" } }
            } else create(false).also { engineBackendName = "CPU" }
            engine = created; engineKey = key
            return created
        }

        /** Frees the model memory, e.g. when the user switches the model. */
        fun release() { runCatching { engine?.close() }; engine = null; engineKey = null; engineBackendName = null }
    }
}
