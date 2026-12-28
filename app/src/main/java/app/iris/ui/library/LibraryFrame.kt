@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.local.EntryKind
import app.iris.notes.NotesList
import app.iris.notes.NotesOver
import app.iris.notes.NotesSearch
import app.iris.notes.NotesSelection
import app.iris.notes.NotesView
import app.iris.notes.PathBar
import app.iris.notes.title
import app.iris.ui.header.CollapsibleHeaderLayout
import app.iris.ui.header.CollapsibleHeaderState
import app.iris.ui.header.PageHeader
import app.iris.ui.header.PageHeaderHeight
import app.iris.ui.header.PageTitle
import app.iris.ui.header.headerStrip
import app.iris.ui.header.rememberCollapsibleHeaderState
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import com.anisync.android.presentation.home.cards.entryIcon
import com.anisync.android.presentation.home.heroLook
import com.anisync.android.presentation.home.kindLabel

/** Between the tabs and the first entry of a page that stands at its start. */
internal val LibraryGap = 12.dp
private val TabHeight = 48.dp

/** Whether the list shows its first line completely. Unlike `canScrollBackward` it is also right before the list was ever laid out. */
internal val LazyListState.atStart: Boolean get() = firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0

/**
 * What the pages of a menu share: the header in the colour of the page, which gives way to the list, and the tabs below it, which
 * always stay. Only the [page] under them changes.
 *
 * @param open how many entries of a kind are still open. The notes count for themselves.
 * @param notes the page of the notes, which goes on into folders and has more to it than the others. Null in a menu without them.
 * @param page gets the space header and tabs cover at the top.
 */
@Composable
internal fun LibraryFrame(
    kinds: List<EntryKind>,
    kind: EntryKind,
    open: (EntryKind) -> Int,
    notes: NotesView?,
    header: CollapsibleHeaderState,
    statusBar: Dp,
    onBack: () -> Unit,
    onKind: (EntryKind) -> Unit,
    page: @Composable (EntryKind, Dp) -> Unit,
) {
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val inFront = notes.takeIf { kind == EntryKind.NOTE }
    if (inFront != null) HeaderOfLevels(inFront, header)
    Crossfade(inFront?.browser?.isSearching == true, animationSpec = fade, label = "library-search") { searching ->
        if (searching && notes != null) NotesSearch(notes, statusBar)
        else Box(Modifier.fillMaxSize()) {
            CollapsibleHeaderLayout(
                header,
                header = { collapsed ->
                    if (inFront?.isSelecting == true) NotesSelection(inFront, statusBar)
                    else PageHeader(inFront?.title() ?: titleOf(kind, open(kind)), collapsed, statusBar, inFront?.let { it::back } ?: onBack, Modifier.testTag("library-header"), inFront?.bar().orEmpty())
                },
                belowHeader = {
                    val folder = inFront?.folder?.takeUnless { it.isTop }
                    if (folder == null) KindTabs(kinds, kind, onKind)
                    else Box(Modifier.fillMaxSize().headerStrip(LibraryGap)) {
                        val top = stringResource(R.string.local_notes)
                        PathBar(folder.above.map { if (it.id == null) it.copy(name = top) else it }, inFront.browser::open)
                    }
                },
                belowHeight = TabHeight,
            ) { top ->
                AnimatedContent(targetState = kind, transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }, label = "library-tab") { if (it == EntryKind.NOTE && notes != null) NotesList(notes, top) else page(it, top) }
            }
            if (inFront != null) NotesOver(inFront, statusBar)
        }
    }
}

@Composable
private fun titleOf(kind: EntryKind, count: Int): PageTitle {
    val (accent, shape) = heroLook(kind)
    return PageTitle(stringResource(kindLabel(kind)), pluralStringResource(R.plurals.library_entry_count, count, count), entryIcon(kind), accent, shape)
}

/** The header between its two heights over the [list]. While something is [selecting] there is only its bar. */
@Composable
internal fun rememberLibraryHeader(list: ScrollableState, statusBar: Dp, selecting: Boolean): CollapsibleHeaderState {
    val bar = statusBar + PageHeaderHeight.Bar
    val open by animateDpAsState(if (selecting) bar else statusBar + PageHeaderHeight.Open, IrisMotion.moveOrFade(MaterialTheme.motionScheme.defaultSpatialSpec()), label = "library-header")
    return rememberCollapsibleHeaderState(list, bar, open.coerceAtLeast(bar))
}

/** Another folder opens with the header that belongs to the place its list stands at. A change of the tab is up to the menu. */
@Composable
private fun HeaderOfLevels(notes: NotesView, header: CollapsibleHeaderState) {
    val at = notes.folder?.at
    var before by remember(notes.browser) { mutableStateOf(at) }
    LaunchedEffect(at?.id) {
        if (before != null && before?.id != at?.id) { if (notes.browser.list(at?.id).atStart) header.expand() else header.collapse() }
        before = at
    }
}

/** The tabs as one connected group of toggle buttons: equal widths, one line each, nothing that changes size. */
@Composable
private fun KindTabs(kinds: List<EntryKind>, selected: EntryKind, onSelect: (EntryKind) -> Unit) {
    // Large type on a narrow phone: the label needs the room the icon would take.
    val roomy = LocalConfiguration.current.screenWidthDp >= 360 * LocalDensity.current.fontScale
    Row(
        Modifier.fillMaxWidth().headerStrip(LibraryGap).padding(horizontal = 16.dp).testTag("library-tabs"),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        kinds.forEachIndexed { index, kind ->
            ToggleButton(
                checked = kind == selected,
                onCheckedChange = { onSelect(kind) },
                modifier = Modifier.weight(1f).height(TabHeight).semantics { role = Role.Tab }.testTag("library-tab-${kind.name}"),
                shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                if (roomy) { Icon(entryIcon(kind), null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
                Text(
                    stringResource(kindLabel(kind)), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = MaterialTheme.typography.titleSmall.fontSize),
                )
            }
        }
    }
}
