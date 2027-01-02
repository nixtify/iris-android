package app.iris.tasks

import app.iris.ui.list.SortOption
import app.iris.ui.list.SortWay
import com.anisync.android.R

/** What a list can be sorted by, with the names of the core. */
enum class TaskSort(val named: String) {
    MANUAL("manual"), DUE("due"), PRIORITY("priority"), TITLE("title"), CREATED("created");

    companion object {
        /** An order this version does not know, from a newer one, is shown as the person's own. */
        fun of(name: String): TaskSort = entries.find { it.named == name } ?: MANUAL

        /** The choices of the window that sorts, each with the direction first that it starts with. The core sorts, and `desc` is its other way around. */
        val options: List<SortOption<TaskSort>> = listOf(
            SortOption(MANUAL, R.string.sort_manual),
            SortOption(DUE, R.string.tasks_sort_due, SortWay(R.string.tasks_sort_earliest, false) to SortWay(R.string.tasks_sort_latest, true)),
            SortOption(PRIORITY, R.string.tasks_sort_priority, SortWay(R.string.tasks_sort_most, false) to SortWay(R.string.tasks_sort_least, true)),
            SortOption(TITLE, R.string.tasks_sort_title, SortWay(R.string.sort_a_to_z, false) to SortWay(R.string.sort_z_to_a, true)),
            SortOption(CREATED, R.string.sort_created, SortWay(R.string.sort_newest, true) to SortWay(R.string.sort_oldest, false)),
        )
    }
}
