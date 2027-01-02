package app.iris.integrations

import app.iris.log.IrisLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** The MCP client of the core, which speaks to a server. Requests and answers are its JSON (iris-core `iris-ffi`). */
interface McpClient {
    /** Connects to one server and gets its actions. Waits for the network. */
    fun check(server: String): String
    /** Takes what the model may be offered from now on. */
    fun servers(servers: String): String
}

/** Brings together what the user set up ([book]) and what the core knows ([client]). Nothing here is for the main thread. */
class McpLink(val book: Integrations, private val client: McpClient) {
    @Serializable private data class Asked(val id: String, val url: String)
    @Serializable private data class Answer(val ok: Boolean, val error: String? = null, val tools: List<IntegrationTool> = emptyList())
    @Serializable private data class OfferedTool(val name: String, val use: Use, val definition: JsonElement)
    @Serializable private data class Offered(val id: String, val name: String, val url: String, val with: List<String>, val tools: List<OfferedTool>)
    @Serializable private data class LeftOut(val id: String, val name: String)
    @Serializable private data class Taken(val ok: Boolean, @kotlinx.serialization.SerialName("left_out") val leftOut: List<LeftOut> = emptyList())

    private val _noRoom = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    /** Actions the model is not offered although they are on, by server: there are more than one request has room for. */
    val noRoom: StateFlow<Map<String, Set<String>>> = _noRoom

    /** Asks the server for its actions, and keeps them. Returns why that failed, null when it went well. */
    fun check(id: String): CheckFault? {
        val since = book.entered(id)
        val asked = book.get(id) ?: return null
        val answer = read<Answer>("check", client.check(JSON.encodeToString(Asked(asked.id, asked.url))))
        val fault = if (answer?.ok == true) null else CheckFault.of(answer?.error)
        if (fault == null) { book.checked(id, answer!!.tools, since); offer() } else book.failed(id, fault, since)
        return fault
    }

    /** Tells the core what the user lets the model use now: to be called at the start and after every change. */
    @Synchronized fun offer() {
        val offered = book.load().map { it.integration }.filter { it.on }.map { server ->
            Offered(server.id, server.name, server.url, server.with, server.tools.filter { it.use != Use.OFF }.map { OfferedTool(it.name, it.use, it.definition) })
        }.filter { it.tools.isNotEmpty() }
        val taken = read<Taken>("servers", client.servers(JSON.encodeToString(offered))) ?: return
        if (!taken.ok) IrisLog.w(TAG, "the core did not take the integrations")
        else _noRoom.value = taken.leftOut.groupBy({ it.id }, { it.name }).mapValues { it.value.toSet() }
    }

    private inline fun <reified T> read(what: String, answer: String): T? = try { JSON.decodeFromString<T>(answer) } catch (e: SerializationException) {
        IrisLog.w(TAG, "$what: an answer that cannot be read, ${e.javaClass.simpleName}")
        null
    }

    private companion object {
        const val TAG = "Integrations"
        val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }
    }
}
