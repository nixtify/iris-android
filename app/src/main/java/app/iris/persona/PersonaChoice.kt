package app.iris.persona

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** What the user set for one character. What is not in here stands on the character's own default, also when an update changes that. */
data class PersonaSetting(val address: Address? = null, val dials: Map<String, Position> = emptyMap()) {
    /** Where a dial stands. [name] is what the dial was called then: once an update took it away, nobody else could still say it. */
    data class Position(val step: Int, val name: String)
}

/** Something the user had chosen and an update took away. [name] is the character's or the dial's. */
data class PersonaLoss(val what: What, val name: String) {
    enum class What { CHARACTER, DIAL, STEP }
}

/**
 * Who speaks and how, as the user set it under "Personality". Each character keeps its own settings, so going back to one brings them
 * back. The core gets the choice with every request ([request]) and reads it leniently; [settle] is what makes the app follow when the
 * core has to leave something out.
 */
object PersonaChoice {
    private const val CHOSEN = "chosen"
    private const val LOST = "lost"
    private const val SETTING = "setting."

    private fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("iris-persona", Context.MODE_PRIVATE)

    /**
     * `persona` of the core's `agent_turn`; empty as long as nobody chose anything. The core knows an imported character once it was given
     * the files, so this loads it: not for the main thread. While it does not take the chosen one, the standard character speaks as it is set.
     */
    fun request(context: Context): JSONObject {
        val chosen = chosen(context)?.id ?: return JSONObject()
        // a shipped character goes before an imported one with its id, as it does on the page
        val id = if (ImportedPersonas.ready(context).none { it.stored.id == chosen }) chosen else Personas.load(context, "").let { it.get(chosen)?.id ?: it.standard.id }
        val setting = setting(context, id)
        return JSONObject().put("id", id)
            .apply { setting.address?.let { put("address", it.id) } }
            .put("dials", JSONObject(setting.dials.mapValues { it.value.step }))
    }

    /** The chosen character while the core does not take it; the standard one speaks until it does again. */
    fun broken(context: Context, personas: Personas): BrokenPersona? =
        chosen(context)?.takeIf { personas.get(it.id) == null }?.let { chosen -> personas.broken.firstOrNull { it.stored.id == chosen.id } }

    /** The character that speaks. [settle] comes first, so that a chosen one is still there, or [broken]. */
    fun speaker(context: Context, personas: Personas): Persona = personas.get(chosen(context)?.id) ?: personas.standard

    /** [persona] speaks from the next request on. */
    @Synchronized
    fun choose(context: Context, persona: Persona) =
        prefs(context).edit().putString(CHOSEN, JSONObject().put("id", persona.id).put("name", persona.name).toString()).apply()

    fun setting(context: Context, id: String): PersonaSetting = prefs(context).getString(SETTING + id, null)?.let { read(JSONObject(it)) } ?: PersonaSetting()

    /** Keeps [setting] for [persona], who speaks from now on: whoever sets something means the character it was set for. */
    @Synchronized
    fun set(context: Context, persona: Persona, setting: PersonaSetting) {
        val own = PersonaSetting(
            setting.address.takeIf { it != persona.address },
            setting.dials.filter { (id, at) -> persona.dials.none { it.id == id && it.default == at.step } },
        )
        choose(context, persona)
        keep(context, persona.id, own)
    }

    private fun keep(context: Context, id: String, own: PersonaSetting) =
        prefs(context).edit().apply { if (own == PersonaSetting()) remove(SETTING + id) else putString(SETTING + id, write(own).toString()) }.apply()

    /**
     * The imported character [now] took the place of [before], null when nobody knows any more what that was. A dial stays where it stands
     * if it has as many steps as before; otherwise the number of a step says nothing about what the user meant.
     */
    @Synchronized
    fun replaced(context: Context, before: Persona?, now: Persona) {
        val setting = setting(context, now.id)
        val kept = setting.dials.filterKeys { it !in turnedBack(setting, before, now) }
        if (kept != setting.dials) keep(context, now.id, setting.copy(dials = kept))
    }

    /** The dials in [setting] that [replaced] puts back on their default, by id. */
    fun turnedBack(setting: PersonaSetting, before: Persona?, now: Persona): Set<String> = setting.dials.keys.filterTo(mutableSetOf()) { id ->
        fun steps(of: Persona?) = of?.dials?.firstOrNull { it.id == id }?.steps?.size
        steps(now) == null || steps(now) != steps(before)
    }

    /**
     * The user deleted the imported character [id]: its settings go with it, and if it was chosen, [standard] speaks now. That one is
     * chosen when it has settings of its own, as in [settle]: they show on the page, so they have to be in the [request] too.
     */
    @Synchronized
    fun forget(context: Context, id: String, standard: Persona) {
        val spoke = chosen(context)?.id == id
        prefs(context).edit().remove(SETTING + id).apply { if (spoke) remove(CHOSEN) }.apply()
        if (spoke && setting(context, standard.id) != PersonaSetting()) choose(context, standard)
    }

    /**
     * Drops what the user had chosen and [personas] no longer have, and remembers it for the notice on the page ([lost]). Without this the
     * core would leave the same thing out of every request, and the page would show a position that does not count. The standard character
     * that takes over is chosen when it has settings of its own: they show on the page, so they have to be in the [request] too.
     * A chosen character that is [broken] is still there and stays chosen.
     */
    @Synchronized
    fun settle(context: Context, personas: Personas) {
        val gone = mutableListOf<PersonaLoss>()
        val broken = broken(context, personas)
        chosen(context)?.takeIf { broken == null && personas.get(it.id) == null }?.let {
            gone += PersonaLoss(PersonaLoss.What.CHARACTER, it.name)
            prefs(context).edit().remove(CHOSEN).apply()
        }
        val persona = speaker(context, personas)
        val setting = setting(context, persona.id)
        val kept = setting.dials.filter { (id, at) ->
            val dial = persona.dials.firstOrNull { it.id == id }
            when {
                dial == null -> gone += PersonaLoss(PersonaLoss.What.DIAL, at.name)
                at.step !in dial.steps.indices -> gone += PersonaLoss(PersonaLoss.What.STEP, dial.label)
                else -> return@filter true
            }
            false
        }
        if (gone.isEmpty()) return
        if (broken != null) keep(context, persona.id, setting.copy(dials = kept))
        else if (setting != PersonaSetting()) set(context, persona, setting.copy(dials = kept))
        val all = (lost(context) + gone).distinct()
        prefs(context).edit().putString(LOST, JSONArray(all.map { JSONObject().put("what", it.what.name).put("name", it.name) }).toString()).apply()
    }

    /** What an update took away and the user has not seen yet. */
    fun lost(context: Context): List<PersonaLoss> = prefs(context).getString(LOST, null)
        ?.let { text -> JSONArray(text).map { PersonaLoss(PersonaLoss.What.valueOf(it.getString("what")), it.getString("name")) } }.orEmpty()

    fun lossSeen(context: Context) = prefs(context).edit().remove(LOST).apply()

    private class Chosen(val id: String, val name: String)

    private fun chosen(context: Context): Chosen? = prefs(context).getString(CHOSEN, null)?.let(::JSONObject)?.let { Chosen(it.getString("id"), it.getString("name")) }

    private fun write(setting: PersonaSetting) = JSONObject()
        .apply { setting.address?.let { put("address", it.id) } }
        .put("dials", JSONObject(setting.dials.mapValues { (_, at) -> JSONObject().put("step", at.step).put("name", at.name) }))

    private fun read(o: JSONObject): PersonaSetting {
        val dials = o.getJSONObject("dials")
        return PersonaSetting(Address.of(o.optString("address")), dials.keys().asSequence().associateWith { id -> dials.getJSONObject(id).let { PersonaSetting.Position(it.getInt("step"), it.getString("name")) } })
    }
}
