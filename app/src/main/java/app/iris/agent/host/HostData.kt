package app.iris.agent.host

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

/** The arguments of a call as the core checked them (types and ranges hold; an optional one may be missing or null). */
internal class HostArgs(private val json: JSONObject) {
    fun text(name: String): String? = json.optString(name).trim().takeIf { it.isNotEmpty() && !json.isNull(name) }
    fun required(name: String): String = requireNotNull(text(name)) { name }
    fun int(name: String, default: Int): Int = if (json.isNull(name)) default else json.getInt(name)
    fun flag(name: String): Boolean = json.optBoolean(name)
    fun date(name: String): LocalDate? = text(name)?.let(LocalDate::parse)
}

internal fun success(): JSONObject = JSONObject().put("ok", true)

/** [code] is one of the contract's codes; [message] a short sentence for the user where the phone knows more than the code says. */
internal fun failure(code: String, message: String? = null): JSONObject =
    JSONObject().put("ok", false).put("error", code).apply { if (!message.isNullOrBlank()) put("message", message) }

/** Null is written as JSON null, so the model sees that the value is unknown. */
internal fun JSONObject.known(name: String, value: Any?): JSONObject = put(name, value ?: JSONObject.NULL)

internal fun <T> Iterable<T>.json(row: (T) -> JSONObject) = JSONArray(map(row))

/** A clock time as the contract writes it: `HH:MM`. */
internal fun LocalTime.hhmm(): String = truncatedTo(ChronoUnit.MINUTES).toString()

/** A moment in the phone's time zone: `YYYY-MM-DDTHH:MM`. */
internal fun moment(epochSecond: Long): String =
    Instant.ofEpochSecond(epochSecond).atZone(ZoneId.systemDefault()).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES).toString()

/**
 * The choices offered when a name fitted several things (`ambiguous`). The model asks the user and calls again, usually in the
 * next turn, with exactly one of them: that call means this one and is not matched again.
 */
internal class OfferedChoices {
    private val last = ConcurrentHashMap<String, List<String>>()

    fun ambiguous(kind: String, choices: List<String>): JSONObject {
        last[kind] = choices
        return failure("ambiguous").put("choices", JSONArray(choices))
    }

    /** The offered choice that [said] names, or null when it names none. */
    fun picked(kind: String, said: String): String? = last[kind]?.firstOrNull { it.equals(said.trim(), ignoreCase = true) }
}
