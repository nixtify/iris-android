package app.iris.persona

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** How a character addresses the user; [id] is the core's name for it. */
enum class Address(val id: String) {
    INFORMAL("informal"), FORMAL("formal");

    companion object { fun of(id: String?): Address? = entries.firstOrNull { it.id == id } }
}

/**
 * One step of a [PersonaDial]. [label], [about] and [example] are for the menu; [text] is what the model reads, empty when the step adds
 * nothing. With [mayDecline] the model is also told that the character may turn down a joke, a story or a role play.
 */
data class PersonaStep(val label: String, val about: String, val example: String?, val text: String, val mayDecline: Boolean = false)

/** A slider the character brings along. [default] counts the [steps] from 0. */
data class PersonaDial(val id: String, val label: String, val default: Int, val steps: List<PersonaStep>)

/** A character as the core describes it. [tokensMax] holds for every position of the [dials]. [imported]: the user brought it along. */
data class Persona(val id: String, val name: String, val address: Address, val text: String, val tokensMax: Int, val dials: List<PersonaDial>, val imported: Boolean = false)

/**
 * All characters of the core (`personas` of iris-ffi). Everything the settings show about them comes from here: the app knows
 * neither a character nor a dial by name. [standard] speaks as long as nobody chose, [addresses] is what the model reads for each
 * form of address. [broken] are the imported ones the core does not take.
 */
data class Personas(val standard: Persona, val all: List<Persona>, val addresses: Map<Address, String>, val broken: List<BrokenPersona> = emptyList()) {
    fun get(id: String?): Persona? = all.firstOrNull { it.id == id }

    companion object {
        /** In the language [lang], as far as the characters have it. Loads the core, so not for the main thread. */
        fun load(context: Context, lang: String): Personas = ImportedPersonas.ready(context).let { parse(uniffi.iris_ffi.personas(lang)).copy(broken = it) }

        internal fun parse(text: String): Personas {
            val json = JSONObject(text)
            val all = json.getJSONArray("personas").map(::persona)
            val addresses = json.getJSONObject("addresses")
            return Personas(all.first { it.id == json.getString("standard") }, all, Address.entries.associateWith { addresses.getString(it.id) })
        }

        internal fun persona(o: JSONObject) = Persona(
            o.getString("id"), o.getString("name"), Address.of(o.getString("address"))!!, o.getString("text"), o.getInt("tokens_max"), o.getJSONArray("dials").map(::dial), o.optBoolean("imported"),
        )

        private fun dial(o: JSONObject) = PersonaDial(o.getString("id"), o.getString("label"), o.getInt("default"), o.getJSONArray("steps").map(::step))

        private fun step(o: JSONObject) =
            PersonaStep(o.getString("label"), o.getString("about"), if (o.has("example")) o.getString("example") else null, o.getString("text"), o.optBoolean("may_decline"))
    }
}

internal fun <T> JSONArray.map(row: (JSONObject) -> T): List<T> = List(length()) { row(getJSONObject(it)) }
