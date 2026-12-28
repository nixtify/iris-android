@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.core.CoreWorkspace.Access
import app.iris.notes.Place
import app.iris.ui.header.BarAction
import app.iris.ui.header.PageTitle
import app.iris.ui.library.LevelTab
import app.iris.ui.list.SelectionBar
import app.iris.ui.list.SortSheet
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent

/** All lists, or what is in one of them. */
@Stable
internal class TasksView(val browser: TasksBrowser, val words: TaskWords, private val onBack: () -> Unit) : LevelTab {
    val open get() = browser.open
    val isFixed get() = browser.overview?.access != Access.Full
    /** What the field at the bottom takes of the page, in pixels, with the keyboard below it. */
    var barHeight by mutableIntStateOf(0)

    override val at get() = browser.overview?.let { open?.list?.let { Place(it.id, it.name) } ?: Place(null, "") }
    override val above get() = if (open == null) emptyList() else listOf(Place(null, ""))
    override val isSelecting get() = browser.selected != null
    override val isSearching get() = browser.search.isOn
    override fun list(level: String?) = browser.list(level)
    override fun open(level: String?) = browser.open(level)
    override fun back() { if (isSelecting) browser.endSelection() else if (!browser.up()) onBack() }
    override fun leave() { browser.endSelection(); browser.search.end() }

    override fun bar(): List<BarAction> = if (isFixed) emptyList() else listOfNotNull(
        BarAction(Icons.Outlined.Search, R.string.search_open) { browser.endSelection(); browser.search.start() },
        BarAction(Icons.AutoMirrored.Outlined.Sort, R.string.sort_title) { browser.isSorting = true }.takeIf { open != null },
        BarAction(Icons.Outlined.MoreVert, R.string.notes_more) { browser.isMenuOpen = true }.takeIf { open != null },
    )

    @Composable
    override fun title(): PageTitle {
        val list = open?.list
        val all = browser.overview?.lists
        return PageTitle(
            list?.name ?: stringResource(R.string.local_lists),
            when {
                list != null -> words.counts(list.open, list.overdue, empty = list.total == 0)
                all == null -> ""
                all.isEmpty() -> stringResource(R.string.tasks_no_list)
                else -> words.counts(all.sumOf { it.open }, all.sumOf { it.overdue }, empty = all.all { it.total == 0 })
            },
            Icons.Outlined.Checklist, if (list == null) OrionAccent.Green else TaskColor.of(list.color).accent, MaterialShapes.Gem,
        )
    }

    /** A list with something in it is only deleted after a yes, an empty one at once. */
    fun delete(list: TaskList) { if (list.total > 0) browser.asked = TaskQuestion.OfList(list) else browser.changes.delete(list) }
    fun delete(section: TaskLine.Section) {
        val items = open?.contents?.sections?.find { it.id == section.id }?.items?.size ?: return
        if (items > 0) browser.asked = TaskQuestion.OfSection(section, items) else browser.changes.delete(section)
    }

    @Composable
    override fun Selection(statusBar: Dp) {
        val selected = browser.selected.orEmpty()
        val changes = browser.changes
        val isDone = open?.contents?.all?.filter { it.id in selected }?.let { it.isNotEmpty() && it.all(TaskItem::done) } == true
        SelectionBar(selected.size, statusBar, browser::endSelection, listOf(
            BarAction(if (isDone) Icons.Outlined.RadioButtonUnchecked else Icons.Outlined.CheckCircle, if (isDone) R.string.tasks_untick else R.string.tasks_tick, selected.isNotEmpty()) { changes.tick(selected, !isDone) },
            BarAction(Icons.AutoMirrored.Outlined.DriveFileMove, R.string.notes_move, selected.isNotEmpty()) { changes.askGoal(selected) },
            BarAction(Icons.Outlined.Delete, R.string.notes_delete, selected.isNotEmpty()) { changes.delete(selected) },
        ))
    }

    @Composable override fun Page(top: Dp) = TaskLevels(this, top)
    @Composable override fun Search(statusBar: Dp) = TaskSearchPage(this, statusBar)

    @Composable
    override fun BoxScope.Over(statusBar: Dp) {
        val changes = browser.changes
        BackHandler(isSelecting || open != null, ::back)
        val density = LocalDensity.current
        open?.let { opened ->
            Box(Modifier.align(Alignment.TopEnd).padding(top = statusBar + 8.dp, end = 8.dp)) { ListMenu(this@TasksView, opened) }
            if (browser.isSorting) SortSheet(TaskSort.options, opened.sorting, browser::sort) { browser.isSorting = false }
        }
        if (!isFixed && open != null && !isSelecting) TaskAddBar(browser, browser.adding, Modifier.align(Alignment.BottomCenter).onSizeChanged { barHeight = it.height })
        if (!isFixed && open == null) ExtendedFloatingActionButton(
            // The button takes its name for TalkBack from the icon: Material hides the text from it.
            text = { Text(stringResource(R.string.tasks_new_list), maxLines = 1) }, icon = { Icon(Icons.Outlined.Add, stringResource(R.string.tasks_new_list)) }, onClick = changes::askNewList,
            expanded = !browser.list(null).canScrollBackward, modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp).testTag("library-add"),
        )
        browser.asked?.let { question ->
            TaskDeleteQuestion(question, { browser.asked = null }) {
                browser.asked = null
                when (question) { is TaskQuestion.OfList -> changes.delete(question.list); is TaskQuestion.OfSection -> changes.delete(question.section) }
            }
        }
        // above the field, or the button for a new list
        val isOverField = open != null && !isSelecting
        TaskSaidBar(browser, Modifier.align(Alignment.BottomCenter).then(if (isOverField) Modifier.padding(bottom = with(density) { barHeight.toDp() }) else Modifier.navigationBarsPadding().padding(bottom = 80.dp)))
        TaskWindows(changes)
        if (browser.isSlow) Box(Modifier.fillMaxSize().padding(top = statusBar)) { LinearProgressIndicator(Modifier.fillMaxWidth().testTag("tasks-slow")) }
    }
}

@Composable
private fun ListMenu(view: TasksView, opened: OpenList) {
    val changes = view.browser.changes
    val close = { view.browser.isMenuOpen = false }
    DropdownMenu(view.browser.isMenuOpen, close) {
        DropdownMenuItem({ Text(stringResource(R.string.tasks_name_color)) }, { close(); changes.askList(opened.list) })
        DropdownMenuItem({ Text(stringResource(R.string.tasks_new_section)) }, { close(); changes.askNewSection(opened.list.id) })
        DropdownMenuItem({ Text(stringResource(R.string.select_start)) }, { close(); view.browser.select() }, enabled = opened.contents.all.isNotEmpty())
        DropdownMenuItem({ Text(stringResource(R.string.local_clear_done)) }, { close(); changes.clearDone() }, enabled = opened.contents.finished().isNotEmpty())
        DropdownMenuItem({ Text(stringResource(R.string.notes_delete)) }, { close(); view.delete(opened.list) })
    }
}
