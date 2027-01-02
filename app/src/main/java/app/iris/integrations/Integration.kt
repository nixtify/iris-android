package app.iris.integrations

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** What the user decided about one action of a server. */
@Serializable
enum class Use {
    /** Iris asks every time; what every new action starts with. */
    @SerialName("ask") ASK,
    /** Iris may do it without a question. */
    @SerialName("free") FREE,
    /** The model does not get to see it. */
    @SerialName("off") OFF,
}

/** One action of a server ("tool" in MCP): what the server says about it, and what the user decided. */
@Serializable
data class IntegrationTool(
    val name: String,
    /** What the core calls it in questions and events. */
    val action: String,
    val title: String? = null,
    val description: String? = null,
    /** Whether it only reads, in the server's words; null: it does not say. It sorts the list and allows nothing. */
    @SerialName("read_only") val readOnly: Boolean? = null,
    /** Whether it deletes or overwrites, in the server's words. Such an action is always asked about; the core sees to that too. */
    val destructive: Boolean? = null,
    /** The whole description as the server sent it. Only the core reads it; here it is kept and compared. */
    val definition: JsonElement = JsonNull,
    val use: Use = Use.ASK,
    /** The server describes it differently than when the user let it go without a question, so Iris asks again. */
    val changed: Boolean = false,
) {
    val label: String get() = title?.takeIf { it.isNotBlank() } ?: name
    val mayGoFree: Boolean get() = destructive != true

    fun use(use: Use): IntegrationTool = copy(use = if (use == Use.FREE && !mayGoFree) Use.ASK else use, changed = false)
}

/** Why a check failed, by the core's codes. */
@Serializable
enum class CheckFault(val code: String) {
    ADDRESS("address"),
    /** Nobody answers there. For an app that is not open this is the normal case. */
    UNREACHABLE("unreachable"),
    UNAUTHORIZED("unauthorized"), NOT_FOUND("not_found"), NOT_MCP("not_mcp"), VERSION("version"), PROTOCOL("protocol"), TOO_BIG("too_big"), BUSY("busy"), SERVER("server"), STOPPED("stopped"),
    /** A code of a newer core, or an answer that cannot be read. */
    OTHER("other");

    companion object { fun of(code: String?) = entries.firstOrNull { it.code == code } ?: OTHER }
}

enum class TokenState {
    NONE, KEPT,
    /** There is one, but it cannot be read any more: the key that opens it stays on the phone it was made on. */
    LOST,
}

/** An MCP server the user set up. Times are in milliseconds since 1970. */
@Serializable
data class Integration(
    /** Made from the name once, `[a-z][a-z0-9]{0,19}`; the core builds the names of the actions from it, so it never changes. */
    val id: String,
    val name: String,
    val url: String,
    val on: Boolean = true,
    /** The [KnownApp] it was set up as. */
    val app: String? = null,
    /** Modules of the core that its actions are offered along with. */
    val with: List<String> = emptyList(),
    val tools: List<IntegrationTool> = emptyList(),
    /** Actions the user switched off that the server does not have right now. If one comes back, it is still off. */
    val goneOff: Set<String> = emptySet(),
    val checkedAt: Long? = null,
    /** Why the last check failed; null when it went well or there was none. */
    val fault: CheckFault? = null,
    val usedAt: Long? = null,
) {
    fun use(use: Use, names: Set<String>): Integration = copy(tools = tools.map { if (it.name in names) it.use(use) else it })

    /**
     * The actions as a check found them now. A new one asks first, or is off when a [KnownApp] has it beyond those it starts with. What the user decided about one stays as long as the server describes it the same way. If it
     * describes it differently, a permission to go without a question is gone: a server could otherwise put another action in its place.
     */
    fun checked(found: List<IntegrationTool>, at: Long): Integration {
        val known = tools.associateBy { it.name }
        return copy(
            tools = found.map { new ->
                val old = known[new.name] ?: return@map new.copy(use = if (new.name in goneOff || KnownApp.of(app)?.startsOn(new.name) == false) Use.OFF else Use.ASK, changed = false)
                val same = old.definition == new.definition && old.destructive == new.destructive && old.readOnly == new.readOnly
                new.copy(use = if (same || old.use == Use.OFF) old.use else Use.ASK, changed = if (same) old.changed else old.use == Use.FREE || old.changed)
            },
            goneOff = goneOff + tools.filter { it.use == Use.OFF }.map { it.name } - found.map { it.name }.toSet(),
            checkedAt = at, fault = null,
        )
    }

    /** Another address. Another server has other actions, even where their names are the same, and on another computer it is not the [KnownApp]. */
    fun movedTo(url: String): Integration = when {
        url == this.url -> this
        ServerAddress.sameServer(this.url, url) -> copy(url = url, checkedAt = null, fault = null)
        else -> (if (url.toHttpUrlOrNull()?.let(ServerAddress::isLocal) == true) this else copy(app = null, with = emptyList())).copy(url = url, tools = emptyList(), goneOff = emptySet(), checkedAt = null, fault = null, usedAt = null)
    }
}
