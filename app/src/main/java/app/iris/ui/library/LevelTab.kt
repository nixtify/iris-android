package app.iris.ui.library

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.Dp
import app.iris.notes.Place
import app.iris.ui.header.BarAction
import app.iris.ui.header.PageTitle

/**
 * A tab of the menu that goes on into levels of its own, folders or lists, and has more to it than a page of entries. It comes in parts,
 * because it shares its header with the other tab (`LibraryFrame`).
 */
@Stable
internal interface LevelTab {
    /** The level that is open. Null until that is known. */
    val at: Place?
    /** The levels it lies in, from the top; empty there. */
    val above: List<Place>
    val isSelecting: Boolean
    val isSearching: Boolean
    fun list(level: String?): LazyListState
    fun open(level: String?)
    fun back()
    /** The tab gives way to the other one. */
    fun leave()

    @Composable fun title(): PageTitle
    fun bar(): List<BarAction>
    /** In the place of the header while something is selected. */
    @Composable fun Selection(statusBar: Dp)
    /** [top] is what the header covers. */
    @Composable fun Page(top: Dp)
    /** What lies over header and page: menus, buttons, what was done, and the windows. */
    @Composable fun BoxScope.Over(statusBar: Dp)
    /** In the place of everything else while [isSearching]. */
    @Composable fun Search(statusBar: Dp)
}
