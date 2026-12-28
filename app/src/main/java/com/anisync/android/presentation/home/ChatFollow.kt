package com.anisync.android.presentation.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout

/** Whether the reader is following the newest line. Moved only by the reader's gestures, by sending, and by [jumpToLatest]. */
@Stable
class ChatFollow {
    var following by mutableStateOf(true)
        internal set

    internal var movedByReader by mutableStateOf(false)

    /** Notices the reader's own scrolling, on the list or on what scrolls it from around it. */
    val reader = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            movedByReader = true
            return Offset.Zero
        }
    }

    /** Follows again and scrolls to the newest line. */
    suspend fun jumpToLatest(state: LazyListState) {
        following = true
        state.animateScrollToItem(0)
    }
}

@Composable
fun rememberChatFollow(): ChatFollow = rememberSaveable(saver = Kept) { ChatFollow() }

/** Whoever reads further up is still there when the phone was turned. */
private val Kept = Saver<ChatFollow, Boolean>({ it.following }, { ChatFollow().apply { following = it } })

/**
 * Keeps a chat list that is laid out from the bottom (newest line at index 0, `reverseLayout = true`) on its newest line.
 *
 * What grows at the bottom edge (a reply that replaces the ring, a card) needs nothing: the layout pushes the older
 * lines up by itself. A new line does, because the list keeps the line the reader was looking at, so [count] changing scrolls to
 * the bottom, smoothly, as long as the reader is following. The reader is following until they move the list themselves and let
 * go anywhere but at the newest line; coming back to the newest line, or sending a line (one more in [sent]), follows again.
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
    sent: Int,
    follow: ChatFollow = rememberChatFollow(),
): Modifier {
    // A drag and the fling after it are one movement: judge the place where the list comes to rest.
    LaunchedEffect(state, follow) {
        snapshotFlow { state.isScrollInProgress }.collect { moving ->
            if (!moving && follow.movedByReader) { follow.movedByReader = false; follow.following = !state.canScrollBackward }
        }
    }
    var sentBefore by remember { mutableIntStateOf(sent) }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(count, sent) {
        if (sent > sentBefore) follow.following = true
        sentBefore = sent
        // it opens at the newest line. Rolling there would aim at where that line stood before the older ones came
        if (follow.following && opened) state.animateScrollToItem(0)
        opened = true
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
    return nestedScroll(follow.reader)
}

/**
 * For the newest line of a list with [followNewest]: a reader who scrolled up inside a long answer keeps their place while it grows.
 *
 * The list holds the line by its bottom edge, so a line that got taller would push up what is being read. While the reader is not
 * following, the list therefore goes on with the height it knows, and what is new hangs out below, where the reader is not looking.
 * The new height and the scroll position that belongs to it are then set together, so that no frame shows one without the other;
 * not during a gesture, which this would end.
 */
@Composable
fun Modifier.growsBelowTheReader(state: LazyListState, follow: ChatFollow): Modifier {
    var known by remember { mutableIntStateOf(-1) }
    var measured by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state, follow) {
        snapshotFlow { Triple(measured, state.isScrollInProgress, follow.following) }.collect { (height, moving, following) ->
            if (known >= 0 && !following && height != known) {
                if (moving) return@collect
                if (state.firstVisibleItemIndex == 0) state.requestScrollToItem(0, (state.firstVisibleItemScrollOffset + height - known).coerceAtLeast(0))
            }
            known = height
        }
    }
    return layout { measurable, constraints ->
        val line = measurable.measure(constraints)
        measured = line.height
        layout(line.width, if (follow.following || known < 0) line.height else known) { line.place(0, 0) }
    }
}
