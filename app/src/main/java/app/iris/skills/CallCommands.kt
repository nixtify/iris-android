package app.iris.skills

import org.stypox.dicio.iris.nlu.Normalizer

/** "Ruf Anna an", "call Anna". Pure: the name to call, or null if the sentence is not a call request. */
object CallCommands {
    private val de = listOf(
        Regex("^(?:ruf|rufe|ruft)\\s+(?:bitte\\s+|mal\\s+|doch\\s+)*(.+?)\\s+(?:bitte\\s+|mal\\s+|doch\\s+)*an$"),
        Regex("^(?:bitte\\s+)?(?:wähle|waehle)\\s+(.+?)$"),
        Regex("^(?:ich (?:möchte|will|moechte)\\s+|kannst du\\s+)?(.+?)\\s+anrufen(?:\\s+bitte)?$"),
        Regex("^(?:telefoniere mit|telefonier mit)\\s+(.+)$"),
    )
    private val en = listOf(
        Regex("^(?:please\\s+)?(?:call|phone|dial|ring)\\s+(?:up\\s+)?(.+?)(?:\\s+please)?$"),
        Regex("^(?:i (?:want|would like) to\\s+|can you\\s+)(?:call|phone)\\s+(.+)$"),
    )

    fun parse(raw: String, language: String): String? {
        if (raw.length > 100) return null
        val t = Normalizer.normalize(raw).replace(Regex("\\biris\\b"), " ").replace(Regex("\\s+"), " ").trim()
        val name = (if (language == "de") de else en).firstNotNullOfOrNull { it.find(t)?.groupValues?.get(1) }?.trim() ?: return null
        val clean = name.replace(Regex("^(?:den|die|das|dem|meinen|meine|mein|my|the)\\s+"), "").trim()
        return clean.takeIf { it.length in 2..40 && !it.contains(Regex("\\b(?:wecker|timer|alarm|taxi)\\b")) }
    }
}
