package app.iris.skills

import org.stypox.dicio.iris.nlu.Normalizer

/** "Navigiere nach Hamburg", "navigate to the station". Pure: the destination, or null. */
object NavigationCommands {
    private val de = listOf(
        Regex("^(?:navigiere|navigier|route|fahr mich|bring mich|führe mich|fuehre mich)\\s+(?:mich\\s+)?(?:bitte\\s+)?(?:nach|zu|zum|zur|zu dem|zu der)\\s+(.+)$"),
        Regex("^(?:wie komme ich|wie komm ich)\\s+(?:am besten\\s+)?(?:nach|zu|zum|zur)\\s+(.+)$"),
        Regex("^(?:zeig mir den weg|zeige mir den weg)\\s+(?:nach|zu|zum|zur)\\s+(.+)$"),
    )
    private val en = listOf(
        Regex("^(?:navigate|take me|route me|directions|get directions)\\s+(?:to|me to)\\s+(.+)$"),
        Regex("^(?:how do i get|how can i get)\\s+to\\s+(.+)$"),
    )

    fun parse(raw: String, language: String): String? {
        if (raw.length > 120) return null
        val t = Normalizer.normalize(raw).replace(Regex("\\biris\\b"), " ").replace(Regex("\\s+"), " ").trim()
        val dest = (if (language == "de") de else en).firstNotNullOfOrNull { it.find(t)?.groupValues?.get(1) }?.trim() ?: return null
        return dest.replace(Regex("\\s+(?:bitte|please)$"), "").takeIf { it.length in 2..80 }
    }
}
