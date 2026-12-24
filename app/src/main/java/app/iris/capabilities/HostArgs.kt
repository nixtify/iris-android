package app.iris.capabilities

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * The arguments of a call as the core checked them (types and ranges hold; an optional one may be missing or null), and the language
 * the user spoke, which need not be the phone's. [consent]: the online service (its host) the user agreed to with exactly this call.
 */
internal class HostArgs(private val json: JSONObject, val locale: Locale, val consent: String? = null) {
    fun text(name: String): String? = json.optString(name).trim().takeIf { it.isNotEmpty() && !json.isNull(name) }
    fun required(name: String): String = requireNotNull(text(name)) { name }
    fun int(name: String, default: Int): Int = if (json.isNull(name)) default else json.getInt(name)
    fun flag(name: String): Boolean = json.optBoolean(name)
    fun date(name: String): LocalDate? = text(name)?.let(LocalDate::parse)
}

/** Null is written as JSON null, so the model sees that the value is unknown. */
internal fun JSONObject.known(name: String, value: Any?): JSONObject = put(name, value ?: JSONObject.NULL)

internal fun <T> Iterable<T>.json(row: (T) -> JSONObject) = JSONArray(map(row))

/** The rows of a list, as [json] made them. */
internal fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

/** A clock time as the contract writes it: `HH:MM`. */
internal fun LocalTime.hhmm(): String = truncatedTo(ChronoUnit.MINUTES).toString()

/** A moment in the phone's time zone: `YYYY-MM-DDTHH:MM`. */
internal fun moment(epochSecond: Long): String =
    Instant.ofEpochSecond(epochSecond).atZone(ZoneId.systemDefault()).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES).toString()
