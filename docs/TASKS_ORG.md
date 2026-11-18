# Tasks.org local integration

Iris reads `content://org.tasks/todoagenda` with `org.tasks.permission.READ_TASKS`, as used by
[Kvaesitso TasksCalendarProvider](https://github.com/MM2-0/Kvaesitso/blob/c4805f3f18d5bcf071c5287f81466efd79169b20/data/calendar/src/main/java/de/mm20/launcher2/calendar/providers/TasksCalendarProvider.kt).
Reference commit: `c4805f3f18d5bcf071c5287f81466efd79169b20`, GPL-3.0.
Iris implements its own small adapter; it does not embed the launcher.

Columns: `_id`, `title`, `completed`, `dueDate`, `hideUntil`, `cdl_name`. Completed and hidden tasks
are excluded. A requested date uses the device timezone, including Tasks.org's all-day date marker.
Undated tasks stay in the all-open list. Up to30 tasks are displayed with the remaining count.
Rows open through `content://org.tasks/tasks/<id>`, explicitly in `org.tasks`.

Reading requires the user's Android permission, not a CalDAV login. No network is used by this
adapter. New tasks are handed to Tasks.org's public text-share action; Iris cannot confirm saving.
The existing explicitly configured CalDAV integration remains available when Tasks.org is absent.
Real Tasks.org permission/query/open/create acceptance is still a device test.

## Routing note

If Tasks.org is installed, task questions are answered from Tasks.org only; CalDAV tasks are used when Tasks.org is not installed.

## Create, edit and feedback

Creating a task: Tasks.org (hand-over, saving unconfirmed) when installed, else the configured CalDAV server (success only on a real server answer), else the share sheet (unconfirmed). Iris has no documented write path for changing, completing or deleting a task, so those requests are answered with an explanation and are never reported as done. Asking for Tasks.org while "Use the Tasks.org app" is off says where to switch it on. Regression tests: `CallsTasksSearchRegressionTest`.
