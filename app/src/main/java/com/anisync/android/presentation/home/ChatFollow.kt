package com.anisync.android.presentation.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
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

/** Whether the reader is following the newest line. Moved only by the reader's gestures, by sending, and by [jumpToLatest]. */
@Stable
class ChatFollow {
    var following by mutableStateOf(true)
        internal set

    /** Follows again and scrolls to the newest line. */
    suspend fun jumpToLatest(state: LazyListState) {
        following = true
        state.animateScrollToItem(0)
    }
}

@Composable
fun rememberChatFollow(): ChatFollow = remember { ChatFollow() }

/**
 * Keeps a chat list that is laid out from the bottom (newest line at index 0, `reverseLayout = true`) on its newest line.
 *
 * What grows at the bottom edge (a reply that replaces the working bubble, a card) needs nothing: the layout pushes the older
 * lines up by itself. A new line does, because the list keeps the line the reader was looking at, so [count] changing scrolls to
 * the bottom, smoothly, as long as the reader is following. The reader is following until they move the list themselves and let
 * go anywhere but at the newest line; coming back to the newest line, or sending a line ([newestIsMine]), follows again.
 *
 * Whether the reader follows is kept in [ChatFollow], independent of the line count: a card that opens, grows, or is replaced by
 * another one (same count, different key), or a composer that gets taller, changes sizes without adding a line. While following,
 * every such change that leaves the list off its newest line brings it back (never in the middle of a gesture or of our own
 * scroll). [ChatFollow.jumpToLatest] is the explicit way back, for a "jump to latest" control.
 *
 * Only the reader's own gestures decide that. Inserting a line moves the list's anchor and our own scrolling passes through other
 * positions, neither of them says anything about what the reader wants, and neither reaches the nested-scroll connection used here.
 */
@Composable
fun Modifier.followNewest(
    state: LazyListState,
    count: Int,
    newestIsMine: Boolean,
    follow: ChatFollow = rememberChatFollow(),
): Modifier {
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
            if (!moving && movedByReader) { movedByReader = false; follow.following = !state.canScrollBackward }
        }
    }
    val mine by rememberUpdatedState(newestIsMine)
    LaunchedEffect(count) {
        if (mine) follow.following = true
        if (follow.following) state.animateScrollToItem(0)
    }
    // Sizes change without a new line: a card opens or is replaced, a reply grows, the controls above the end get taller.
    // Whatever moved the list off its newest line, a follower goes back to it.
    LaunchedEffect(state) {
        snapshotFlow {
            val info = state.layoutInfo
            listOf(
                info.totalItemsCount, info.viewportEndOffset - info.viewportStartOffset, info.afterContentPadding,
                info.visibleItemsInfo.firstOrNull { it.index == 0 }?.size ?: -1, info.visibleItemsInfo.firstOrNull()?.key.hashCode(),
            )
        }.collect {
            if (follow.following && !state.isScrollInProgress && state.canScrollBackward) state.scrollToItem(0)
        }
    }
    return nestedScroll(connection)
}
