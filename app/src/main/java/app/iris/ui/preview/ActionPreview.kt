package app.iris.ui.preview

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.LabelOff
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PlaylistRemove
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.ui.graphics.vector.ImageVector
import app.iris.agent.AgentResult
import app.iris.agent.AgentTexts
import app.iris.agent.AgentTimes
import app.iris.capabilities.objects
import app.iris.draft.DraftConflicts
import app.iris.local.LocalFormat
import app.iris.skills.TrackerContract
import app.iris.skills.localized
import com.anisync.android.R
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** What the panel shows of an action: built from the arguments the core checked and will use, never from what the model wrote. */
internal data class ActionPreview(val icon: ImageVector, val title: String, val pending: String, val lines: List<Line>, /** Set for a whole rebuild, which is shown as a list of changes and not as [lines]. */ val draft: DraftSummary? = null) {
    sealed interface Line
    /** What the action is about, in full: the message, the name of the appointment. */
    data class Subject(val text: String) : Line
    data class Field(val name: String, val value: String) : Line
    /** What the user should know before saying yes. [short]: for the strip, where it has to be said as well. */
    data class Note(val text: String, val short: String = text) : Line

    /** The values in one line, for the strip, where only the title has room beside them. */
    val brief: String = draft?.symbols ?: lines.mapNotNull { when (it) { is Subject -> it.text; is Field -> it.value; is Note -> null } }.joinToString(" · ")

    /** The notes, for the strip: there is a ✓ beside them too. */
    val notes: String = lines.filterIsInstance<Note>().joinToString(" ") { it.short }
}

/**
 * The one place that puts actions into words for the panel. No value gets lost: what an action's entry here does not take is shown by
 * its name, and an action without an entry shows all of its arguments that way. In the language of the app, not of the request.
 */
internal class ActionPreviews(private val context: Context) {
    private val german = context.resources.configuration.locales[0].language == "de"
    private val locale: Locale = if (german) Locale.GERMAN else Locale.ENGLISH
    private val strings = context.localized(locale)
    private val times = AgentTimes(context, strings, locale)
    private val texts = AgentTexts(context, locale.language)
    private fun say(id: Int, vararg args: Any): String = strings.getString(id, *args)

    fun knows(action: String): Boolean = action in OWN

    fun of(question: AgentResult.Question, conflicts: DraftConflicts? = null): ActionPreview = DraftSummary.of(strings, question, conflicts)?.let { rebuild(question, it) } ?: Taken(question).run {
        val own = OWN[question.action]
        if (own != null) own() else field(R.string.preview_field_action, question.action)
        rest()
        question.consent?.let {
            note(say(if (question.action == "lyrics.show") R.string.preview_lyrics_goes_to else R.string.preview_goes_to, it))
            note(say(R.string.preview_consent_kept), short = say(R.string.preview_consent_kept_short))
        }
        ActionPreview(icon, title, say(if (question.consent != null) R.string.preview_not_sent else pending), lines)
    }

    private fun rebuild(question: AgentResult.Question, summary: DraftSummary) =
        ActionPreview(Icons.AutoMirrored.Outlined.DriveFileMove, DraftSummary.title(strings, question.args), DraftSummary.pending(strings, question.args), emptyList(), summary)

    /** Takes the arguments one after the other, so that it is known which ones nobody took. */
    private inner class Taken(question: AgentResult.Question) {
        val args: JSONObject = question.args
        private val left = args.keys().asSequence().filterNot(args::isNull).toMutableList()
        val lines = mutableListOf<ActionPreview.Line>()
        var icon: ImageVector = Icons.Outlined.TaskAlt
        var title: String = say(R.string.preview_title_other)
        var pending: Int = when (question.risk) { "send" -> R.string.preview_not_sent; "delete" -> R.string.preview_not_deleted; else -> R.string.preview_not_done }

        fun head(icon: ImageVector, title: Int, vararg names: Any) { this.icon = icon; this.title = say(title, *names) }

        /** The value of [name], or null when there is none. From here on it counts as shown. */
        fun take(name: String): String? { left -= name; return args.opt(name)?.takeUnless { args.isNull(name) }?.let(::words)?.ifBlank { null } }
        fun subject(name: String) { take(name)?.let { lines += ActionPreview.Subject(it) } }
        fun field(label: Int, value: String?) { value?.let { lines += ActionPreview.Field(say(label), it) } }
        fun note(text: String, short: String = text) { lines += ActionPreview.Note(text, short) }

        /** An [id] only tells apart what already has a name; without one it is all there is to show. */
        fun id(named: Boolean) { val id = take("id"); if (!named) field(R.string.preview_field_id, id) }
        fun rest() { left.toList().forEach { name -> take(name)?.let { lines += ActionPreview.Field(name.replace('_', ' '), it) } } }

        private fun words(value: Any): String = when (value) {
            is Boolean -> say(if (value) R.string.preview_yes else R.string.preview_no)
            is JSONArray -> List(value.length()) { words(value.get(it)) }.joinToString(", ")
            else -> value.toString()
        }

        fun alarm() {
            val ringing = take("ringing") != null && args.optBoolean("ringing")
            // they only say why the next alarm is not known, which the note says in words
            listOf("next", "other_app", "app_unknown", "hidden_by_timer").forEach(::take)
            val time = take("time"); val at = take("at")
            head(Icons.Outlined.AlarmOff, if (ringing || time != null) R.string.preview_title_alarm else R.string.preview_title_alarm_next)
            pending = R.string.preview_not_done
            if (ringing) field(R.string.preview_field_when, say(R.string.preview_rings_now))
            field(R.string.preview_field_when, at?.let(times::moment))
            if (at == null || at.substringAfter('T') != time) field(R.string.preview_field_time, time?.let(times::time))
            texts.otherAlarm(args)?.let(::note)
        }

        fun reminder() {
            head(Icons.Outlined.NotificationsOff, R.string.preview_title_reminder_delete)
            id(named = !args.isNull("title"))
            subject("title")
            field(R.string.preview_field_when, take("at")?.let(times::moment))
            field(R.string.preview_field_repeat, take("repeat")?.let { LocalFormat.repeatLabel(it, german).ifBlank { it } })
            val days = args.optJSONArray("days")?.let { days -> List(days.length()) { weekday(days.optString(it)) }.joinToString(", ") }
            take("days")?.let { field(R.string.preview_field_repeat, days ?: it) }
        }

        fun noteDelete() {
            head(Icons.Outlined.StickyNote2, R.string.preview_title_note_delete)
            id(named = !args.isNull("title"))
            val title = take("title"); val begins = take("text")
            title?.let { lines += ActionPreview.Subject(it) }
            field(R.string.preview_field_folder, take("folder"))
            field(R.string.preview_field_text, begins?.takeIf { it != title })
        }

        fun sectionDelete() {
            head(Icons.Outlined.PlaylistRemove, R.string.preview_title_section_delete); subject("section")
            field(R.string.preview_field_list, take("list"))
            take("items_stay")
            if (args.optInt("items_stay") > 0) note(say(R.string.agent_items_stay))
        }

        fun itemsDelete() {
            head(Icons.Outlined.RemoveDone, R.string.preview_title_items_delete)
            val titles = args.optJSONArray("items")?.let { items -> List(items.length()) { words(items.get(it)) } }
            val named = take("items"); val ids = take("ids")
            (titles ?: listOfNotNull(named)).forEach { lines += ActionPreview.Subject(it) }
            if (named == null) field(R.string.preview_field_id, ids)
            field(R.string.preview_field_more, take("more"))
            field(R.string.preview_field_list, take("list")); field(R.string.preview_field_section, take("section"))
            field(R.string.preview_field_only_done, take("only_done"))
            // with everything below them there may be more than those named
            field(R.string.preview_field_count, take("count")?.takeIf { it != titles?.size?.toString() })
        }

        fun folderDelete() {
            // the folder for notes without a place is only emptied
            take("stays"); val stays = args.optBoolean("stays")
            head(Icons.Outlined.FolderDelete, if (stays) R.string.preview_title_folder_empty else R.string.preview_title_folder_delete); subject("folder")
            field(R.string.preview_field_notes, take("notes")); field(R.string.preview_field_folders, take("folders"))
            if (stays) note(say(R.string.preview_folder_stays))
        }

        /** The names as they are kept, each with what carries it: `used` says more than what the model called them. */
        fun tagDelete() {
            head(Icons.Outlined.LabelOff, R.string.preview_title_tag_delete)
            val used = args.optJSONArray("used")?.objects().orEmpty()
            take("used"); val named = take("tags")
            if (used.isEmpty()) named?.let { lines += ActionPreview.Subject(it) }
            used.forEach { lines += ActionPreview.Subject(texts.tagUse(it)) }
            note(say(R.string.preview_notes_stay))
        }

        fun reply() {
            val from = take("from"); val app = take("app")
            if (from != null) head(Icons.AutoMirrored.Outlined.Reply, R.string.preview_title_message_to, from) else head(Icons.AutoMirrored.Outlined.Reply, R.string.preview_title_message)
            id(named = from != null)
            subject("message")
            field(R.string.preview_field_to, from)
            field(R.string.preview_field_app, app)
        }

        fun event() {
            head(Icons.Outlined.Event, R.string.preview_title_event)
            subject("title")
            field(R.string.preview_field_day, take("date")?.let(times::day))
            field(R.string.preview_field_time, take("time")?.let(times::time))
            field(R.string.preview_field_length, take("minutes")?.let { raw -> raw.toLongOrNull()?.let { LocalFormat.duration(it * 60, german) } ?: raw })
        }

        fun status() = field(R.string.preview_field_status, take("status")?.let { TrackerContract.statusWord(TrackerContract.status(it), german).trim('„', '“', '”') })

        private fun weekday(name: String): String = runCatching { DayOfWeek.valueOf(name.uppercase(Locale.ROOT)) }.getOrNull()?.getDisplayName(TextStyle.FULL, locale) ?: name
    }

    private companion object {
        /** Every action the core may ask about; a test reads them from its modules and fails when one is missing here. */
        val OWN: Map<String, Taken.() -> Unit> = mapOf(
            "alarm.dismiss" to { alarm() },
            "anime.progress" to {
                head(Icons.Outlined.Tv, R.string.preview_title_anime_progress); subject("title"); field(R.string.preview_field_episode, take("episode"))
            },
            "anime.status" to {
                head(Icons.Outlined.Tv, R.string.preview_title_anime_status); subject("title"); status()
            },
            "anime.refresh" to { head(Icons.Outlined.Sync, R.string.preview_title_anime_refresh) },
            "calendar.event" to { event() },
            "call.start" to {
                val contact = take("contact")
                head(Icons.Outlined.Call, R.string.preview_title_call, contact.orEmpty())
                pending = R.string.preview_not_done
                field(R.string.preview_field_contact, contact)
            },
            "favorite.run" to { head(Icons.Outlined.StarOutline, R.string.preview_title_favorite); subject("name") },
            "list.delete" to {
                head(Icons.Outlined.PlaylistRemove, R.string.preview_title_list_delete); subject("list")
                field(R.string.preview_field_entries, take("count")); field(R.string.preview_field_sections, take("sections"))
            },
            "list.delete_section" to { sectionDelete() },
            "list.delete_items" to { itemsDelete() },
            "lyrics.show" to { head(Icons.Outlined.Lyrics, R.string.preview_title_lyrics); subject("song") },
            "memory.remember" to { head(Icons.Outlined.Psychology, R.string.preview_title_remember); subject("fact") },
            "memory.forget" to { head(Icons.Outlined.Psychology, R.string.preview_title_forget); subject("fact") },
            "note.delete" to { noteDelete() },
            "note.delete_folder" to { folderDelete() },
            "notification.reply" to { reply() },
            "reminder.delete" to { reminder() },
            "reminder.clear" to { head(Icons.Outlined.NotificationsOff, R.string.preview_title_reminder_clear); field(R.string.preview_field_count, take("count")) },
            "tag.delete" to { tagDelete() },
        )
    }
}
