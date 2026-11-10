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
    data class ClearList(val collection: String) : LocalCommand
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

object LocalCommands {
    private fun rx(s: String) = Regex(s, setOf(RegexOption.IGNORE_CASE))
    private fun clean(input: String): String = input.trim().trimEnd('.', '!', '?').trim()
        .replace(rx("^(?:(?:hey |hallo )?iris[, ]+)?(?:(?:bitte|please) |kannst du (?:mir )?(?:bitte )?|könntest du (?:mir )?(?:bitte )?|could you (?:please )?|can you (?:please )?)*"), "")

    fun parse(raw: String): LocalCommand? {
        val t = clean(raw)
        if (t.length !in 1..1000) return null
        val n = Normalizer.normalize(t)
        if (rx("^(?:abbrechen|abbruch|stopp|cancel|never mind)$").matches(t)) return LocalCommand.Cancel
        if (rx("^(?:rückgängig|mach das rückgängig|undo|undo that)$").matches(t)) return LocalCommand.Undo
        if (rx("^(?:befehle|befehlsliste|zeig(?:e)? (?:mir )?(?:die )?befehle|commands|show commands)$").matches(t)) return LocalCommand.Help
        // Steering a timer comes before "timer <length>", which would take "pausieren" for a length.
        if (rx("^(?:(?:pausiere|pause|halte|stopp(?:e)? kurz) (?:den |meinen |the |my )?timer(?: an)?|(?:den |the )?timer (?:pausieren|anhalten|pause))$").matches(t)) return LocalCommand.TimerControl("pause")
        if (rx("^(?:setz(?:e)? (?:den |meinen )?timer fort|(?:den |the )?timer (?:fortsetzen|weiter|weiterlaufen lassen|weitermachen)|lass (?:den |meinen )?timer weiterlaufen|(?:resume|continue|unpause) (?:the |my )?timer)$").matches(t)) return LocalCommand.TimerControl("resume")
        if (rx("^(?:start(?:e)? (?:den |meinen )?timer (?:neu|nochmal|noch einmal|von vorn(?:e)?)|(?:den |the )?timer (?:neu starten|nochmal|neustarten|zurücksetzen)|setz(?:e)? (?:den |meinen )?timer zurück|(?:restart|reset) (?:the |my )?timer)$").matches(t)) return LocalCommand.TimerControl("restart")
        rx("^(?:verlänger(?:e)? (?:den |meinen )?timer um (.+)|(?:den )?timer um (.+) verlängern|(.+) (?:mehr|länger|dazu) (?:auf den|für den|beim) timer|add (.+) to (?:the |my )?timer|extend (?:the |my )?timer by (.+))$").matchEntire(t)?.let { m ->
            return LocalCommand.TimerControl("extend", m.groupValues.drop(1).first { it.isNotBlank() })
        }
        rx("^(?:(?:stell(?:e)?|setz(?:e)?|start(?:e)?|set|start) (?:einen |a )?)?timer(?: (?:für|for|auf))?(?: (.*))?$").matchEntire(t)?.let { return LocalCommand.Timer(it.groupValues[1]) }
        if (rx("^(?:wie lange läuft (?:mein |der )?timer noch|wie lange noch|welche timer laufen|timerstatus|show (?:my )?timers|how long is left on (?:my |the )?timer)$").matches(t)) return LocalCommand.Timers(false)
        if (rx("^(?:beende|stoppe|stop|cancel) (?:meinen |den |my |the )?timer$").matches(t)) return LocalCommand.Timers(true)
        if (rx("^(?:erinner(?:e)? mich|remind me)(?:\\s|$)").containsMatchIn(t)) return reminder(t)
        app.iris.skills.ReminderTask.parse(t)?.let { old ->
            val parsed = reminder("remind me to ${old.title}")
            return parsed.copy(whenText = old.whenText ?: parsed.whenText)
        }
        if (rx("^(?:notiere|notiz|take a note|note)$").matches(t)) return LocalCommand.Note("")
        rx("^(?:notiere|notier|schreib(?:e)? (?:eine )?notiz|notiz|take a note|note)(?:\\s*:\\s*|\\s+)(.+)$").matchEntire(t)?.let { return LocalCommand.Note(it.groupValues[1]) }
        if (rx("^(?:(?:zeig(?:e)?|lies|liste) (?:mir )?(?:meine |die )?|show (?:my )?|read (?:my )?)?(?:erinnerungen|reminders)$").matches(t)) return LocalCommand.Read(EntryKind.REMINDER)
        if (rx("^(?:(?:zeig(?:e)?|lies|liste) (?:mir )?(?:meine |die )?|show (?:my )?|read (?:my )?)?(?:notizen|notes)$").matches(t)) return LocalCommand.Read(EntryKind.NOTE)
        rx("^(?:setz(?:e)?|schreib(?:e)?|pack(?:e)?) (.+?) auf (?:meine |die )?(.+?)(?:liste| list)$").matchEntire(t)?.let { return LocalCommand.AddItem(listName(it.groupValues[2]), it.groupValues[1]) }
        rx("^add (.+?) to (?:my |the )?(.+?)(?: list)?$").matchEntire(t)?.let { return LocalCommand.AddItem(listName(it.groupValues[2]), it.groupValues[1]) }
        rx("^(?:zeig(?:e)?|lies) (?:mir )?(?:meine |die )?(.+?)(?:liste| list)(?: vor)?$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, listName(it.groupValues[1])) }
        rx("^was steht auf (?:meiner |der )?(.+?)(?:liste| list)$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, listName(it.groupValues[1])) }
        rx("^what is on (?:my |the )?(.+?) list$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, listName(it.groupValues[1])) }
        rx("^hak(?:e)? (.+?) (?:auf|von|in) (?:meiner |der )?(.+?)(?:liste| list) ab$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], listName(it.groupValues[2])) }
        rx("^(?:check|tick) off (.+?) (?:on|from) (?:my |the )?(.+?)(?: list)?$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], listName(it.groupValues[2])) }
        rx("^hak(?:e)? (.+?) ab$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], "") }
        rx("^(?:check|tick) off (.+)$").matchEntire(t)?.let { return LocalCommand.Check(it.groupValues[1], "") }
        rx("^(?:show|read) (?:my |the )?(.+?) list$").matchEntire(t)?.let { return LocalCommand.Read(EntryKind.LIST_ITEM, listName(it.groupValues[1])) }
        rx("^(?:entferne|streich(?:e)?|lösche) (.+?) (?:von|aus) (?:meiner |der )?(.+?)(?:liste| list)$").matchEntire(t)?.let { return LocalCommand.Delete(EntryKind.LIST_ITEM, it.groupValues[1], listName(it.groupValues[2])) }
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

        rx("^(?:suche im web nach|suche im internet nach|search the web for) (.+)$").matchEntire(t)?.let { return LocalCommand.Search(it.groupValues[1]) }
        return null
    }

    fun collectionName(raw: String): String {
        val stem = raw.trim().replace(rx("(?:liste| list)$"), "").trim().trimEnd('-', ' ')
        return when (stem.lowercase()) { "einkauf", "einkaufs" -> "Einkauf"; else -> stem }.take(100)
    }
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
        if (ReminderTime.parse(body) != null) return LocalCommand.Remind("", body)
        // Time first: "morgen um acht an …", "in ten minutes to …".
        rx("^(.+?)\\s+(?:daran,?|dran,?|an|to|about)\\s+(.+)$").matchEntire(body)?.let {
            if (rx("^(?:in|am|um|morgen|heute|übermorgen|täglich|werktags|jeden|on|at|tomorrow|today|every|daily|weekdays)\\b").containsMatchIn(it.groupValues[1]))
                return LocalCommand.Remind(it.groupValues[2].trim(), it.groupValues[1].trim())
        }
        val title = body.replace(rx("^(?:daran,?|dran,?|an|to|about|of)\\s+"), "").trim()
        val markers = rx("\\b(?:in|am|um|morgen|heute|übermorgen|täglich|werktags|wöchentlich|jeden tag|on|at|tomorrow|today|every day|daily|weekdays|weekly)\\b").findAll(title).filter { it.range.first > 0 }.toList()
        // A preposition inside the title ("meeting in Berlin") is not a time separator.
        for (m in markers) {
            val time = title.substring(m.range.first).trim()
            if (ReminderTime.parse(time) != null) return LocalCommand.Remind(title.substring(0, m.range.first).trim().trimEnd(','), time)
        }
        for (m in markers) {
            val time = title.substring(m.range.first).trim()
            if (rx("^(?:um|morgen|heute|übermorgen|täglich|werktags|wöchentlich|at|tomorrow|today|daily|weekdays|weekly|in (?:\\d|einer? |zwei |drei |vier |fünf |one |two |three |five ))").containsMatchIn(time))
                return LocalCommand.Remind(title.substring(0, m.range.first).trim().trimEnd(','), time)
        }
        return LocalCommand.Remind(title, null)
    }
}
