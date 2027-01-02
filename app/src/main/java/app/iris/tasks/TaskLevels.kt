package app.iris.tasks

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.iris.core.CoreWorkspace.Access
import app.iris.core.CoreWorkspace.Part
import app.iris.notes.AccessNotice
import app.iris.ui.library.LibraryGap
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionEmptyState
import sh.calvin.reorderable.rememberReorderableLazyListState

/** What stands on the page: the overview, or a list and what of it is folded. One that leaves the screen stays as it was. */
private class Level(val all: Overview, val open: OpenList?, val folds: TaskFolds)

/** The overview gives way to a list from the right and comes back from the left, without movement by fading. [top] is what the header covers. */
@Composable
internal fun TaskLevels(view: TasksView, top: Dp) {
    val browser = view.browser
    val all = browser.overview
    val moves = IrisMotion.level.moves
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    // while the first answer is on its way there is nothing to say yet
    Box(Modifier.fillMaxSize().testTag(if (all != null) "library-content-ready" else "library-content-loading")) {
        if (all != null) AnimatedContent(Level(all, browser.open, browser.folds), contentKey = { it.open?.list?.id }, label = "tasks-level", transitionSpec = {
            val way = if (targetState.open != null) 1 else -1
            if (!moves) fadeIn(fade) togetherWith fadeOut(fade)
            else (slideInHorizontally(slide) { way * it / 4 } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { -way * it / 4 } + fadeOut(fade))
        }) { level -> if (level.open == null) Lists(view, level.all, top) else Items(view, level.all.access, level.open, level.folds, top) }
    }
}

@Composable
private fun Lists(view: TasksView, all: Overview, top: Dp) {
    val browser = view.browser
    val list = browser.list(null)
    var shown by remember(all, browser.generation) { mutableStateOf(all.lists) }
    fun put(id: String, to: Int) { val at = shown.indexOfFirst { it.id == id }; if (at >= 0 && to in shown.indices) shown = shown.toMutableList().apply { add(to, removeAt(at)) } }
    fun drop(id: String) {
        val at = shown.indexOfFirst { it.id == id }
        if (shown != all.lists && at >= 0) browser.changes.placeList(id, shown.getOrNull(at - 1)?.id)
    }
    val state = rememberReorderableLazyListState(list) { from, to -> shown.find { it.key == from.key }?.let { put(it.id, shown.indexOfFirst { other -> other.key == to.key }) } }
    val moves = ListMoves(state, { id, down -> put(id, shown.indexOfFirst { it.id == id } + if (down) 1 else -1); drop(id) }, ::drop)
    Page(list, top, 104.dp, "task-overview") {
        if (all.access != Access.Full) item(key = "access") { AccessNotice(all.access, Modifier.padding(bottom = 8.dp), Part.Lists) }
        // a store that does not open is not an empty one
        if (all.lists.isNotEmpty() || all.access == Access.Full) taskOverview(shown, view.words, moves.takeIf { all.access == Access.Full }) { browser.open(it.id) }
    }
}

@Composable
private fun Items(view: TasksView, access: Access, opened: OpenList, folds: TaskFolds, top: Dp) {
    val browser = view.browser
    val changes = browser.changes
    val id = opened.list.id
    val list = browser.list(id)
    val isFixed = access != Access.Full
    val selected = browser.selected.takeIf { browser.open?.list?.id == id }
    val lines = remember(opened.contents, folds) { opened.contents.lines(folds) }
    var shown by remember(lines, browser.generation) { mutableStateOf(lines) }
    fun drop(key: String) {
        val place = shown.placeOf(key) ?: return
        val item = (shown.first { it.key == key } as TaskLine.Item).item
        if (place != lines.placeOf(key)) changes.place(item.id, place)
    }
    val state = rememberReorderableLazyListState(list) { from, to -> shown.moved(from.key, to.key)?.let { shown = it } }
    val moves = TaskMoves(
        state, isOn = !isFixed && selected == null && opened.sorting.by == TaskSort.MANUAL,
        canStep = { key, down -> shown.stepped(key, down) != null }, onStep = { key, down -> shown.stepped(key, down)?.let { shown = it; drop(key) } }, onDrop = ::drop,
    )
    val actions = remember(browser) {
        TaskActions(
            onTick = { changes.tick(setOf(it.id), !it.done) }, onOpen = changes::askTitle, onDelete = { changes.delete(setOf(it.id)) }, onSubtasks = { browser.foldSubtasks(it.id) },
            onSection = browser::foldSection, onDone = browser::foldDone, onSelect = { browser.toggle(it.id) }, onMoveTo = { changes.askGoal(setOf(it.id)) },
        )
    }
    // what lies in front of the first line of the list
    val before = 1 + if (isFixed) 1 else 0
    LaunchedEffect(browser.arrived, lines) {
        val new = browser.arrived ?: return@LaunchedEffect
        val at = lines.indexOfFirst { it is TaskLine.Item && it.item.id == new }
        if (at < 0) return@LaunchedEffect
        val seen = list.layoutInfo.run { visibleItemsInfo.any { it.key == lines[at].key && it.offset >= 0 && it.offset + it.size <= viewportEndOffset - afterContentPadding } }
        if (!seen) list.animateScrollToItem(at + before)
        browser.seen(new)
    }
    val covered = with(LocalDensity.current) { view.barHeight.toDp() }
    Page(list, top, if (isFixed || selected != null) 104.dp else covered + 24.dp, "task-list") {
        // The page holds on to its first line. This one is empty and always there, so what comes up does so in sight and not above the edge.
        item(key = "start") {}
        if (isFixed) item(key = "access") { AccessNotice(access, Modifier.padding(bottom = 8.dp), Part.Lists) }
        if (lines.isEmpty()) item(key = "empty") { OrionEmptyState(Icons.Outlined.Checklist, stringResource(R.string.notes_empty)) }
        taskLines(
            shown, view.words, actions, selected, isFixed, browser.generation, moves,
            sectionMenu = if (isFixed || selected != null) null else { section, onClose -> SectionMenu(view, opened, section, onClose) },
        )
    }
}

@Composable
private fun SectionMenu(view: TasksView, opened: OpenList, section: TaskLine.Section, onClose: () -> Unit) {
    val changes = view.browser.changes
    val ids = opened.contents.sections.map { it.id }
    val at = ids.indexOf(section.id)
    DropdownMenuItem({ Text(stringResource(R.string.tasks_rename)) }, { onClose(); changes.askSection(opened.list.id, section) })
    DropdownMenuItem({ Text(stringResource(R.string.sort_up)) }, { onClose(); changes.placeSection(section.id, ids.getOrNull(at - 2)) }, enabled = at > 0)
    DropdownMenuItem({ Text(stringResource(R.string.sort_down)) }, { onClose(); changes.placeSection(section.id, ids[at + 1]) }, enabled = at < ids.lastIndex)
    DropdownMenuItem({ Text(stringResource(R.string.notes_delete)) }, { onClose(); view.delete(section) })
}

@Composable
private fun Page(list: LazyListState, top: Dp, bottom: Dp, tag: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = LazyColumn(
    Modifier.fillMaxSize().testTag(tag), list, PaddingValues(start = 16.dp, end = 16.dp, top = top + LibraryGap, bottom = bottom),
    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap), content = content,
)
