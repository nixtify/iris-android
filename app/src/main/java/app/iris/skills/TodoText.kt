package app.iris.skills

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** An open to-do on the user's task server. */
data class ServerTask(val title: String, val due: LocalDate?)

/** To-dos as iCalendar text (RFC 5545), and how they come out of a CalDAV server's XML answer. Pure text, no network. */
object TodoText {
    private const val MAX_TITLE = 300

    /** Shortened first: cut afterwards, the text could end in the middle of an escaped character. */
    fun escape(title: String): String = buildString {
        val short = title.replace("\r", "").take(MAX_TITLE).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
        for (c in short) when (c) {
            '\\', ';', ',' -> append('\\').append(c)
            '\n' -> append("\\n")
            else -> append(c)
        }
    }

    /** In one pass from left to right: replacing one kind after the other takes the end of an escaped `\` for the start of a line break. */
    fun unescape(value: String): String = buildString {
        var i = 0
        while (i < value.length) {
            val c = value[i++]
            if (c != '\\' || i == value.length) append(c)
            else when (val escaped = value[i++]) { 'n', 'N' -> append('\n'); else -> append(escaped) }
        }
    }

    private val entity = Regex("&(?:#(\\d{1,7})|#x([0-9a-fA-F]{1,6})|(amp|lt|gt|quot|apos));")
    private val named = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'")

    private fun plain(xml: String): String = entity.replace(xml) { m ->
        val (decimal, hex, name) = m.destructured
        val code = decimal.toIntOrNull() ?: hex.toIntOrNull(16)
        named[name] ?: code?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) } ?: m.value
    }

    /** The to-dos with a title in a REPORT's [xml]. What a to-do contains itself, like the text of its alarm, is not the to-do's. */
    fun parse(xml: String, zone: ZoneId = ZoneId.systemDefault()): List<ServerTask> {
        val tasks = mutableListOf<ServerTask>()
        var inside = false; var nested = 0; var title = ""; var due: LocalDate? = null
        // a long line goes on in the next one, which then begins with a blank
        for (line in plain(xml).replace(Regex("\\r?\\n[ \\t]"), "").lineSequence().map { it.trimEnd('\r') }) when {
            line.endsWith("BEGIN:VTODO") -> { inside = true; nested = 0; title = ""; due = null }
            !inside -> Unit
            line.startsWith("BEGIN:") -> nested++
            line.startsWith("END:VTODO") -> { inside = false; if (title.isNotBlank()) tasks += ServerTask(title, due) }
            line.startsWith("END:") -> nested--
            nested == 0 -> when (line.takeWhile { it != ':' && it != ';' }) {
                "SUMMARY" -> title = unescape(value(line)).replace('\n', ' ').trim()
                "DUE" -> due = day(value(line), zone)
            }
        }
        return tasks
    }

    /** What follows the first colon that is not part of a quoted parameter. */
    private fun value(line: String): String {
        var quoted = false
        line.forEachIndexed { i, c -> if (c == '"') quoted = !quoted else if (c == ':' && !quoted) return line.substring(i + 1) }
        return ""
    }

    private val moment = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

    /** `20261224`, `20261224T100000` or the same with a `Z` for UTC. */
    private fun day(value: String, zone: ZoneId): LocalDate? = runCatching {
        if (value.endsWith("Z")) LocalDateTime.parse(value, moment).atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDate()
        else LocalDate.parse(value.take(8), DateTimeFormatter.BASIC_ISO_DATE)
    }.getOrNull()
}
