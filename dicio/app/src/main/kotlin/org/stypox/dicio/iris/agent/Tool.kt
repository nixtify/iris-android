package org.stypox.dicio.iris.agent

import org.json.JSONArray
import org.json.JSONObject

enum class ParamType { STRING, INT, BOOLEAN }

data class ToolParam(
    val name: String,
    val type: ParamType,
    val description: String,
    val required: Boolean = true,
    val allowed: List<String>? = null,
    val min: Int? = null,
    val max: Int? = null,
    val maxLength: Int = 200,
)

/** Result that is handed back to the model. [ok] = false means the action did NOT happen. */
data class ToolResult(val ok: Boolean, val text: String)

/**
 * A controlled capability the model may request. [execute] only ever receives arguments that
 * passed [validate]. [changesState] marks actions with a lasting effect (alarm, calendar, notes);
 * they are announced to the user in the chat log.
 */
interface Tool {
    val name: String
    val description: String
    val params: List<ToolParam>
    val changesState: Boolean get() = false

    /**
     * Lower-case trigger words. A small model is more accurate (and much faster) when it only sees
     * the few tools that can matter for the current request, see [ToolSelector].
     */
    val keywords: List<String> get() = emptyList()

    fun matches(text: String): Boolean = keywords.any { text.contains(it) }

    /**
     * Hard check against the user's own words before anything runs. Returns a German reason (handed
     * back to the model as a failed result) or null. Stops a model from inventing arguments that the
     * user never said, e.g. an alarm time for "Weck mich morgen früh".
     */
    fun precheck(userText: String): String? = null
    suspend fun execute(args: JSONObject): ToolResult

    fun schema(): JSONObject = JSONObject().put("type", "function").put("function", JSONObject()
        .put("name", name).put("description", description)
        .put("parameters", JSONObject().put("type", "object")
            .put("properties", JSONObject().also { props ->
                for (p in params) props.put(p.name, JSONObject()
                    .put("type", when (p.type) { ParamType.STRING -> "string"; ParamType.INT -> "integer"; ParamType.BOOLEAN -> "boolean" })
                    .put("description", p.description)
                    .also { o -> p.allowed?.let { a -> o.put("enum", JSONArray(a)) } })
            })
            .put("required", JSONArray(params.filter { it.required }.map { it.name }))))
}

/** Detects whether the user actually spoke a number or time ("7", "halb acht", "zehn Minuten"). */
object SpokenNumbers {
    // "ein/eine/einen" alone is an article ("Stell einen Timer"), it only counts before a unit ("in einer Stunde")
    private val words = Regex("\\b(eins|zwei|drei|vier|fünf|sechs|sieben|acht|neun|zehn|elf|zwölf|zwanzig|dreißig|vierzig|fünfzig|sechzig|halb|viertel|dreiviertel|mittag|mitternacht|hundert)\\w*")
    private val oneUnit = Regex("\\b(ein|eine|einer|einem)\\s+(halbe\\w*\\s+)?(stunde|minute|sekunde|uhr|viertelstunde)")
    fun containsNumber(text: String): Boolean {
        val t = text.lowercase()
        return t.any { it.isDigit() } || words.containsMatchIn(t) || oneUnit.containsMatchIn(t)
    }
}

object ToolValidator {
    /** Returns a sanitized copy of [args] or throws [IllegalArgumentException] with a German reason. */
    fun validate(tool: Tool, args: JSONObject): JSONObject {
        val clean = JSONObject()
        for (key in args.keys()) {
            require(tool.params.any { it.name == key }) { "Unbekanntes Argument '$key' für ${tool.name}" }
        }
        for (p in tool.params) {
            if (!args.has(p.name) || args.isNull(p.name)) {
                require(!p.required) { "Pflichtangabe '${p.name}' fehlt für ${tool.name}" }
                continue
            }
            val v = args.get(p.name)
            when (p.type) {
                ParamType.STRING -> {
                    require(v is String) { "'${p.name}' muss Text sein" }
                    val s = v.trim()
                    require(s.isNotEmpty() || !p.required) { "'${p.name}' ist leer" }
                    require(s.length <= p.maxLength) { "'${p.name}' ist zu lang" }
                    require(s.none { it.isISOControl() && it != '\n' }) { "'${p.name}' enthält Steuerzeichen" }
                    p.allowed?.let { require(s in it) { "'${p.name}' muss eines von ${it.joinToString()} sein" } }
                    clean.put(p.name, s)
                }
                ParamType.INT -> {
                    // models often write "7" instead of 7; accept integral numbers only
                    val n = when (v) {
                        // native runtimes (Gson) deliver every JSON number as Double, org.json may use BigDecimal
                        is Number -> v.toDouble().takeIf { it == kotlin.math.floor(it) && kotlin.math.abs(it) < 1e9 }?.toInt()
                        is String -> v.trim().toIntOrNull()
                        else -> null
                    }
                    requireNotNull(n) { "'${p.name}' muss eine ganze Zahl sein" }
                    p.min?.let { require(n >= it) { "'${p.name}' muss mindestens $it sein" } }
                    p.max?.let { require(n <= it) { "'${p.name}' darf höchstens $it sein" } }
                    clean.put(p.name, n)
                }
                ParamType.BOOLEAN -> {
                    val b = when (v) { is Boolean -> v; is String -> v.toBooleanStrictOrNull(); else -> null }
                    requireNotNull(b) { "'${p.name}' muss wahr oder falsch sein" }
                    clean.put(p.name, b)
                }
            }
        }
        return clean
    }
}

class ToolRegistry(tools: List<Tool>) {
    private val byName = tools.associateBy { it.name }
    val all: Collection<Tool> get() = byName.values
    fun find(name: String): Tool? = byName[name]

    /** Validates and runs one call; every failure becomes a ToolResult the model must report honestly. */
    suspend fun run(call: ToolCall, offered: Collection<Tool>? = null, userText: String? = null): ToolResult {
        val tool = find(call.name)?.takeIf { offered == null || it in offered }
            ?: return ToolResult(false, "Dieses Werkzeug gibt es nicht: ${call.name}." +
                (offered?.let { " Verfügbar: " + it.joinToString { t -> t.name } } ?: ""))
        userText?.let { u -> tool.precheck(u)?.let { return ToolResult(false, it) } }
        val args = try {
            ToolValidator.validate(tool, call.arguments)
        } catch (e: IllegalArgumentException) {
            return ToolResult(false, "Ungültiger Aufruf: ${e.message}")
        }
        return try {
            tool.execute(args)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            ToolResult(false, "Fehler bei ${tool.name}: ${e.message ?: e::class.simpleName}")
        }
    }

    fun schemaLines(): String = all.joinToString("\n") { it.schema().toString() }
}
