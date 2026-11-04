package app.iris.skills

import java.util.Locale

/** "Liedtext von X" / "lyrics of X". Pure. */
object LyricsCommands {
    private val de = listOf(
        Regex("(?iu)^(?:zeig(?:e)? mir |gib mir |such(?:e)? |finde |lies mir )?(?:bitte )?(?:den |die )?(?:liedtext|songtext|lyrics)\\s+(?:von|zu|für|vom)\\s+(.+)$"),
        Regex("(?iu)^(?:wie (?:geht|lautet) )?(?:der )?(?:text|liedtext) (?:von|zu|vom) (.+)$"),
        Regex("(?iu)^(?:mir )?(?:die |den )?(?:songtexte?|liedtexte?|lyrics|texte?)\\s+(?:von|zu|vom|für)\\s+(?:dem )?(?:lied |song )?(.+?)(?:\\s+(?:geben|zeigen|anzeigen|sagen|vorlesen|finden))?$"),
        Regex("(?iu)^(?:liedtext|songtext|lyrics)\\s+(.+)$"),
    )
    private val en = listOf(
        Regex("(?iu)^(?:show me |get me |find |give me |what are )?(?:the )?lyrics\\s+(?:of|for|to|from)\\s+(.+)$"),
        Regex("(?iu)^lyrics\\s+(.+)$"),
        Regex("(?iu)^(?:show me|give me|get me|find|tell me)\\s+(?:the )+(?:text|words|lyrics)\\s+(?:of|to|for|from)\\s+(?:the )?(?:song |track )?(.+)$"),
        Regex("(?iu)^(?:what are the words|how does) (?:to )?(.+?) (?:go|lyrics)$"),
    )

    fun parse(raw: String, language: String): String? {
        val t = raw.trim().trimEnd('.', '?', '!')
        if (t.length > 120) return null
        val q = (if (language == "de") de else en).firstNotNullOfOrNull { it.find(t)?.groupValues?.get(1) }?.trim() ?: return null
        return q.takeIf { it.length in 2..100 }
    }
}

/** "Übersetze X ins Englische", "how do you say X in Spanish". Pure apart from reading language names from the JDK. */
object TranslationCommands {
    data class Request(val text: String, val target: String?)

    private val de = listOf(
        Regex("(?iu)^(?:übersetze|uebersetze|übersetz)(?: mir)?(?: bitte)?\\s+(.+?)\\s+(?:ins|in das|in die|in den|auf|nach|in)\\s+(\\p{L}+)$"),
        Regex("(?iu)^(?:wie sagt man|wie heißt|was heißt|wie sagt)\\s+(.+?)\\s+(?:auf|in|im)\\s+(\\p{L}+)$"),
        Regex("(?iu)^(?:übersetze|uebersetze|übersetz)(?: mir)?(?: bitte)?\\s+(.+)$"),
    )
    private val en = listOf(
        Regex("(?iu)^(?:please )?translate\\s+(.+?)\\s+(?:to|into|in)\\s+(\\p{L}+)$"),
        Regex("(?iu)^(?:how (?:do you|do i|can i) say|how to say|what is|what's|whats|what)\\s+(.+?)\\s+in\\s+(\\p{L}+)$"),
        Regex("(?iu)^(?:please )?translate\\s+(.+)$"),
    )

    fun parse(raw: String, language: String): Request? {
        val t = raw.trim().trimEnd('.', '?', '!')
        if (t.length > 300) return null
        for (re in (if (language == "de") de else en)) {
            val m = re.find(t) ?: continue
            val text = m.groupValues[1].trim().trim('"', '„', '“', '\'')
            if (text.isBlank()) continue
            val target = m.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
            if (target != null && languageCode(target) == null) continue // "...in der Schule" is not a language
            return Request(text, target)
        }
        return null
    }

    /** ISO code for a spoken language name in German or English ("englisch", "ins Englische", "Spanish"), or null. */
    fun languageCode(word: String): String? {
        val w = word.lowercase(Locale.ROOT)
        if (w.length < 4) return null
        return names.firstOrNull { (name, _) -> w == name || (name.length >= 4 && w.startsWith(name)) }?.second
    }

    private val names: List<Pair<String, String>> by lazy {
        buildList {
            for (l in Locale.getISOLanguages()) {
                for (display in listOf(Locale.GERMAN, Locale.ENGLISH)) {
                    val n = Locale.forLanguageTag(l).getDisplayLanguage(display).lowercase(Locale.ROOT)
                    if (n.isNotBlank() && n != l) add(n to l)
                }
            }
        }.sortedByDescending { it.first.length }
    }

    /** The name of [code] in the app's language, for the answer. */
    fun nameOf(code: String, de: Boolean): String = Locale.forLanguageTag(code).getDisplayLanguage(if (de) Locale.GERMAN else Locale.ENGLISH)
}
