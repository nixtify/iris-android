package app.iris.local

import org.stypox.dicio.iris.nlu.Normalizer

/** Explicit commands for additional device skills. Existing conversational routing remains in Assistant. */
sealed interface LocalCommand {
    data class Timer(val duration: String) : LocalCommand
    data class Timers(val cancel: Boolean) : LocalCommand
    /** [action]: pause, resume, restart or extend (then [duration] says by how much). */
    data class TimerControl(val action: String, val duration: String = "") : LocalCommand
    data class Remind(val title: String, val whenText: String?) : LocalCommand
    data class Read(val kind: EntryKind, val collection: String = "") : LocalCommand
    data class Note(val text: String) : LocalCommand
    data class AddItem(val collection: String, val text: String) : LocalCommand
    data class Delete(val kind: EntryKind, val text: String, val collection: String = "") : LocalCommand
    /** Ticking an entry off a list keeps it, struck through, until the list is tidied up. */
    data class Check(val text: String, val collection: String) : LocalCommand
    data class ClearList(val collection: String, val today: Boolean = false) : LocalCommand
    /** Ticking off every open entry of a list ([collection] blank: the only or the last list). */
    data class CheckAll(val collection: String, val today: Boolean = false) : LocalCommand
    /** "What do I have to do today?": today's reminders and what is still open on the lists. */
    data object Today : LocalCommand
    data class MoveReminder(val text: String, val whenText: String) : LocalCommand
    data class Stopwatch(val action: String) : LocalCommand
    data class Volume(val ring: Boolean, val value: Int?, val operation: String) : LocalCommand
    data class Brightness(val value: Int?, val operation: String) : LocalCommand
    data class Tone(val mode: String) : LocalCommand
    data class Media(val action: String) : LocalCommand
    data class Notifications(val app: String) : LocalCommand
    data class NotificationReply(val app: String, val message: String) : LocalCommand
    data class RepeatingAlarm(val whenText: String, val days: List<Int>) : LocalCommand
    data object DismissAlarm : LocalCommand
    data class Convert(val value: Double, val from: String, val to: String) : LocalCommand
    data class Search(val query: String) : LocalCommand
    data object Undo : LocalCommand
    data object Help : LocalCommand
    data object Cancel : LocalCommand
}

/**
 * Deprecated: the Rust core (core/, repository madebycli/iris-core) understands these sentences now and runs first. This grammar is only the
 * fallback while the core is switched off or cannot load, and is deleted once the core has run on phones (see core/docs/MIGRATION.md).
 * Do not add rules here: add a spec line and fix the core.
 */
object LocalCommands {
    private fun rx(s: String) = Regex(s, setOf(RegexOption.IGNORE_CASE))
    private fun clean(input: String): String = input.trim().trimEnd('.', '!', '?').trim().replace(rx("[, ]+bitte[, ]+"), " ").replace(rx("^(?:(?:äh+m*|ähm|öh|hmm+|uh+m*|um)[, ]+)+"), "").replace(rx("[, ]+(?:bitte|danke(?:schön)?|vielen dank|bitte schön)$"), "").let(::speechRepairs)
        .replace(rx("^(?:(?:hey |hallo )?iris[, ]+)?(?:(?:(?:ja|jo|okay|ok|also|na|dann|gut|genau|und|noch|bitte|please)[,.]? |ich (?:möchte|will|würde|hätte) (?:gern(?:e)? )?|(?:kannst|könntest|würdest|willst) du (?:mir )?(?:bitte )?|(?:could|can|would) you (?:please )?)+)?"), "")

    /** What speech recognition typically does to these commands: "hacke" for "hake", "einkaufs liste" for "Einkaufsliste". */
    /** A bare list name ("Einkaufsliste") reads that list; as the answer to "Which list?" it is just the name. */
    fun isBareListName(text: String): Boolean = rx("^(?:meine |die |unsere |alle )?\\p{L}*?s?listen?(?: bitte| anzeigen| vorlesen)?$").matches(clean(text))

    /** A [Check] or [Delete] guessed from a loose sentence: it is only ours when an entry of that name exists. */
    const val LOOSE = "\u0001"

    private fun speechRepairs(t: String): String = t
        .replace(rx("\\b(?:hacke|hacken|hack|hake|haken|hak)(?= (?:\\S+ ){0,6}ab$)"), "hake")
        .replace(rx("\\b(?:hacke|hacken|hack|haken)\\b(?= (?:alles|alle|die|meine|milch|brot))"), "hake")
        .replace(rx("\\b(?!(?:alles|des|uns|was|als|aus|ins|mans)\\b)(\\p{L}{3,}s) liste\\b"), "$1liste")
        .replace(rx("\\bhin zu\\b"), "hinzu").replace(rx("\\bhinzu fügen\\b"), "hinzufügen").replace(rx("\\bab haken\\b"), "abhaken")
        .replace(rx("\\bto do\\b"), "todo")
        .replace(rx("\\b(\\p{L}{3,})zettel\\b"), "$1liste")
        .replace(rx("\\b(?:meinem|meinen|dem|den) (?=\\p{L}*liste\\b)"), "meiner ")
        .replace(rx("\\bfuege\\b"), "füge").replace(rx("\\bloesche\\b"), "lösche").replace(rx("\\bkoenntest\\b"), "könntest").replace(rx("\\bfuer\\b"), "für")
        .replace(rx("^(setz|füg|schreib|pack|trag|notier)(?:t|st)\\b"), "$1e")

    /**
     * The title of an entry from what was said around it: "dass ich den Hund rausbringen muss" is "Hund rausbringen". Words that only
     * introduce or close the sentence ("daran", "dass ich", "muss", "nicht vergessen") and a leading article are not part of the title.
     */
    fun cleanTitle(raw: String): String {
        var t = raw.trim().trim('.', '!', '?', ',', ';', ':').trim()
        val lead = rx("^(?:(?:dass ich daran|dass ich|daran|dran|damit|dass|ich muss|ich soll|ich sollte|ich möchte|ich will|ich|um|an|für|zu|zum|zur|noch|bitte|mal|doch|auch|and|that i|to|about|for)[, ]+)+")
        val trail = rx("(?:[, ]+(?:muss|müsste|soll|sollte|will|möchte|werde|ich muss|ich soll|ich sollte|nicht vergessen|zu tun|zu machen|bitte|noch|mal|doch|auch|please|today|ein|an|hinzu|dazu))+$")
        var previous: String
        do { previous = t; t = t.replace(lead, "").replace(trail, "").trim() } while (t != previous)
        t = t.replace(rx("^(?:den|die|das|der|dem|einen|eine|ein|meinen|meine|mein|meinem|meiner|unsere|unseren|the|my|a|an) (?=\\S)"), "").trim()
        return t.replaceFirstChar(Char::titlecase)
    }

    private const val CANCEL_CORE = "(?:abbrechen|abbruch|abbrechen bitte|stopp|stop|halt|cancel|never ?mind|vergiss es|vergiss das|vergiss es wieder|lass (?:es|das|gut sein|es gut sein)|schon gut|doch nicht|ist egal|egal|nein danke|schluss|hör auf|aufhören|mach nichts|nichts tun|brich (?:das )?(?:bitte )?ab|lass das(?: bitte)?(?: sein)?|nee lass mal|lass mal|nee doch nicht)"
    private val CANCEL = Regex("^(?:(?:ja|okay|ok|also|dann|gut|super|prima|nein|nee|danke|genau|so|jo|bitte|stopp|stop|halt) )*$CANCEL_CORE(?: (?:bitte|danke|jetzt|schon|so))*$")
    /** Every way of backing out of whatever Iris just asked. */
    fun isCancelWord(text: String): Boolean = CANCEL.matches(normalizeSpeech(text))

    /** The list a sentence names ("Einkaufsliste", "Liste Spiele", "Einkaufszettel"), or "" when it names none. */
    fun listNameIn(text: String): String {
        val t = speechRepairs(text)
        val stop = setOf("meine", "meiner", "die", "der", "eine", "einer", "auf", "zur", "zu", "alle", "alles", "deine", "die")
        (rx("\\bliste (\\p{L}+)\\b").find(t)?.groupValues?.get(1))?.takeIf { it.lowercase() !in stop }?.let { return listName(it) }
        (rx("\\b(\\p{L}+?)s?liste\\b").find(t)?.groupValues?.get(1))?.takeIf { it.lowercase() !in stop }?.let { return listName(it) }
        return ""
    }

    /** What a sentence puts on a list or in a note, when its words are not a command the grammar knows: verbs, politeness and the list's name taken away. */
    fun entryFrom(text: String): String {
        var t = speechRepairs(clean(text))
        t = t.replace(rx("\\b(?:auf|zu|zur|in|an|von|aus) (?:die |der |den |dem |meine[rnm]? |unsere[rnm]? )?(?:\\p{L}*liste|liste \\p{L}+|\\p{L}*zettel|notizen?)\\b"), " ")
        t = t.replace(rx("\\b(?:füg\\w*|setz\\w*|schreib\\w*|pack\\w*|trag\\w*|tu|tue|nimm|notier\\w*|leg|lege|stell\\w*|mach\\w*|erstell\\w*|speicher\\w*|hinzufügen|hinzu|dazu|drauf|ein|auf|bitte|noch|und|ich|brauche|muss|möchte|will|kannst|du|mir|dir|mal|doch|auch|eine|einen|neue[nr]?|eintrag|notiz|liste|hey|ey|iris|dir|als|das|notieren|notiert|aufschreiben|aufzuschreiben|merken|speichern|etwas|irgendwas|was|add|put|please|new|note|to|my|the|on)\\b"), " ")
        return cleanTitle(t.replace(rx("[,:;]+"), " ").replace(rx("\\s+"), " "))
    }

    /** Two names of one list: "Einkauf", "Einkaufs" (from "Einkaufsliste") and "einkauf" are the same list. */
    fun sameList(a: String, b: String): Boolean {
        fun key(x: String) = collectionName(x).lowercase().trim().removeSuffix("s")
        return key(a) == key(b)
    }

    fun parse(raw: String): LocalCommand? {
        val t = clean(raw)
        if (t.length !in 1..1000) return null
        val n = Normalizer.normalize(t)
        if (isCancelWord(t)) return LocalCommand.Cancel
        if (rx("^(?:rückgängig|mach das rückgängig|undo|undo that)$").matches(t)) return LocalCommand.Undo
        if (rx("^(?:befehle|befehlsliste|zeig(?:e)? (?:mir )?(?:die )?befehle|commands|show commands)$").matches(t)) return LocalCommand.Help
        // Steering a timer comes before "timer <length>", which would take "pausieren" for a length.
        if (rx("^(?:(?:pausiere|pause|halte|stopp(?:e)? kurz) (?:den |meinen |the |my )?timer(?: an)?|(?:den |the )?timer (?:pausieren|anhalten|pause))$").matches(t)) return LocalCommand.TimerControl("pause")
        if (rx("^(?:setz(?:e)? (?:den |meinen )?timer fort|(?:den |the )?timer (?:fortsetzen|weiter|weiterlaufen lassen|weitermachen)|lass (?:den |meinen )?timer weiterlaufen|(?:resume|continue|unpause) (?:the |my )?timer)$").matches(t)) return LocalCommand.TimerControl("resume")
        if (rx("^(?:start(?:e)? (?:den |meinen )?timer (?:neu|nochmal|noch einmal|von vorn(?:e)?)|(?:den |the )?timer (?:neu starten|nochmal|neustarten|zurücksetzen)|setz(?:e)? (?:den |meinen )?timer zurück|(?:restart|reset) (?:the |my )?timer)$").matches(t)) return LocalCommand.TimerControl("restart")
        rx("^(?:verlänger(?:e)? (?:den |meinen )?timer um (.+)|(?:den )?timer um (.+) verlängern|(.+) (?:mehr|länger|dazu) (?:auf den|für den|beim) timer|add (.+) to (?:the |my )?timer|extend (?:the |my )?timer by (.+))$").matchEntire(t)?.let { m ->
            return LocalCommand.TimerControl("extend", m.groupValues.drop(1).first { it.isNotBlank() })
        }
        rx("^(?:(?:stell(?:e)?|setz(?:e)?|start(?:e)?|erstell(?:e)?|mach(?:e)?|leg(?:e)?|set|start|create|make) (?:mir )?(?:einen |den |meinen |a |the )?(?:neuen |new )?)?(?:ein(?:en?)? |den |meinen |a |the )?(?:neuen |new )?timer(?: (?:für|for|auf|von|mit|über))?(?: (.*))?$").matchEntire(t)?.let {
            // "einen Timer erstellen" names no length: the rest is only the verb, and Iris asks.
            return LocalCommand.Timer(it.groupValues[1].replace(rx("^(?:erstellen|stellen|starten|anlegen|machen|setzen|an)$"), "").replace(rx(" (?:stellen|starten|machen|setzen|erstellen|anlegen|bitte)$"), ""))
        }
        if (rx("^(?:wie lange läuft (?:mein |der )?timer noch|wie lange noch|welche timer laufen|timerstatus|show (?:my )?timers|how long is left on (?:my |the )?timer)$").matches(t)) return LocalCommand.Timers(false)
        if (rx("^(?:beende|stoppe|stop|cancel) (?:meinen |den |my |the )?timer$").matches(t)) return LocalCommand.Timers(true)
        if (rx("^(?:erinner(?:e)? mich|remind me)(?:\\s|$)").containsMatchIn(t)) return reminder(t)
        // "Vergiss nicht, Eier auf die Liste zu setzen": a list entry, not a reminder.
        rx("^vergiss nicht,? (.+?) (?:auf|zu|in) (?:die |meine |der |meiner )?(.*?)liste zu (?:setzen|schreiben|packen|tun|stellen|tragen)$").matchEntire(t)?.let { return LocalCommand.AddItem(it.groupValues[2].takeIf(String::isNotBlank)?.let(::listName).orEmpty(), it.groupValues[1]) }
        // "Sag mir um 16:30 Bescheid, dass ich den Hund rausbringen muss", "Ich muss um 17 Uhr zum Zahnarzt, sag mir Bescheid": reminders.
        rx("^(?:sag|gib) mir (?:um (.+?) )?bescheid(?:,? (?:dass ich|dass|wenn ich|damit ich))? (.+)$").matchEntire(t)?.let { return reminder("erinnere mich " + (it.groupValues[1].takeIf(String::isNotBlank)?.let { w -> "um $w " } ?: "") + it.groupValues[2]) }
        rx("^ich muss (.+?),? (?:sag|gib) mir (?:dann |rechtzeitig |davor )?bescheid$").matchEntire(t)?.let { return reminder("erinnere mich " + it.groupValues[1]) }
        app.iris.skills.ReminderTask.parse(t)?.let { old ->
            val parsed = reminder("remind me to ${old.title}")
            return parsed.copy(whenText = old.whenText ?: parsed.whenText)
        }
        // Naming only the kind of entry starts the questions: what, then when.
        if (rx("^(?:(?:erstell(?:e)?|mach(?:e)?|leg(?:e)?|schreib(?:e)?|create|make|add) (?:mir )?)?(?:eine |a )?(?:neue |new )?(?:erinnerung|reminder|aufgabe|task|todo)(?: (?:erstellen|anlegen|machen|an|hinzufügen))?$").matches(t)) return LocalCommand.Remind("", null)
        if (rx("^(?:notiere|notiz|take a note|note|(?:(?:erstell(?:e)?|mach(?:e)?|leg(?:e)?|schreib(?:e)?|create|make|add) (?:mir )?)?(?:eine |a )?(?:neue |new )?(?:notiz|note)(?: (?:erstellen|anlegen|machen|an|schreiben|hinzufügen))?)$").matches(t)) return LocalCommand.Note("")
        // "Notiere Milch auf der Einkaufsliste" is a list entry, not a note.
        rx("^notier(?:e)?(?: dir| mir)? (.+?) (?:auf|zu|in) (?:die |meine |der |meiner )?(.*?)liste$").matchEntire(t)?.let { return LocalCommand.AddItem(it.groupValues[2].takeIf(String::isNotBlank)?.let(::listName).orEmpty(), it.groupValues[1]) }
        rx("^(?:notiere|notier|schreib(?:e)? (?:eine )?notiz|notiz|take a note|note)(?: dir| mir)?(?:\\s*:\\s*|\\s+)(.+)$").matchEntire(t)?.let { return LocalCommand.Note(it.groupValues[1]) }
        if (rx("^(?:(?:zeig(?:e)?|lies|liste) (?:mir )?(?:meine |die )?|show (?:my )?|read (?:my )?)?(?:erinnerungen|reminders)$").matches(t)) return LocalCommand.Read(EntryKind.REMINDER)
        if (rx("^(?:(?:zeig(?:e)?|lies|liste) (?:mir )?(?:meine |die )?|show (?:my )?|read (?:my )?)?(?:notizen|notes)$").matches(t)) return LocalCommand.Read(EntryKind.NOTE)
        // A new entry with its list but nothing to put on it yet ("einen Eintrag für Einkaufen hinzufügen"): Iris asks what.
        rx("^(?:(?:füg(?:e)?|erstell(?:e)?|mach(?:e)?|leg(?:e)?|schreib(?:e)?|add|create|make) (?:mir )?)?(?:einen |an? )(?:neuen |new )?(?:eintrag|punkt|listeneintrag|entry|item)(?: (?:für|auf|zu|zur|in|to|on|for) (?:meine[rn]? |die |der |den |my |the )?(.+?))?(?: (?:hinzu|an|ein|dazu|hinzufügen|anlegen|erstellen|eintragen|machen))?$").matchEntire(t)?.let {
            return LocalCommand.AddItem(it.groupValues[1].takeIf(String::isNotBlank)?.let(::listName).orEmpty(), "")
        }
        if (rx("^(?:(?:erstell(?:e)?|mach(?:e)?|leg(?:e)?|create|make) (?:mir )?(?:eine |a )?(?:neue |new )?|(?:eine )?neue |(?:a )?new )(?:liste|list)(?: (?:erstellen|anlegen|machen|an))?$|^eine liste (?:erstellen|anlegen|machen)$").matches(t)) return LocalCommand.AddItem("", "")
        rx("^(?:füg(?:e)?|setz(?:e)?|schreib(?:e)?|pack(?:e)?|tu(?:e)?|trag(?:e)?|nimm|put) (.+?) (?:auf|zu|zur|in|an|on) (?:meine[rn]? |die |der |den |dem |my |the )?(.*?)(?:liste| list)(?: (?:hinzu|dazu|ein|auf|drauf))?$").matchEntire(t)?.let { return LocalCommand.AddItem(it.groupValues[2].takeIf(String::isNotBlank)?.let(::listName).orEmpty(), it.groupValues[1]) }
        // After "kannst du …" the verb stands at the end: "Milch zur Einkaufsliste hinzufügen".
        rx("^(.+?) (?:auf|zu|zur|in|an) (?:meine[rn]? |die |der |den |dem )?(.*?)liste (?:hinzufügen|dazutun|setzen|schreiben|packen|eintragen|tun|aufnehmen)$").matchEntire(t)?.let { return LocalCommand.AddItem(it.groupValues[2].takeIf(String::isNotBlank)?.let(::listName).orEmpty(), it.groupValues[1]) }
        rx("^add (.+?) to (?:my |the )?(.+?)(?: list)?$").matchEntire(t)?.let { return LocalCommand.AddItem(listName(it.groupValues[2]), it.groupValues[1]) }
        rx("^(?:zeig(?:e)?|lies) (?:mir )?(?:meine |die )?(.+?)(?:liste| list)(?: vor)?$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, listName(it.groupValues[1])) }
        rx("^what is on (?:my |the )?(.+?) list$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, listName(it.groupValues[1])) }
        if (rx("^was (?:muss|soll|sollte) ich (?:heute|noch heute|heute noch)(?: noch| alles)? (?:tun|machen|erledigen)$|^was habe ich heute (?:noch )?(?:zu tun|zu erledigen|vor)$|^was (?:ist|steht) (?:heute )?noch (?:an|offen)$").matches(t)) return LocalCommand.Today
        // "Hake alle Einträge von heute ab", "Lösche alle Einträge von heute": the entries made today, on every list.
        if (rx("^hak(?:e)? (?:alles|alle(?: einträge| punkte)?) von heute ab$|^(?:alle einträge|alles) von heute abhaken$").matches(t)) return LocalCommand.CheckAll("", today = true)
        if (rx("^(?:lösche|entferne|leere)(?: mir)? (?:alles|alle(?: einträge| punkte)?) von heute$").matches(t)) return LocalCommand.ClearList("", today = true)
        // "Ich habe die Milch gekauft / meine Hausaufgaben schon erledigt, hake sie ab": said as news, meant as ticking off.
        rx("^ich habe (?:meine |die |den |das |schon |bereits )*(.+?) (?:schon |bereits |jetzt )?(?:erledigt|gemacht|gekauft|abgehakt)(?:[, ]+(?:bitte )?hak(?:e)? (?:es|sie|ihn|das) (?:bitte )?ab)?$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1].replace(rx("\\s+für heute$"), ""), LOOSE) }
        // "Hake, bitte, lösche alles auf der Liste Einkauf ab" (speech mixes the two): everything on the list is ticked off.
        rx("^hak(?:e)?\\b.*\\b(?:alles|alle(?: einträge| punkte)?|die liste)\\b.*\\bab$").matchEntire(t)?.let { return LocalCommand.CheckAll(rx("\\bliste (\\p{L}+)\\b").find(t)?.groupValues?.get(1)?.let(::listName) ?: rx("(\\p{L}+?)(?:s)?liste\\b").find(t)?.groupValues?.get(1)?.let(::listName).orEmpty()) }
        rx("^hak(?:e)? (?:die |meine |unsere )?(\\p{L}*?)s?liste (?:komplett |ganz )?ab$").matchEntire(t)?.let { return LocalCommand.CheckAll(it.groupValues[1].takeIf(String::isNotBlank)?.let(::listName).orEmpty()) }
        rx("^hak(?:e)? (?:die |meine |unsere )?liste (\\p{L}+) (?:komplett |ganz )?ab$").matchEntire(t)?.let { return LocalCommand.CheckAll(listName(it.groupValues[1])) }
        // "Hake Milch auf der Liste Einkauf ab": the list's name follows the word "Liste".
        rx("^hak(?:e)? (.+?) (?:auf|von|in) (?:meiner |der |die )?liste (\\p{L}+) ab$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], listName(it.groupValues[2])) }
        rx("^(?:lösche|entferne|streiche|leere|räume)(?: mir)? (?:alles|alle(?: einträge| punkte)?|sämtliche einträge)(?: (?:auf|von|in|aus) (?:der |meiner |die |meine |den )?(?:liste |einkaufsliste )?(.*?))?(?: liste)?(?: (?:weg|raus|aus))?$").matchEntire(t)?.let { return LocalCommand.ClearList(listName(it.groupValues[1])) }
        rx("^(?:alles|alle einträge|alle punkte) (?:auf|von|in|aus) (?:der |meiner |die )?(?:liste )?(.*?)(?: liste)? (?:löschen|entfernen|streichen|leeren)$").matchEntire(t)?.let { return LocalCommand.ClearList(listName(it.groupValues[1])) }
        // A list's name alone reads it; "Liste" alone reads them all.
        rx("^(?:meine |die |unsere )?(\\p{L}+?)s?liste(?: bitte| anzeigen| vorlesen)?$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, listName(it.groupValues[1])) }
        if (rx("^(?:meine |die |alle |unsere )?listen?(?: bitte| anzeigen)?$").matches(t)) return LocalCommand.Read(EntryKind.LIST_ITEM, "")
        // "Auf meiner Einkaufsliste fehlt noch Käse"
        rx("^auf (?:meiner |der |die |unserer )?(.*?)liste (?:fehlt|fehlen)(?: noch| auch)? (.+)$").matchEntire(t)?.let { return LocalCommand.AddItem(it.groupValues[1].takeIf(String::isNotBlank)?.let(::listName).orEmpty(), it.groupValues[2]) }
        // Notes in other words.
        if (rx("^(?:meine |die |alle )?notizen? (?:sehen|lesen|ansehen|anschauen|vorlesen|anzeigen)$").matches(t)) return LocalCommand.Read(EntryKind.NOTE)
        if (rx("^ich (?:möchte|will|würde gern(?:e)?|muss) (?:mir )?(?:meine |die )?notizen? (?:sehen|lesen|ansehen|anschauen|vorlesen)$|^zeig(?:e)? mir (?:was|alles was) ich (?:mir )?(?:notiert|aufgeschrieben) habe$").matches(t)) return LocalCommand.Read(EntryKind.NOTE)
        if (rx("^ich (?:möchte|will|würde gern(?:e)?|muss) (?:mir )?(?:etwas|was|eine notiz|noch etwas)? ?(?:notieren|aufschreiben|aufnotieren|machen|schreiben)$|^ich (?:möchte|will) (?:mir )?eine notiz (?:machen|schreiben|anlegen)$").matches(t)) return LocalCommand.Note("")
        rx("^(?:leg(?:e)?|lege) (?:mir )?(?:eine |a )?(?:neue )?notiz an[: ]+(.+)$").matchEntire(t)?.let { return LocalCommand.Note(it.groupValues[1].trim()) }
        rx("^schreib(?:e)? (?:das|es) auf[: ]+(.+)$").matchEntire(t)?.let { return LocalCommand.Note(it.groupValues[1].trim()) }
        // More ways to ask, as people say them.
        rx("^(?:setz(?:e)?|füg(?:e)?|schreib(?:e)?|pack(?:e)?|tu(?:e)?|trag(?:e)?) (?:bitte )?(?:auf|zu|in) (?:die |meine |der |meiner )?(.*?)liste[: ]+(.+)$").matchEntire(t)?.let { return LocalCommand.AddItem(it.groupValues[1].takeIf(String::isNotBlank)?.let(::listName).orEmpty(), it.groupValues[2]) }
        rx("^füg(?:e)? (?:der |meiner |die |zur )(.*?)liste (.+?)(?: (?:hinzu|dazu))$").matchEntire(t)?.let { return LocalCommand.AddItem(it.groupValues[1].takeIf(String::isNotBlank)?.let(::listName).orEmpty(), it.groupValues[2]) }
        rx("^(?:zur|auf die|zu meiner|auf meine) (.*?)liste (?:hinzufügen|setzen|schreiben|packen|eintragen) (.+)$").matchEntire(t)?.let { return LocalCommand.AddItem(it.groupValues[1].takeIf(String::isNotBlank)?.let(::listName).orEmpty(), it.groupValues[2]) }
        rx("^(.+?) (\\p{L}+?)liste (?:hinzufügen|dazu|dazusetzen)$").matchEntire(t)?.let { return LocalCommand.AddItem(listName(it.groupValues[2]), it.groupValues[1]) }
        // A named list and nothing else: "Käse auf die Einkaufsliste".
        rx("^(?!(?:was|wie|wann|wer|wo|welche|warum|zeig|lies|hake|lösche|entferne|streich)\\b)(.+?) (?:auf|zu|zur) (?:meine[rn]? |die |der )?(\\p{L}{3,}?)liste(?: (?:bitte|hinzu))?$").matchEntire(t)?.let { return LocalCommand.AddItem(listName(it.groupValues[2]), it.groupValues[1]) }
        // What to buy, read from the list.
        if (rx("^was (?:muss|soll|will|möchte) ich (?:noch |alles )?(?:einkaufen|kaufen)$|^was brauche ich (?:noch )?(?:zum|beim) einkaufen$|^was fehlt (?:noch )?(?:auf|bei|in) (?:der |meiner )?(?:einkaufsliste|liste einkauf)$|^was (?:muss|soll) ich (?:noch )?mitbringen$").matches(t)) return LocalCommand.Read(EntryKind.LIST_ITEM, "Einkauf")
        if (rx("^(?:und )?was steht (?:noch |sonst noch |jetzt |da )?(?:drauf|darauf|da drauf|dort|da)$").matches(t)) return LocalCommand.Read(EntryKind.LIST_ITEM, "\u0000recent")
        if (rx("^(?:welche|was für) listen (?:habe|hab) ich$|^(?:zeig|lies) (?:mir )?(?:alle )?(?:meine )?listen(?: vor)?$").matches(t)) return LocalCommand.Read(EntryKind.LIST_ITEM, "")
        if (rx("^(?:lies|zeig(?:e)?) (?:mir )?(?:meine |die )?notizen(?: vor)?$|^was steht in (?:meinen|den) notizen$|^was habe ich (?:mir )?notiert$|^welche notizen habe ich$").matches(t)) return LocalCommand.Read(EntryKind.NOTE)
        if (rx("^(?:lies|zeig(?:e)?) (?:mir )?(?:meine |die )?erinnerungen(?: vor)?$|^(?:welche|was für|wie viele) erinnerungen (?:habe|hab) ich(?: (?:heute|morgen|noch|jetzt|alles))*$|^habe ich erinnerungen$").matches(t)) return LocalCommand.Read(EntryKind.REMINDER)
        // Said as news: "Milch ist erledigt", "Milch habe ich gekauft".
        rx("^(?:die |den |das )?(.+?) (?:ist|sind) (?:schon |bereits |jetzt )?(?:erledigt|gekauft|abgehakt|fertig)$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], LOOSE) }
        rx("^(?:die |den |das )?(.+?) (?:habe|hab) ich (?:schon |bereits |jetzt )?(?:gekauft|erledigt|gemacht)$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], LOOSE) }
        rx("^alles (?:von|auf|in) (?:der |meiner )?(.*?)liste abhaken$").matchEntire(t)?.let { return LocalCommand.CheckAll(it.groupValues[1].takeIf(String::isNotBlank)?.let(::listName).orEmpty()) }
        // A note: "Notiere dir …", "Schreib auf: …", "Füge eine Notiz hinzu".
        rx("^(?:notier(?:e)?|speicher(?:e)?)(?: dir| mir)?(?: (?:die |eine )?notiz)?[: ]+(.+)$").matchEntire(t)?.let { return LocalCommand.Note(it.groupValues[1].trim()) }
        rx("^schreib(?:e)? (?:mir |dir )?auf[: ]+(.+)$").matchEntire(t)?.let { return LocalCommand.Note(it.groupValues[1].trim()) }
        if (rx("^(?:füg(?:e)?|leg(?:e)?|mach(?:e)?) (?:mir )?(?:eine |a )?(?:neue )?(?:notiz|erinnerung|aufgabe)(?: (?:hinzu|an|dazu))?$").matches(t)) return if (t.contains("notiz", true)) LocalCommand.Note("") else LocalCommand.Remind("", null)
        // The list's name after the word: "Packe Milch auf die Liste Einkauf", "Füge Hose zur Liste Kleidung hinzu".
        rx("^(?:füg(?:e)?|setz(?:e)?|schreib(?:e)?|pack(?:e)?|tu(?:e)?|trag(?:e)?|nimm|put) (.+?) (?:auf|zu|zur|in|an|on) (?:meine[rn]? |die |der |den |dem )?liste (\\p{L}+?)(?: (?:hinzu|dazu|ein|drauf|auf))?$").matchEntire(t)?.let { return LocalCommand.AddItem(listName(it.groupValues[2]), it.groupValues[1]) }
        rx("^(.+?) (?:auf|zu|zur|in|an) (?:meine[rn]? |die |der |den |dem )?liste (\\p{L}+?) (?:hinzufügen|dazutun|setzen|schreiben|packen|eintragen|tun|aufnehmen)$").matchEntire(t)?.let { return LocalCommand.AddItem(listName(it.groupValues[2]), it.groupValues[1]) }
        // Taking something off: "Streiche Milch von der Liste Einkauf", "Milch von der Einkaufsliste löschen".
        rx("^(?:entferne|streich(?:e)?|lösche|lösch|nimm) (?!(?:alles|alle[ns]?|sämtliche)\\b)(.+?) (?:von|aus|auf|in) (?:meiner |der |die )?liste (\\p{L}+)$").matchEntire(t)?.let { return LocalCommand.Delete(EntryKind.LIST_ITEM, it.groupValues[1], listName(it.groupValues[2])) }
        rx("^(?!(?:alles|alle[ns]?)\\b)(.+?) (?:von|aus|auf) (?:meiner |der |die )?(.*?)liste (?:löschen|entfernen|streichen)$").matchEntire(t)?.let { return LocalCommand.Delete(EntryKind.LIST_ITEM, it.groupValues[1], it.groupValues[2].takeIf(String::isNotBlank)?.let(::listName).orEmpty()) }
        // "Alles abhaken" and "Milch abhaken": the verb at the end.
        if (rx("^(?:hake )?(?:alles|alle(?: einträge| punkte)?) (?:ab|abhaken)$|^alles abhaken$").matches(t)) return LocalCommand.CheckAll("")
        rx("^(?!(?:alles|alle)\\b)(.+?) abhaken$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], LOOSE) }
        rx("^hak(?:e)? (.+?) (?:auf|von|in) (?:meiner |der )?(.+?)(?:liste| list) ab$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], listName(it.groupValues[2])) }
        rx("^(?:check|tick) off (.+?) (?:on|from) (?:my |the )?(.+?)(?: list)?$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], listName(it.groupValues[2])) }
        rx("^hak(?:e)? (.+?) ab$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], "") }
        rx("^(?:check|tick) off (.+)$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], "") }
        rx("^(?:show|read) (?:my |the )?(.+?) list$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, listName(it.groupValues[1])) }
        rx("^(?:entferne|streich(?:e)?|lösche|nimm) (?!(?:alles|alle[ns]?|sämtliche)\\b)(.+?) (?:von|aus) (?:meiner |der )?(.+?)(?:liste| list)$").matchEntire(t)?.let { return LocalCommand.Delete(EntryKind.LIST_ITEM, it.groupValues[1], listName(it.groupValues[2])) }
        rx("^remove (.+?) from (?:my |the )?(.+?)(?: list)?$").matchEntire(t)?.let { return LocalCommand.Delete(EntryKind.LIST_ITEM, it.groupValues[1], listName(it.groupValues[2])) }
        // Emptying a whole list is asked back before it happens; a single entry never matches here.
        rx("^(?:leere|lösche) (?:meine |die )?(\\S+?)(?:liste| list)$").matchEntire(t)?.let { return LocalCommand.ClearList(listName(it.groupValues[1])) }
        rx("^(?:clear|empty) (?:my |the )?(\\S+) list$").matchEntire(t)?.let { return LocalCommand.ClearList(listName(it.groupValues[1])) }
        rx("^(?:lösche|entferne|delete|remove) (?:die |the )?(erinnerung|reminder|notiz|note) (.+)$").matchEntire(t)?.let {
            return LocalCommand.Delete(if (it.groupValues[1].lowercase() in setOf("erinnerung", "reminder")) EntryKind.REMINDER else EntryKind.NOTE, it.groupValues[2])
        }
        rx("^(?:verschiebe|ändere|reschedule|move) (?:die |the )?(?:erinnerung|reminder) (.+?) (?:auf|to) (.+)$").matchEntire(t)?.let { return LocalCommand.MoveReminder(it.groupValues[1], it.groupValues[2]) }
        rx("^(?:(start(?:e)?|stopp(?:e)?|stop|pause|pausiere|reset|setz(?:e) zurück|lies|read|show|zeig(?:e)?) (?:die |the )?)?(?:stoppuhr|stopwatch)(?: (starten|stoppen|zurücksetzen|ablesen))?$").matchEntire(t)?.let {
            val a = it.groupValues[1].ifBlank { it.groupValues[2] }.lowercase()
            return LocalCommand.Stopwatch(when { a.startsWith("start") -> "start"; a.startsWith("stop") || a in setOf("pause", "pausiere") -> "stop"; a.contains("reset") || a.contains("zurück") -> "reset"; else -> "read" })
        }
        // A device setting is only handled when its entire argument is recognised.
        rx("^(?:(?:setz(?:e)?|stell(?:e)?|mach(?:e)?|set|turn) (?:die |the )?)?(klingellautstärke|medienlautstärke|lautstärke|ring volume|media volume|volume)(?: (?:auf|to))? (.+)$").matchEntire(n)?.let {
            val spec = level(it.groupValues[2]) ?: return null
            return LocalCommand.Volume(it.groupValues[1].startsWith("klingel") || it.groupValues[1].startsWith("ring"), spec.first, spec.second)
        }
        rx("^(?:mach(?:e)? (?:es )?|turn (?:it )?)?(lauter|leiser|louder|quieter)$").matchEntire(n)?.let { return LocalCommand.Volume(false, null, if (it.groupValues[1] in setOf("lauter", "louder")) "up" else "down") }
        rx("^(?:(?:setz(?:e)?|stell(?:e)?|set) (?:die |the )?)?(?:helligkeit|brightness)(?: (?:auf|to))? (.+)$").matchEntire(n)?.let {
            val spec = if (it.groupValues[1] in setOf("automatisch", "automatic", "auto")) null to "auto" else level(it.groupValues[1]) ?: return null
            return LocalCommand.Brightness(spec.first, spec.second)
        }
        rx("^(?:mach(?:e)? (?:es )?)?(heller|dunkler|brighter|dimmer)$").matchEntire(n)?.let { return LocalCommand.Brightness(null, if (it.groupValues[1] in setOf("heller", "brighter")) "up" else "down") }
        rx("^(?:(?:aktiviere|schalte|activate|turn) )?(?:nicht stören|do not disturb|dnd)(?: (an|ein|aus|on|off))?$").matchEntire(n)?.let { return LocalCommand.Tone(if (it.groupValues[1] in setOf("aus", "off")) "dnd_off" else "dnd_on") }
        rx("^(?:(?:stell(?:e)?|schalte|set|turn) (?:das handy |das telefon |phone )?(?:auf )?)?(lautlos|vibration|vibrieren|klingeln|silent|vibrate|ring)(?: (?:an|ein|on))?$").matchEntire(n)?.let {
            return LocalCommand.Tone(when (it.groupValues[1]) { "lautlos", "silent" -> "silent"; "vibration", "vibrieren", "vibrate" -> "vibrate"; else -> "ring" })
        }
        if (rx("^(?:was läuft(?: gerade)?|was spielt(?: gerade)?|what is playing|what is playing right now)$").matches(t)) return LocalCommand.Media("info")
        rx("^(?:lies (?:mir )?(?:meine |die )?(?:benachrichtigungen|nachrichten)(?: von (.+?))?(?: vor)?|read (?:my )?(?:notifications|messages)(?: from (.+))?)$").matchEntire(t)?.let { return LocalCommand.Notifications(it.groupValues[1].ifBlank { it.groupValues[2] }) }
        rx("^(?:antworte (?:auf|bei)|reply to) (.+?) (?:mit|with) (.+)$").matchEntire(t)?.let { return LocalCommand.NotificationReply(it.groupValues[1], it.groupValues[2]) }
        if (rx("^(?:verwirf|beende|dismiss|stop) (?:den |the )?(?:nächsten |next )?(?:wecker|alarm)$").matches(t)) return LocalCommand.DismissAlarm
        rx("^(?:weck(?:e)? mich|stell(?:e)? (?:einen )?wecker|set (?:an )?alarm) (.+)$").matchEntire(n)?.let {
            var w = it.groupValues[1]
            val days = when {
                rx("\\b(?:werktags|weekdays)\\b").containsMatchIn(w) -> listOf(2,3,4,5,6)
                rx("\\b(?:täglich|jeden tag|daily|every day)\\b").containsMatchIn(w) -> (1..7).toList()
                else -> emptyList()
            }
            if (days.isNotEmpty()) { w = w.replace(rx("\\b(?:werktags|weekdays|täglich|jeden tag|daily|every day)\\b"), "").trim(); return LocalCommand.RepeatingAlarm(w, days) }
        }
        val conversion = Normalizer.normalize(t.replace(Regex("(?<!\\p{L})-(?=\\d)"), "negative ").replace(Regex("(?<=\\d),(?=\\d)"), ".")
            .replace("km/h", "kilometerprostunde", true).replace("m/s", "meterprosekunde", true)
            .replace("°C", "celsius", true).replace("°F", "fahrenheit", true).replace("°K", "kelvin", true))
        rx("^(?:(?:rechne|convert|wie viel sind|wie viel ist|how much is) )?((?:(?:negative|minus) )?\\d+(?:[.]\\d+)?) (?:grad )?(\\p{L}+) (?:in|to) (?:grad )?(\\p{L}+)(?: um)?$").matchEntire(conversion)?.let {
            return LocalCommand.Convert(it.groupValues[1].replace("negative ", "-").replace("minus ", "-").toDouble(), it.groupValues[2], it.groupValues[3])
        }


        // ---- Spoken the way people speak: what the strict patterns above did not take, judged by their key words. ----
        val question = rx("^(?:was|wie|wann|wer|wo|welche[rsmn]?|warum|wieso|zeig|lies|what|which|when|who|where|how|show|read)\\b")
        // "Was steht (alles) auf der Liste Einkauf?", "Was steht auf meiner Einkaufsliste?"
        rx("^was (?:steht|ist|habe ich|hab ich|gibt es) (?:(?:alles|eigentlich|denn|noch|so|überhaupt) )*(?:auf|in|bei) (?:meiner |der |meinen |unserer )?(.*?)liste(?: (?:für |von |zum |zur |namens )?(.+))?$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, (it.groupValues[1].ifBlank { it.groupValues[2] }).takeIf(String::isNotBlank)?.let(::listName).orEmpty()) }
        rx("^(?:zeig(?:e)?|lies|gib) (?:mir )?(?:meine |die |unsere )?liste (?:für |von |zum |zur |namens )?(.+?)(?: (?:an|vor|aus))?$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, listName(it.groupValues[1])) }
        if (rx("^(?:zeig(?:e)?|lies) (?:mir )?(?:meine |die |unsere )?(?:liste|listen)(?: (?:an|vor))?$").matches(t)) return LocalCommand.Read(EntryKind.LIST_ITEM, "")
        // Notes: "füge zu meinen Notizen hinzu Milch kaufen", "füge Milch kaufen zu meinen Notizen hinzu", "schreib in meine Notizen ...".
        rx("^(?:füg(?:e)?|schreib(?:e)?|setz(?:e)?|tu(?:e)?|pack(?:e)?|notier(?:e)?|speicher(?:e)?|trag(?:e)?|add|put) (?:(.+?) )?(?:zu|in|auf|bei|to|in) (?:meinen |meine |den |die |my |the )?(?:notizen|notiz|notes?)(?: (?:hinzu|dazu|ein|auf|drauf))?(?:[: ]+(.+))?$").matchEntire(t)?.let {
            return LocalCommand.Note((it.groupValues[1].ifBlank { it.groupValues[2] }).trim())
        }
        rx("^(?:mach(?:e)?|erstell(?:e)?|schreib(?:e)?|leg(?:e)?) (?:mir )?(?:eine |a )?(?:neue |new )?notiz(?: (?:zu|über|dass|:))? (.+)$").matchEntire(t)?.let { return LocalCommand.Note(it.groupValues[1].trim()) }
        // A reminder asked for in any way: "stell mir eine Erinnerung für 16:30 Hund rausbringen", "ja, stelle mir eine Erinnerung oder erinnere mich an morgen 19:30 Uhr Döner essen gehen".
        if (rx("\\b(?:erinner(?:e|st|n|t)?|erinnerung|aufgabe|reminder|remind)\\b").containsMatchIn(t) && !question.containsMatchIn(t) && !rx("^(?:lösch|entfern|delete|remove|verschieb|änder|reschedule|move|streich|alle )").containsMatchIn(t)) {
            val body = rx("^(?:ich (?:möchte|will|würde gern(?:e)?|will gern(?:e)?) )?(.+?) erinnert werden$").matchEntire(t)?.groupValues?.get(1)
                ?: rx("^.*?\\bmich (.+?) erinnern$").matchEntire(t)?.groupValues?.get(1)
                ?: rx("^.*\\berinner(?:e|st|n)? (?:mich|mir)\\b\\s*").replaceFirst(t, "").takeIf { it.length < t.length }
                ?: rx("^.*\\baufgabe\\b(?: (?:erstellen|anlegen|machen|stellen|setzen|hinzufügen|eintragen))?\\s*").replaceFirst(t, "").takeIf { it.length < t.length && it.isNotBlank() }
                ?: rx("^.*\\berinnerung\\b(?: (?:erstellen|anlegen|machen|stellen|setzen|hinzufügen|eintragen))?\\s*").replaceFirst(t, "").takeIf { it.length < t.length }
                ?: rx("^.*\\bremind(?:er)?\\b(?: me)?\\s*").replaceFirst(t, "")
            return reminder("erinnere mich " + body.trim().trimStart(',', ':', ' '))
        }
        // "Lösche Milch": an entry of any list, when the sentence names nothing else it could mean.
        rx("^(?:lösche|entferne|streiche|streich|lösch|nimm) (?!(?:alles|alle[ns]?|sämtliche|meine|meinen|mein|diese[nrsm]?|jede[nrsm]?)\\b)(\\S+(?: \\S+){0,2})$").matchEntire(t)?.let {
            if (!rx("\\b(?:timer|wecker|alarm|nachricht|nachrichten|app|bild|foto|datei|kontakt|erinnerung|notiz|stoppuhr|liste)\\b").containsMatchIn(it.groupValues[1])) return LocalCommand.Delete(EntryKind.LIST_ITEM, it.groupValues[1], LOOSE)
        }
        rx("^(?:suche im web nach|suche im internet nach|search the web for) (.+)$").matchEntire(t)?.let { return LocalCommand.Search(it.groupValues[1]) }
        return null
    }

    fun normalizeSpeech(text: String) = text.lowercase().replace('’', '\'').replace('`', '\'').replace(Regex("[^\\p{L}\\p{N}' ]"), " ").replace(Regex("\\s+"), " ").trim()
    private val CORE = "(?:(?:das )?(?:war'?s|war es|wars|reicht(?: (?:mir|schon|jetzt|so|erstmal|erst mal))*|ist (?:alles|gut(?: so)?|genug|erledigt))|genug|fertig|stopp?|halt|aus|ende|schluss|pfui|nein|nö|nee|nichts(?: mehr| weiter| sonst)?|nix(?: mehr)?|sonst nichts|mehr nicht|keine?s?|kein(?:en?)? name[n]?|ohne(?: name[n]?)?|passt|egal|vielen dank|danke(?:schön)?|bin (?:zufrieden|fertig|durch)|ich bin (?:zufrieden|fertig|durch)|(?:es )?ist gut(?: so)?|gut so|hör auf|aufhören|lass gut sein|that'?s (?:all|it)|that is (?:all|it)|done|enough|no thanks?|nothing(?: else)?|never ?mind|i'?m (?:done|fine|good)|all good|thanks?(?: you)?|no name|none|skip)"
    private val ENDING = Regex("^(?:(?:ja|okay|ok|also|dann|gut|super|prima|nein|danke|genau|so|jo) )*$CORE(?: (?:danke|bitte|jetzt|schon|so|mir|damit|vielen dank|das war's|das wars|erstmal))*$")
    /** "That is all", "never mind", "stop", "that is enough": ends a run of follow-up questions without cancelling what was already done. */
    fun isEnding(text: String): Boolean = normalizeSpeech(text).let { ENDING.matches(it) || CANCEL.matches(it) }
    private val QUESTION_START = Regex("(?iu)^(?:was|wie|wann|wer|wo|welche[rsmn]?|warum|wieso|zeig|lies|kannst|könntest|würdest|mach|stell|erinner|ruf|öffne|starte|what|which|when|who|where|how|show|read|can|could)\\b")
    fun looksLikeASentence(text: String): Boolean = QUESTION_START.containsMatchIn(text.trim()) || text.trim().split(Regex("\\s+")).size > 9


    fun collectionName(raw: String): String {
        val stem = raw.trim().replace(rx("(?:liste| list)$"), "").trim().trimEnd('-', ' ')
        return when (stem.lowercase()) { "einkauf", "einkaufs", "einkaufen", "einkäufe" -> "Einkauf"; else -> stem }.take(100)
    }

    /** "etwas", "einen Eintrag": words that stand for an entry without naming one. */
    private val placeholder = rx("^(?:etwas|was|irgendwas|irgendetwas|(?:einen |ein )?(?:eintrag|punkt|ding|sache)|something|an? (?:item|entry|thing))$")

    /**
     * The single things in what was said for a list: "16 Brötchen, 13 Waffeln und 4 Döner" are three entries. A word
     * that names nothing ("etwas") leaves the list empty, so that Iris asks what is meant.
     */
    fun items(raw: String): List<String> = stripEntryFillers(raw.trim()).split(rx("\\s*(?:,|;|\\n|\\s(?:und|sowie|and|plus)\\s)\\s*"))
        .map { it.trim().trim('.', '!', '?').trim() }
        .map { stripEntryFillers(it) }
        .filter { it.isNotEmpty() && !placeholder.matches(it) }
        .map { it.replaceFirstChar(Char::titlecase) }
    /** "ja und noch Döner auf die Liste" is the entry "Döner": spoken glue before and after is not part of it. */
    private fun stripEntryFillers(piece: String): String = piece
        .replace(rx("^(?:(?:ja|jo|und|noch|dann|auch|außerdem|bitte|dazu|ok|okay|also|mal|doch|einfach|gerne|gern|setz(?:e)?|schreib(?:e)?|füg(?:e)?|pack(?:e)?|tu(?:e)?|trag(?:e)?|ich brauche|brauche|put|add) )+"), "")
        .replace(rx(" (?:(?:auf|zu|zur|in) (?:meine[rn]? |die |der |den |unsere )?(?:\\S+?)?liste)?(?: (?:hinzu|dazu|drauf|ein|bitte|noch))*$"), "")
        .trim()
    private fun listName(s: String) = collectionName(s).ifBlank { "Einkauf" }
    private fun level(raw: String): Pair<Int?, String>? {
        val s = raw.trim()
        if (s in setOf("lauter", "heller", "hoch", "up", "louder", "brighter")) return null to "up"
        if (s in setOf("leiser", "dunkler", "runter", "down", "quieter", "dimmer")) return null to "down"
        if (s in setOf("maximal", "maximum", "max")) return 100 to "set"
        if (s in setOf("minimal", "minimum", "min", "stumm", "mute")) return 0 to "set"
        val value = rx("^(\\d{1,3})(?: (?:prozent|percent))?$").matchEntire(s)?.groupValues?.get(1)?.toInt() ?: return null
        return value.takeIf { it in 0..100 }?.let { it to "set" }
    }
    private fun reminder(t: String): LocalCommand.Remind {
        val body = t.replace(rx("^(?:erinner(?:e)? mich|remind me)\\s*"), "")
        // "morgen 19:30 Uhr Döner essen gehen", "16:30 Hund rausbringen": the time first, then what.
        rx("^((?:(?:heute|morgen|übermorgen|today|tomorrow) )?(?:(?:um|at|gegen) )?\\d{1,2}(?:[:.]\\d{2})?(?: uhr| o'clock| ?[ap]m)?)[,:\\s]+(?!uhr\\b|\\d)(\\S.*)$").matchEntire(body.replace(rx("^(?:daran,?|dran,?|an|für|for|to|about|of)\\s+"), ""))?.let {
            if (ReminderTime.parse(it.groupValues[1]) != null && ReminderTime.parse(it.groupValues[2]) == null) return LocalCommand.Remind(cleanTitle(it.groupValues[2]), it.groupValues[1].trim())
        }
        if (ReminderTime.parse(body) != null) return LocalCommand.Remind("", body)
        // Time first: "morgen um acht an …", "in ten minutes to …".
        rx("^(.+?)\\s+(?:daran,?|dran,?|an|to|about)\\s+(.+)$").matchEntire(body)?.let {
            if (rx("^(?:in|am|um|morgen|heute|übermorgen|täglich|werktags|jeden|on|at|tomorrow|today|every|daily|weekdays)\\b").containsMatchIn(it.groupValues[1]))
                return LocalCommand.Remind(cleanTitle(it.groupValues[2]), it.groupValues[1].trim())
        }
        val title = body.replace(rx("^(?:daran,?|dran,?|an|für|for|to|about|of)\\s+"), "").trim()
        val markers = rx("\\b(?:in|am|um|morgen|heute|übermorgen|täglich|werktags|wöchentlich|jeden tag|on|at|tomorrow|today|every day|daily|weekdays|weekly)\\b").findAll(title).filter { it.range.first > 0 }.toList()
        // A preposition inside the title ("meeting in Berlin") is not a time separator.
        for (m in markers) {
            val time = title.substring(m.range.first).trim()
            if (ReminderTime.parse(time) != null) return LocalCommand.Remind(cleanTitle(title.substring(0, m.range.first)), time)
        }
        for (m in markers) {
            val time = title.substring(m.range.first).trim()
            if (rx("^(?:um|morgen|heute|übermorgen|täglich|werktags|wöchentlich|at|tomorrow|today|daily|weekdays|weekly|in (?:\\d|einer? |zwei |drei |vier |fünf |one |two |three |five ))").containsMatchIn(time))
                return LocalCommand.Remind(cleanTitle(title.substring(0, m.range.first)), time)
        }
        // The time may stand in the middle: "den Hund um halb fünf rauszubringen", "Wäsche in 20 Minuten aufhängen".
        val inside = rx("\\b(?:(?:heute|morgen|übermorgen|am \\p{L}+)(?: (?:früh|morgens|vormittags|mittags|nachmittags|abends|nachts))? )?(?:um|gegen) (?:halb |viertel nach |viertel vor |dreiviertel )?[\\p{L}\\d:.]+(?: uhr(?: \\d{1,2}| (?:fünfzehn|dreißig|fünfundvierzig))?)?|\\bin (?:\\d+|\\p{L}+) (?:minuten|stunden|sekunden|tagen|wochen)\\b").findAll(title).toList()
        for (m in inside) {
            val time = m.value
            if (ReminderTime.parse(time) != null) return LocalCommand.Remind(cleanTitle((title.substring(0, m.range.first) + " " + title.substring(m.range.last + 1)).replace(rx("\\s+"), " ")), time)
        }
        return LocalCommand.Remind(cleanTitle(title), null)
    }

    /**
     * Which of the four own features a sentence is about, by its key words alone. The Brain was trained before notes and lists existed
     * and mixes them up with memory, alarms and the anime tracker; this lets the assistant catch those mix-ups. Null: none of them.
     */
    fun guessKind(text: String): String? {
        val t = normalizeSpeech(text)
        if (rx("\\b(?:wecker|alarm|folge|folgen|anime|musik|song|lied|playlist|kontakt|kontakte|termin|termine|kalender|stundenplan|hausaufgaben?)\\b").containsMatchIn(t)) return null
        return when {
            rx("\\bnotiz(?:en)?\\b|\\bnotier\\w*|\\baufschreib\\w*|\\baufgeschrieben\\b").containsMatchIn(t) -> "note"
            rx("\\b\\p{L}*(?:liste|listen|zettel)\\b").containsMatchIn(t) -> "list"
            rx("\\bbescheid\\b|\\berinner\\w*").containsMatchIn(t) -> "reminder"
            else -> null
        }
    }
}
