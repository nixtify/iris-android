package app.iris.persona

import org.json.JSONObject

/**
 * One mistake in the text of a character, as the core names it: where ([dial] and [step] counted from 0, [id] the slider's name in the
 * file, [field], [lang]), and [reason] with its [values], such as `max`. What is not known is null.
 */
data class PersonaFault(
    val reason: String, val field: String? = null, val lang: String? = null,
    val dial: Int? = null, val id: String? = null, val step: Int? = null, val values: Map<String, String> = emptyMap(),
) {
    fun value(name: String): String = values[name].orEmpty()
    fun number(name: String): Int = values[name]?.toIntOrNull() ?: 0

    companion object {
        private val PLACE = setOf("reason", "field", "lang", "dial", "id", "step")

        fun parse(o: JSONObject): PersonaFault {
            fun text(key: String) = if (o.has(key)) o.getString(key) else null
            fun number(key: String) = if (o.has(key)) o.getInt(key) else null
            return PersonaFault(
                o.getString("reason"), text("field"), text("lang"), number("dial"), text("id"), number("step"),
                o.keys().asSequence().filter { it !in PLACE }.associateWith { o.get(it).toString() },
            )
        }
    }
}
