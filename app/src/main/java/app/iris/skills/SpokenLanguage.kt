package app.iris.skills

/** Which language a sentence is in, by its words, when it differs from the phone's language. Pure. */
object SpokenLanguage {
    private val german = setOf(
        "wie", "viel", "kosten", "ich", "mir", "mich", "mein", "meine", "meinen", "der", "die", "das", "nicht", "ist", "was", "wo", "wann", "bitte",
        "öffne", "suche", "zeig", "zeige", "spiel", "spiele", "ruf", "an", "und", "ein", "eine", "kein", "welche", "welcher", "heute", "morgen",
        "wetter", "wecker", "kalender", "liedtext", "übersetze", "nach", "für", "von", "auf", "mit", "wird", "gibt", "habe", "hast", "kannst", "erzähl",
        "erkenne", "lied", "starte", "aktuell", "wieviel", "warum", "wer", "wieso", "noch", "mal",
    )
    private val english = setOf(
        "the", "what", "whats", "is", "my", "open", "please", "how", "weather", "search", "for", "to", "me", "you", "do", "and", "of", "in", "on",
        "song", "start", "play", "call", "set", "alarm", "timer", "tell", "joke", "translate", "lyrics", "much", "many", "are", "this", "that", "why", "who",
    )

    fun detect(text: String, default: String): String {
        val words = text.lowercase().replace(Regex("[^\\p{L}' ]"), " ").split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return default
        val de = words.count { it in german } + (if (text.any { it in "äöüß" }) 2 else 0)
        val en = words.count { it in english }
        return when {
            de >= 2 && de > en -> "de"
            en >= 2 && en > de -> "en"
            // A short command with a single telling word and nothing of the other language ("Open WhatsApp", "Öffne Kamera").
            de == 1 && en == 0 && words.size <= 4 -> "de"
            en == 1 && de == 0 && words.size <= 4 -> "en"
            else -> default
        }
    }
}

/** "Open WhatsApp", "öffne die Kamera", "mach Untis auf". Pure: the app name, or null. */
object AppOpenCommands {
    private val patterns = listOf(
        Regex("(?iu)^(?:(?:please|bitte|uh|um|äh|ähm|hey)\\s+)*(?:open|launch|start|run|öffne|öffnen|starte|starten)\\s+(?:the |die |den |das |mal |meine |my )?(.+?)(?:\\s+app)?$"),
        Regex("(?iu)^(?:(?:bitte|mal)\\s+)*mach(?:e)?\\s+(?:die |den |das |mal )?(.+?)\\s+auf$"),
    )
    private val notApps = Regex("(?iu)\\b(?:timer|wecker|alarm|shazam|song|lied|lieder|musik|music|erkennung|recognition|taschenlampe|flashlight|wlan|wifi|bluetooth|einstellungen|settings|kalender|aufgabe|task)\\b")

    fun parse(raw: String): String? {
        val t = raw.trim().trimEnd('.', '?', '!')
        if (t.length > 80) return null
        val name = patterns.firstNotNullOfOrNull { it.find(t)?.groupValues?.get(1) }?.trim() ?: return null
        if (name.length < 2 || notApps.containsMatchIn(name)) return null
        return name
    }
}


/**
 * Takes the politeness and the stumbling out of a spoken sentence before it is understood: "Please show me the um the
 * text ..." becomes "show me the the text ...". Also fixes the recogniser's most common slip, "whether" for "weather".
 */
object Polite {
    private val lead = Regex("(?iu)^(?:(?:hey |hi |ok |okay |and |und |also |dann )?(?:iris[, ]+)?)(?:(?:please|bitte|could you|can you|would you|will you|kannst du|könntest du|koenntest du|würdest du|magst du|i want you to|i would like you to|ich möchte dass du|ich will dass du|ich möchte|ich will)\\s+)+")
    private val fillers = Regex("(?iu)\\b(?:um|uh|uhm|er|äh|ähm|ehm|also|mal eben)\\b[,]?\\s*")
    private val tail = Regex("(?iu)[\\s,]+(?:please|bitte|mal|doch|eben)$")

    fun clean(raw: String): String {
        var t = raw.trim()
        t = fillers.replace(t, "")
        t = lead.replace(t, "")
        t = tail.replace(t, "")
        // The recogniser hears "nein" for "neun" in a sum: only when the sentence is arithmetic.
        if (Regex("(?iu)\\b(?:plus|minus|mal|durch|geteilt|times|divided|multiplied)\\b").containsMatchIn(t)) t = Regex("(?iu)\\bnein\\b").replace(t, "neun")
        t = Regex("(?iu)^(?:feather|beather|ther|leather|vether|wether)(?= (?:the )?(?:next|this|today|tomorrow|week|weekend|in |for ))").replace(t, "weather")
        t = Regex("(?iu)^whether\\b").replace(t, "weather")
        t = Regex("(?iu)\\b(?:the )?whether (today|tomorrow|in|for|forecast)").replace(t) { "weather ${it.groupValues[1]}" }
        return t.trim().ifBlank { raw.trim() }
    }
}
