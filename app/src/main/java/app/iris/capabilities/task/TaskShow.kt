package app.iris.capabilities.task

import android.content.Context
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.skills.CalDavTasks
import app.iris.skills.TaskFailure
import app.iris.skills.TaskReadRequest
import app.iris.skills.TaskResult
import app.iris.skills.TasksChoice
import app.iris.skills.TasksOrg
import app.iris.skills.TasksOrgResult
import app.iris.skills.text
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import org.json.JSONObject

/**
 * The open tasks, or those due in the given days: from the Tasks.org app when the user chose it, otherwise from the task server. Only the
 * app's tasks come with a card, because tapping one opens it there.
 */
internal class TaskShow @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "task.show"
    override val endsWithTurn = true

    override suspend fun run(args: HostArgs): HostResult {
        val day = args.date("date"); val days = args.int("days", 1)
        val app = TasksOrg(context)
        return if (fromApp(context, app)) app(app, day, days, args.locale) else server(day, days, args.locale)
    }

    private suspend fun app(app: TasksOrg, day: LocalDate?, days: Int, locale: Locale): HostResult = when (val read = app.read(day, days)) {
        TasksOrgResult.Missing -> HostResult.Failed(HostResult.Code.UNAVAILABLE)
        TasksOrgResult.Denied -> HostResult.Failed(HostResult.Code.DENIED)
        TasksOrgResult.Unavailable -> HostResult.Failed(HostResult.Code.FAILED)
        is TasksOrgResult.Ready -> tasks(read.tasks.map { t -> Task(t.title, t.due?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }) })
            .let { data -> HostResult.Ok(data, listOfNotNull(app.card(read, TaskReadRequest(day, days = days), locale))) }
    }

    private suspend fun server(day: LocalDate?, days: Int, locale: Locale): HostResult = when (val open = CalDavTasks(context).open()) {
        is TaskResult.Ok -> HostResult.Ok(tasks(open.value.filter { day == null || (it.due != null && it.due >= day && it.due < day.plusDays(days.toLong())) }.map { Task(it.title, it.due) }))
        is TaskResult.Failed -> HostResult.Failed(when (open.failure) {
            TaskFailure.SETUP -> HostResult.Code.UNAVAILABLE
            TaskFailure.LOGIN, TaskFailure.REFUSED -> HostResult.Code.DENIED
            TaskFailure.NETWORK, TaskFailure.RESPONSE -> HostResult.Code.FAILED
        }, message = open.failure.text(context, locale))
    }

    private class Task(val title: String, val due: LocalDate?)

    /** Both sources give open tasks only, in no order that says which are worth keeping: the longest due come first, those for some day last. */
    private fun tasks(open: List<Task>) = JSONObject().put("tasks", open.sortedWith(compareBy(nullsLast()) { it.due }).take(MAX_TASKS).json {
        JSONObject().put("title", it.title).known("due", it.due?.toString()).put("done", false)
    })

    companion object {
        const val MAX_TASKS = 30

        /** Whether the app is read and no server is asked. */
        fun fromApp(context: Context, app: TasksOrg = TasksOrg(context)) = TasksChoice.enabled(context) && app.installed

        /** Whether there is a place to read tasks from; a permission may still be missing. */
        fun setUp(context: Context): Boolean = fromApp(context) || CalDavTasks(context).configured
    }
}
