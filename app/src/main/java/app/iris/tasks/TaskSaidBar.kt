package app.iris.tasks

import android.content.res.Resources
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalResources
import com.anisync.android.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Says what was done, with "Undo", and what did not work. The next thing takes the place of the one before; ticks one after the other are one thing that grows. */
@Composable
internal fun TaskSaidBar(browser: TasksBrowser, modifier: Modifier = Modifier) {
    val changes = browser.changes
    val resources = LocalResources.current
    val bar = remember { SnackbarHostState() }
    val patience = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(TICKS, containsText = true, containsControls = true) ?: TICKS
    LaunchedEffect(changes.said) {
        val said = changes.said ?: return@LaunchedEffect
        val undo = resources.getString(R.string.local_undo)
        val result = when (said) {
            is TaskSaid.Done -> bar.showSnackbar(resources.sentence(said), undo, duration = SnackbarDuration.Long)
            is TaskSaid.Undone -> bar.showSnackbar(
                if (said.lost.isEmpty()) resources.getString(R.string.note_undone) else resources.getString(R.string.note_undone_without, said.lost.joinToString { "„$it“" }),
                resources.getString(R.string.note_redo), duration = SnackbarDuration.Long,
            )
            is TaskSaid.Ticks -> coroutineScope {
                val clock = launch { snapshotFlow { said.ticks.done to said.ticks.opened }.collectLatest { delay(patience); bar.currentSnackbarData?.dismiss() } }
                bar.showSnackbar(TickVisuals(said.ticks, resources, undo)).also { clock.cancel() }
            }
            TaskSaid.TooLate, TaskSaid.Gone -> bar.showSnackbar(resources.getString(if (said == TaskSaid.Gone) R.string.notes_gone else R.string.notes_undo_late), duration = SnackbarDuration.Long)
        }
        if (result == SnackbarResult.ActionPerformed) changes.undo(said) else changes.heard(said)
    }
    // counted by the browser, which outlives the page: what was said before a rotation is not said again
    var heard by rememberSaveable { mutableIntStateOf(browser.failures) }
    LaunchedEffect(browser.failures) {
        if (browser.failures == heard) return@LaunchedEffect
        heard = browser.failures
        bar.showSnackbar(resources.getString(R.string.undo_failed), duration = SnackbarDuration.Long)
    }
    SnackbarHost(bar, modifier)
}

/** How long a tick can be taken back after the last one, in milliseconds. */
private const val TICKS = 6_000L

/** The sentence changes with every tick, without a new bar each time. */
private class TickVisuals(private val ticks: TaskTicks, private val resources: Resources, override val actionLabel: String) : SnackbarVisuals {
    override val message get() = resources.ticked(ticks.done, ticks.opened)
    override val duration = SnackbarDuration.Indefinite
    override val withDismissAction = false
}

private fun Resources.ticked(done: Int, opened: Int): String = listOfNotNull(
    getQuantityString(R.plurals.tasks_did_tick, done, done).takeIf { done > 0 || opened == 0 }, getQuantityString(R.plurals.tasks_did_untick, opened, opened).takeIf { opened > 0 },
).joinToString(", ")

internal fun Resources.sentence(said: TaskSaid.Done): String {
    val items = getQuantityString(R.plurals.tasks_items, said.count, said.count)
    return when (said.deed) {
        TaskDeed.CreateList -> getString(R.string.tasks_did_create_list, said.name)
        TaskDeed.ChangeList -> getString(R.string.tasks_did_change, said.name)
        TaskDeed.DeleteList -> getString(R.string.tasks_did_delete_list, said.name)
        TaskDeed.CreateSection -> getString(R.string.tasks_did_create_section, said.name)
        TaskDeed.RenameSection, TaskDeed.Rename -> getString(R.string.tasks_did_change, said.name)
        TaskDeed.DeleteSection -> getString(R.string.tasks_did_delete_section, said.name)
        TaskDeed.Move -> getString(R.string.notes_did_move, items, said.name)
        TaskDeed.Delete -> getString(
            R.string.tasks_did_delete,
            if (said.count == 1) said.name + (if (said.below == 0) "" else " " + getQuantityString(R.plurals.tasks_and_subtasks, said.below, said.below))
            else (said.count + said.below).let { getQuantityString(R.plurals.tasks_items, it, it) },
        )
        TaskDeed.Tick -> ticked(said.count, 0)
        TaskDeed.Untick -> ticked(0, said.count)
    }
}
