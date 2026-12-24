package app.iris.core

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalFormat
import app.iris.local.endsAt
import java.util.Locale

/**
 * The little the app still needs around the Rust core's entries: drawing them as a card, the shown name of a list, and the
 * words that back out of a question the app itself asked (the core has its own for its questions).
 */
object EntryCards {
    /** Reminders, timers, notes or list items as the chat card the app draws. */
    fun card(context: Context, entries: List<LocalEntry>, de: Boolean, collection: String = ""): ChatCard.LocalItems {
        fun say(a: String, b: String) = if (de) a else b
        val kind = entries.firstOrNull()?.kind ?: EntryKind.REMINDER
        val oneList = entries.map { it.collection }.distinct().singleOrNull()?.takeIf { kind == EntryKind.LIST_ITEM }
        val title = when (kind) {
            EntryKind.REMINDER -> if (entries.size == 1) say("Erinnerung", "Reminder") else say("Erinnerungen", "Reminders")
            EntryKind.TIMER -> "Timer"
            EntryKind.NOTE -> if (entries.size == 1) say("Notiz", "Note") else say("Notizen", "Notes")
            EntryKind.LIST_ITEM -> oneList ?: collection.ifBlank { say("Listen", "Lists") }
        }
        val locale = if (de) Locale.GERMAN else Locale.ENGLISH
        fun timeLabel(entry: LocalEntry): String = entry.dueAt?.let {
            LocalFormat.whenLabel(it, entry.zone, locale, timeFormatter = app.iris.skills.ClockFormat.formatter(context, locale))
        }.orEmpty()
        return ChatCard.LocalItems(title, entries.take(8).map {
            ChatCard.LocalItems.Item(it.id, it.title,
                listOf(if (oneList == null) it.collection else "", if (kind == EntryKind.TIMER) "" else timeLabel(it)).filter { s -> s.isNotBlank() }.joinToString(" · "),
                dueAt = if (kind == EntryKind.TIMER) it.endsAt() else null, startedAt = it.createdAt, done = !it.pending)
        }, (entries.size - 8).coerceAtLeast(0), kind.name)
    }

    /** "Einkaufsliste", "Einkauf", "einkaufen" are the list "Einkauf"; other names lose the word "Liste". */
    fun collectionName(raw: String): String {
        val stem = raw.trim().replace(Regex("(?iu)(?:liste| list)$"), "").trim().trimEnd('-', ' ')
        return when (stem.lowercase()) { "einkauf", "einkaufs", "einkaufen", "einkäufe" -> "Einkauf"; else -> stem }.take(100)
    }

    private const val CANCEL_CORE = "(?:abbrechen|abbruch|abbrechen bitte|stopp|stop|halt|cancel|never ?mind|vergiss es|vergiss das|vergiss es wieder|lass (?:es|das|gut sein|es gut sein)|schon gut|doch nicht|ist egal|egal|nein danke|schluss|hör auf|aufhören|mach nichts|nichts tun|brich (?:das )?(?:bitte )?ab|lass das(?: bitte)?(?: sein)?|nee lass mal|lass mal|nee doch nicht)"
    private val CANCEL = Regex("^(?:(?:ja|okay|ok|also|dann|gut|super|prima|nein|nee|danke|genau|so|jo|bitte|stopp|stop|halt) )*$CANCEL_CORE(?: (?:bitte|danke|jetzt|schon|so))*$")

    private val DISMISS = Regex("\\b(?:es reicht|reicht schon|vergiss|lass (?:es|das)|nicht mehr|nichts mehr|nicht nötig|never ?mind|forget it|no longer|not anymore|don't need|do not need|keinen? \\p{L}+ mehr)\\b")

    /** Backing out of an open question in a whole sentence ("Es reicht, ich brauche keinen Timer mehr"): never an answer to it. */
    fun isDismissal(text: String): Boolean {
        val t = text.lowercase().replace('’', '\'').replace(Regex("[^\\p{L}\\p{N}' ]"), " ").replace(Regex("\\s+"), " ").trim()
        return isCancelWord(text) || DISMISS.containsMatchIn(t)
    }

    /** Every way of backing out of a question the app asked (calendar drafts, choices, confirmations). */
    fun isCancelWord(text: String): Boolean =
        CANCEL.matches(text.lowercase().replace('’', '\'').replace(Regex("[^\\p{L}\\p{N}' ]"), " ").replace(Regex("\\s+"), " ").trim())
}
