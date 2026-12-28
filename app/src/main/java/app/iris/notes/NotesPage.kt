@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.notes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.iris.core.CoreWorkspace.Access
import app.iris.ui.header.BarAction
import app.iris.ui.header.PageTitle
import app.iris.ui.library.LevelTab
import app.iris.ui.list.DayWords
import app.iris.ui.list.SearchPage
import app.iris.ui.list.SearchTexts
import app.iris.ui.list.SelectionBar
import app.iris.ui.list.SortOption
import app.iris.ui.list.SortSheet
import app.iris.ui.list.SortWay
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import java.time.ZoneId

/** What leads away from the page. */
internal class NotesActions(val onBack: () -> Unit, val onNote: (id: String) -> Unit, val onNewNote: (folder: String?) -> Unit)

private val Newest = SortWay(R.string.sort_newest, true) to SortWay(R.string.sort_oldest, false)
private val Sorts = listOf(
    SortOption(NoteSort.Manual, R.string.sort_manual),
    SortOption(NoteSort.Name, R.string.notes_sort_name, SortWay(R.string.sort_a_to_z, false) to SortWay(R.string.sort_z_to_a, true)),
    SortOption(NoteSort.Created, R.string.sort_created, Newest),
    SortOption(NoteSort.Modified, R.string.notes_sort_modified, Newest),
)
private val Search = SearchTexts(R.string.notes_search_hint, R.plurals.notes_search_count, R.string.notes_search_first)

/** The notes folder by folder, or a search in all of them. */
@Stable
internal class NotesView(val browser: NotesBrowser, val actions: NotesActions, val days: DayWords, val zone: ZoneId) : LevelTab {
    val folder get() = browser.folder
    override val at get() = folder?.at
    override val above get() = folder?.above.orEmpty()
    override val isSelecting get() = browser.selected != null
    override val isSearching get() = browser.isSearching
    override fun list(level: String?) = browser.list(level)
    override fun open(level: String?) = browser.open(level)
    override fun leave() = browser.endSelection()

    override fun back() { if (isSelecting) browser.endSelection() else if (!browser.up()) actions.onBack() }

    fun delete(ids: Set<String>) {
        if (ids.any { (folder?.line(it) as? FolderLine)?.let { line -> line.notes > 0 } == true } || folder?.let { it.at.id in ids && it.count > 0 } == true) browser.asked = ids
        else browser.changes.delete(ids)
    }

    /** What can be done with the open folder. Nothing while the notes cannot be changed. */
    override fun bar(): List<BarAction> = if (folder?.access != Access.Full) emptyList() else listOf(
        BarAction(Icons.Outlined.Search, R.string.search_open) { browser.startSearch() },
        BarAction(Icons.AutoMirrored.Outlined.Sort, R.string.sort_title) { browser.isSorting = true },
        BarAction(Icons.Outlined.MoreVert, R.string.notes_more) { browser.isMenuOpen = true },
    )

    /** Nobody knows how many there are in a store that does not open, and that is not none. */
    @Composable
    override fun title(): PageTitle {
        val known = folder?.takeIf { it.access == Access.Full || it.access == Access.ReadOnly }
        val isTop = folder?.isTop != false
        return PageTitle(
            if (isTop) stringResource(R.string.local_notes) else folder?.at?.name.orEmpty(), known?.let { notesCount(it.count) }.orEmpty(),
            if (isTop) Icons.AutoMirrored.Outlined.StickyNote2 else Icons.Outlined.Folder, NotesAccent, MaterialShapes.Flower,
        )
    }

    @Composable override fun Selection(statusBar: Dp) = NotesSelection(this, statusBar)
    @Composable override fun Page(top: Dp) = NotesList(this, top)
    @Composable override fun BoxScope.Over(statusBar: Dp) = NotesOver(this@NotesView, statusBar)
    @Composable override fun Search(statusBar: Dp) = NotesSearch(this, statusBar)
}

/** Stands in the place of the header while something is selected. */
@Composable
private fun NotesSelection(view: NotesView, statusBar: Dp) {
    val selected = view.browser.selected.orEmpty()
    val changes = view.browser.changes
    SelectionBar(selected.size, statusBar, view.browser::endSelection, listOf(
        BarAction(Icons.AutoMirrored.Outlined.DriveFileMove, R.string.notes_move, selected.isNotEmpty()) { changes.askTarget(selected) },
        // only notes have tags
        BarAction(Icons.AutoMirrored.Outlined.Label, R.string.notes_tags, selected.isNotEmpty() && selected.all { view.folder?.line(it) is NoteLine }) { changes.askTags(selected) },
        BarAction(Icons.Outlined.Delete, R.string.notes_delete, selected.isNotEmpty()) { view.delete(selected) },
    ))
}

/** What the open folder holds. [top] is what the header covers. */
@Composable
private fun NotesList(view: NotesView, top: Dp) {
    val browser = view.browser
    val folder = browser.folder
    // while the first answer is on its way there is nothing to say yet
    Box(Modifier.fillMaxSize().testTag(if (folder != null) "library-content-ready" else "library-content-loading")) {
        if (folder != null) Levels(folder) { shown ->
            FolderList(
                shown, browser.list(shown.at.id), browser.selected, browser.failures, view.days, view.zone,
                FolderTaps(
                    onOpen = { if (it is FolderLine) browser.open(it.id) else view.actions.onNote(it.id) }, onSelect = { browser.toggle(it.id) },
                    onDelete = { view.delete(setOf(it.id)) }, onPlace = browser::place,
                ), top,
            )
        }
    }
}

/** What lies over header and list: the menu, the button for a new note, what was done, and the windows. */
@Composable
private fun BoxScope.NotesOver(view: NotesView, statusBar: Dp) {
    val browser = view.browser
    BackHandler(view.isSelecting || browser.folder?.isTop == false, view::back)
    browser.folder?.let { folder ->
        Box(Modifier.align(Alignment.TopEnd).padding(top = statusBar + 8.dp, end = 8.dp)) { FolderMenu(browser.isMenuOpen, { browser.isMenuOpen = false }, folder, browser, view::delete) }
        // The button takes its name for TalkBack from the icon: Material hides the text from it.
        if (!view.isSelecting && folder.access == Access.Full) ExtendedFloatingActionButton(
            text = { Text(stringResource(R.string.local_new_note), maxLines = 1) }, icon = { Icon(Icons.Outlined.Add, stringResource(R.string.local_new_note)) }, onClick = { view.actions.onNewNote(folder.at.id) },
            expanded = !browser.list(folder.at.id).canScrollBackward, modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp).testTag("library-add"),
        )
        if (browser.isSorting) SortSheet(Sorts, folder.sorting, browser::sort) { browser.isSorting = false }
        browser.asked?.let { ids -> DeleteQuestion(ids.mapNotNull(folder::line) + listOfNotNull(folder.itself(ids)), { browser.asked = null }) { browser.asked = null; browser.changes.delete(ids) } }
    }
    SaidBar(browser, Modifier.align(Alignment.BottomCenter))
    NotesWindows(browser.changes)
    if (browser.isSlow) Box(Modifier.fillMaxSize().padding(top = statusBar)) { LinearProgressIndicator(Modifier.fillMaxWidth().testTag("notes-slow")) }
}

/** The search in all folders, a page of its own. */
@Composable
private fun NotesSearch(view: NotesView, statusBar: Dp) {
    val browser = view.browser
    LaunchedEffect(browser) { browser.search() }
    SearchPage(browser.query, browser.found, Search, statusBar, browser::endSearch, NoteHit::id, place = browser.searchPlace) { i, n, hit -> Box(Modifier.padding(bottom = 2.dp)) { NoteHitRow(hit, i, n) { view.actions.onNote(hit.id) } } }
}

/** The open folder as a line, when it is to be deleted from its own menu. */
internal fun Folder.itself(ids: Set<String>) = at.id?.takeIf { it in ids }?.let { FolderLine(it, at.name, count, isInbox) }

/** One level gives way to the next: into a folder from the right, out of it from the left, without movement by fading. */
@Composable
private fun Levels(folder: Folder, content: @Composable (Folder) -> Unit) {
    val moves = IrisMotion.level.moves
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    AnimatedContent(folder, contentKey = { it.at.id }, label = "notes-level", transitionSpec = {
        val way = if (targetState.above.size > initialState.above.size) 1 else -1
        if (!moves) fadeIn(fade) togetherWith fadeOut(fade)
        else (slideInHorizontally(slide) { way * it / 4 } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { -way * it / 4 } + fadeOut(fade))
    }) { content(it) }
}
