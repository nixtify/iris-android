package com.anisync.android.presentation.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll

/**
 * Keeps a chat list that is laid out from the bottom (newest line at index 0, `reverseLayout = true`) on its newest line.
 *
 * What grows at the bottom edge (a reply that replaces the working bubble, a card) needs nothing: the layout pushes the older
 * lines up by itself. A new line does, because the list keeps the line the reader was looking at, so [count] changing scrolls to
 * the bottom, smoothly, as long as the reader is following. The reader is following until they move the list themselves and let
 * go anywhere but at the newest line; coming back to the newest line, or sending a line ([newestIsMine]), follows again.
 *
 * Only the reader's own gestures decide that. Inserting a line moves the list's anchor and our own scrolling passes through other
 * positions, neither of them says anything about what the reader wants, and neither reaches the nested-scroll connection used here.
 */
@Composable
fun Modifier.followNewest(state: LazyListState, count: Int, newestIsMine: Boolean): Modifier {
    var following by remember { mutableStateOf(true) }
    var movedByReader by remember { mutableStateOf(false) }
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                movedByReader = true
                return Offset.Zero
            }
        }
    }
    // A drag and the fling after it are one movement: judge the place where the list comes to rest.
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { moving ->
            if (!moving && movedByReader) { movedByReader = false; following = !state.canScrollBackward }
        }
    }
    val mine by rememberUpdatedState(newestIsMine)
    LaunchedEffect(count) {
        if (mine) following = true
        if (following) state.animateScrollToItem(0)
    }
    return nestedScroll(connection)
}
