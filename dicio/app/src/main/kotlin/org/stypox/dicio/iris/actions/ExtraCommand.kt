package org.stypox.dicio.iris.actions

import org.stypox.dicio.iris.dialogue.DialogReply

enum class ExtraKind(val skillId: String) { CALCULATE("calculator"), SEARCH("search"), WEBSITE("open"), MUSIC("media"), MEDIA("media"), BATTERY("device"), NOTIFICATIONS("notify") }
data class ExtraCommand(val kind: ExtraKind, val text: String = "", val provider: SearchProvider? = null)
object ExtraCommandParser {
    fun parse(raw: String, language: String): ExtraCommand? {
        if (language !in setOf("de","en") || raw.length > 1024) return null
        val t=DialogReply.normalize(raw)
        if (t in setOf("wie viel akku habe ich", "wie viel prozent akku hat mein handy noch", "wie viel akku hat mein handy", "akkustand", "akku", "battery", "battery level", "how much battery do i have", "what is my battery level")) return ExtraCommand(ExtraKind.BATTERY)
        val media = mapOf("pause" to "pause", "pausiere" to "pause", "musik pausieren" to "pause", "pausiere die musik" to "pause", "pause music" to "pause", "stop music" to "pause",
            "weiter" to "play", "musik fortsetzen" to "play", "resume music" to "play", "continue music" to "play",
            "nächstes lied" to "next", "nächster titel" to "next", "spiele das nächste lied" to "next", "skip" to "next", "next song" to "next", "play the next song" to "next",
            "voriges lied" to "previous", "vorheriges lied" to "previous", "previous song" to "previous", "spiel weiter" to "play", "spiele weiter" to "play", "mach die musik aus" to "pause", "halte die musik an" to "pause", "stoppe die wiedergabe" to "pause", "setze die wiedergabe fort" to "play", "resume playback" to "play", "stop playback" to "pause", "what is playing" to "query", "welches lied läuft" to "query", "was läuft gerade" to "query")
        media[t]?.let { return ExtraCommand(ExtraKind.MEDIA,it) }
        val query=org.stypox.dicio.iris.nlu.nluRegex("^(?:wie heißt|wie heisst|welches|welcher|welchen|was|what|which|who)\\b").containsMatchIn(t)
        val track=org.stypox.dicio.iris.nlu.nluRegex("\\b(?:lied|song|titel|track|musik|music)\\b").containsMatchIn(t)
        val playback=org.stypox.dicio.iris.nlu.nluRegex("\\b(?:aktuell|aktuelle|aktuellen|gerade|läuft|laufende|laufenden|spielt|gespielt|höre|playing|currently|listening)\\b").containsMatchIn(t)
        if(query && track && playback)return ExtraCommand(ExtraKind.MEDIA,"query")
        Regex("^(?:(?:spiele?|play) )?(?:(?:das|den|die|the) )?(nächste[rns]?|vorherige[rns]?|vorige[rns]?|next|previous|last) (?:lied|titel|song|track)$").matchEntire(t)?.let { m ->
            val next=m.groupValues[1].startsWith("nächste") || m.groupValues[1]=="next"
            return ExtraCommand(ExtraKind.MEDIA,if(next)"next" else "previous")
        }
        val engines=SearchProvider.entries.joinToString("|") { Regex.escape(it.label) }
        Regex("(?i)^(?:suche|such|search)(?:\\s+(?:mit|bei|with|on)\\s+($engines))?(?:\\s+(?:nach|for))?\\s+(.+)$").matchEntire(raw.trim().trimEnd('?'))?.let { m ->
            var query=m.groupValues[2];var engine=SearchProvider.find(m.groupValues[1])
            Regex("(?i)^(.+?)\\s+(?:mit|bei|with|on)\\s+($engines)$").matchEntire(query)?.let { end -> query=end.groupValues[1];engine=SearchProvider.find(end.groupValues[2]) }
            return ExtraCommand(ExtraKind.SEARCH,query,engine)
        }
        Regex("(?i)^(?:öffne|öffnen|open)\\s+(?:die\\s+webseite\\s+|webseite\\s+|website\\s+)?(.+)$").matchEntire(raw.trim())?.let { m ->
            val target=m.groupValues[1].trim()
            if (target.contains("://") || Regex("^[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+(?:[/:?#].*)?$").matches(target)) return ExtraCommand(ExtraKind.WEBSITE,target)
        }
        Regex("(?i)^(?:spiele?|play)\\s+(.+)$").matchEntire(raw.trim())?.let { m ->
            if (t.contains("erkenn") || t.contains("recogniz")) return null
            return ExtraCommand(ExtraKind.MUSIC,m.groupValues[1].takeUnless { DialogReply.normalize(it) in setOf("musik","music","the music","meine musik","my music") }.orEmpty())
        }
        if (Regex("(?i)^(?:berechne|rechne|calculate)\\b").containsMatchIn(raw) ||
            Regex("[0-9]").containsMatchIn(org.stypox.dicio.iris.nlu.Normalizer.normalize(raw)) &&
            SpokenCalculator.calculate(raw,java.util.Locale.forLanguageTag(language)) != null) return ExtraCommand(ExtraKind.CALCULATE,raw)
        Regex("(?i)^(?:lies|lese|zeig|zeige|read|show)(?:\\s+mir)?(?:\\s+meine|\\s+my)?\\s+(.+?)?\\s*(?:benachrichtigungen|notifications)(?:\\s+(?:von|from)\\s+(.+))?[.!?]*$").matchEntire(raw.trim())?.let { m ->
            val app=m.groupValues[2].ifBlank { m.groupValues[1] }.trim()
            if (app.isNotBlank()) return ExtraCommand(ExtraKind.NOTIFICATIONS,app)
        }
        return null
    }
}
