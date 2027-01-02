package app.iris.integrations

import java.util.Collections
import java.util.concurrent.CountDownLatch
import org.json.JSONArray
import org.json.JSONObject

/** The core's MCP client, played from a script: what a server answers to a check, and what of the offer finds room. */
internal class FakeMcp : McpClient {
    val checked: MutableList<JSONObject> = Collections.synchronizedList(mutableListOf())
    val offered: MutableList<JSONArray> = Collections.synchronizedList(mutableListOf())
    /** What the next checks answer. */
    @Volatile var answer: String = fault("unreachable")
    @Volatile var noRoom: List<Pair<String, String>> = emptyList()
    /** A check waits for it, while there is one. */
    @Volatile var hold: CountDownLatch? = null

    override fun check(server: String): String { val wait = hold; checked += JSONObject(server); wait?.await(); return answer }
    override fun servers(servers: String): String {
        offered += JSONArray(servers)
        return JSONObject().put("ok", true).put("left_out", JSONArray(noRoom.map { (id, name) -> JSONObject().put("id", id).put("name", name).put("problem", "no_room") })).toString()
    }

    /** The actions offered of the server [id], as name to use; null when it is not offered. */
    fun offer(id: String): Map<String, String>? = offered.last().let { all -> (0 until all.length()).map(all::getJSONObject) }.firstOrNull { it.getString("id") == id }
        ?.getJSONArray("tools")?.let { tools -> (0 until tools.length()).map(tools::getJSONObject) }?.associate { it.getString("name") to it.getString("use") }

    /** An action as a server may describe it; a hint that is null is not sent. */
    class Action(val name: String, val title: String? = null, val description: String = "", val readOnly: Boolean? = null, val destructive: Boolean? = null)

    companion object {
        fun fault(code: String) = """{"ok":false,"error":"$code"}"""
        fun found(id: String, vararg actions: Action) = JSONObject().put("ok", true).put("name", "Example").put("version", "1").put("protocol", "2025-06-18").put(
            "tools",
            JSONArray(actions.map { a ->
                JSONObject().put("name", a.name).put("action", "mcp_$id.${a.name}").put("title", a.title ?: JSONObject.NULL).put("description", a.description)
                    .put("read_only", a.readOnly ?: JSONObject.NULL).put("destructive", a.destructive ?: JSONObject.NULL)
                    .put("definition", JSONObject().put("name", a.name).put("description", a.description).put("inputSchema", JSONObject().put("type", "object")))
            }),
        ).put("left_out", JSONArray()).toString()
    }
}
