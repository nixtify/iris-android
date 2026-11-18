package app.iris.skills

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import androidx.core.content.ContextCompat
import app.iris.assistant.ChatCard
import app.iris.assistant.Reply
import com.anisync.android.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.Normalizer

data class TaskReadRequest(val day: LocalDate?, val invalidDate: Boolean = false, val days: Int = 1)

/** Read requests only: creating a task continues through the existing confirmed hand-over. */
object TaskCommands {
    fun read(input: String, today: LocalDate = LocalDate.now()): TaskReadRequest? {
        if (input.length > 250) return null
        val text = Normalizer.normalize(input)
        if (!Regex("\\b(?:aufgaben|tasks|to[ -]?dos)\\b").containsMatchIn(text)) return null
        if (!Regex("^(?:welche|was|zeig|zeige|lies|lese|habe|hab|meine|aufgaben|what|which|show|read|list|do i|any|my|tasks|to[ -]?dos)\\b").containsMatchIn(text)) return null
        val date = DateExtractor.extract(text, today)
        val days = if (date.slot?.period == org.stypox.dicio.iris.nlu.Period.WEEK) 7 else date.slot?.days ?: 1
        return TaskReadRequest(date.slot?.date, date.invalid, days.coerceIn(1, 31))
    }

    /**
     * Changing, completing or deleting an existing task. Neither Tasks.org's provider contract nor the CalDAV adapter documents
     * a write path for that, so Iris does not guess one: the caller answers with [R.string.tasks_org_edit_unsupported].
     */
    fun editsExisting(input: String): Boolean {
        if (input.length > 250) return false
        // Plain lower-casing, not the core's normalizer: this check must work (and be tested) without the native library.
        val text = input.lowercase(Locale.ROOT)
        fun has(words: String) = Regex("(?<!\\p{L})(?:$words)(?!\\p{L})").containsMatchIn(text)
        if (!has("aufgabe|aufgaben|task|tasks|to-?dos?|to dos?")) return false
        return has("erledige|erledigt|abhaken|hake|lösche|löschen|loesche|entferne|ändere|ändern|aendere|bearbeite|bearbeiten|benenne|verschiebe|complete|completed|finish|check off|tick off|delete|remove|edit|change|rename|reschedule|mark|move")
    }
}

/** What happens to a spoken "add task X". Tasks.org first, then the configured CalDAV server, then the system share sheet. */
enum class TaskCreatePlan {
    TASKS_ORG_HANDOVER, CALDAV, SHARE_SHEET;

    companion object {
        fun decide(tasksOrgInstalled: Boolean, caldavConfigured: Boolean) = when {
            tasksOrgInstalled -> TASKS_ORG_HANDOVER
            caldavConfigured -> CALDAV
            else -> SHARE_SHEET
        }
    }
}

data class LocalTask(
    val id: Long, val title: String, val list: String?, val due: Long?,
    val hiddenUntil: Long? = null, val completed: Boolean = false,
)

/** Tasks.org's due-date marker is retained; all-day and timed tasks are compared in the device zone. */
object TasksOrgData {
    fun visible(task: LocalTask, day: LocalDate?, now: Instant, zone: ZoneId, days: Int = 1): Boolean {
        if (task.completed || task.title.isBlank()) return false
        val endDay = day?.plusDays(days.coerceIn(1, 31).toLong())
        val until = endDay?.atStartOfDay(zone)?.toInstant() ?: now
        if (task.hiddenUntil?.let { if (day == null) Instant.ofEpochMilli(it).isAfter(until) else !Instant.ofEpochMilli(it).isBefore(until) } == true) return false
        return day == null || task.due?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().let { due -> !due.isBefore(day) && due.isBefore(endDay) } } == true
    }
}

sealed interface TasksOrgResult {
    data class Ready(val tasks: List<LocalTask>) : TasksOrgResult
    data object Missing : TasksOrgResult
    data object Denied : TasksOrgResult
    data object Unavailable : TasksOrgResult
}

/**
 * Local read-only integration using the same public provider as Kvaesitso's TasksCalendarProvider:
 * content://org.tasks/todoagenda, org.tasks.permission.READ_TASKS. No account or network access.
 * See docs/TASKS_ORG.md for the upstream source and contract.
 */
class TasksOrg(private val context: Context) {
    val installed: Boolean get() = context.packageManager.resolveContentProvider("org.tasks", 0) != null
    val permitted: Boolean get() = ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    suspend fun read(day: LocalDate?, days: Int = 1): TasksOrgResult {
        if (!installed) return TasksOrgResult.Missing
        if (!permitted) return TasksOrgResult.Denied
        return withContext(Dispatchers.IO) {
            try {
                val cursor = context.contentResolver.query(Uri.parse("content://org.tasks/todoagenda"), null, null, null, null)
                    ?: return@withContext TasksOrgResult.Unavailable
                cursor.use { c ->
                    val id = c.getColumnIndex("_id")
                    val title = c.getColumnIndex("title")
                    val completed = c.getColumnIndex("completed")
                    if (id < 0 || title < 0 || completed < 0) return@withContext TasksOrgResult.Unavailable
                    val due = c.getColumnIndex("dueDate")
                    val hide = c.getColumnIndex("hideUntil")
                    val list = c.getColumnIndex("cdl_name")
                    fun long(index: Int): Long? = if (index >= 0 && !c.isNull(index)) c.getLong(index).takeIf { it > 0 } else null
                    val items = mutableListOf<LocalTask>()
                    val now = Instant.now()
                    val zone = ZoneId.systemDefault()
                    while (c.moveToNext()) {
                        ensureActive()
                        val item = LocalTask(c.getLong(id), c.getString(title).orEmpty(), if (list >= 0) c.getString(list) else null,
                            long(due), long(hide), long(completed) != null)
                        if (TasksOrgData.visible(item, day, now, zone, days)) items += item
                    }
                    TasksOrgResult.Ready(items.distinctBy { it.id }.sortedWith(compareBy<LocalTask> { it.due ?: Long.MAX_VALUE }.thenBy { it.title }))
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: SecurityException) { TasksOrgResult.Denied }
            catch (_: Exception) { TasksOrgResult.Unavailable }
        }
    }

    suspend fun answer(request: TaskReadRequest, locale: Locale): Reply {
        val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
        val strings = context.createConfigurationContext(config)
        if (request.invalidDate) return Reply(strings.getString(R.string.tasks_org_date_invalid), ok = false)
        return when (val result = read(request.day, request.days)) {
            TasksOrgResult.Missing -> Reply(strings.getString(R.string.tasks_org_missing), ok = false)
            TasksOrgResult.Denied -> Reply(strings.getString(R.string.tasks_org_permission_needed), ok = false)
            TasksOrgResult.Unavailable -> Reply(strings.getString(R.string.tasks_org_unavailable), ok = false)
            is TasksOrgResult.Ready -> {
                val title = request.day?.let { day ->
                    val fmt = DateTimeFormatter.ofPattern("EEEE, d. MMMM", locale)
                    if (request.days > 1) strings.getString(R.string.tasks_org_range, day.format(fmt), day.plusDays(request.days - 1L).format(fmt))
                    else strings.getString(R.string.tasks_org_day, day.format(fmt))
                }
                    ?: strings.getString(R.string.tasks_org_title)
                val shown = result.tasks.take(30)
                val fmt = DateTimeFormatter.ofPattern("EEE, d. MMM", locale)
                val entries = shown.map { t -> ChatCard.Tasks.Item(t.id, t.title, t.list, t.due?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(fmt) }) }
                val speech = if (result.tasks.isEmpty()) strings.getString(R.string.tasks_org_empty)
                    else strings.resources.getQuantityString(R.plurals.tasks_org_count, result.tasks.size, result.tasks.size) + " " + shown.take(5).joinToString(". ") { it.title }
                Reply(if (entries.isEmpty()) speech else title, card = if (entries.isEmpty()) null else ChatCard.Tasks(title, entries, result.tasks.size - shown.size), spoken = speech, quiet = entries.isNotEmpty())
            }
        }
    }

    /** A short answer in [locale] for what Iris cannot do with tasks, with where to go next. */
    fun say(res: Int, locale: Locale): Reply {
        val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
        return Reply(context.createConfigurationContext(config).getString(res), ok = false)
    }

    fun createIntent(title: String) = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, title).setPackage("org.tasks")

    companion object { const val PERMISSION = "org.tasks.permission.READ_TASKS" }
}

/** Whether Iris may use the Tasks.org app at all. Off by default: reminders, lists and notes live in Iris itself. */
object TasksChoice {
    fun enabled(context: android.content.Context): Boolean = context.getSharedPreferences("iris-local", android.content.Context.MODE_PRIVATE).getBoolean("tasks_org", false)
    fun set(context: android.content.Context, value: Boolean) { context.getSharedPreferences("iris-local", android.content.Context.MODE_PRIVATE).edit().putBoolean("tasks_org", value).apply() }
}
