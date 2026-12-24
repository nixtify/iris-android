package app.iris.ui.today

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import app.iris.today.DayNow
import app.iris.ui.header.CollapsibleHeaderState
import app.iris.ui.header.HeaderReopen
import app.iris.ui.header.rememberCollapsibleHeaderState
import app.iris.ui.motion.IrisMotion
import com.anisync.android.presentation.home.ChatFollow
import kotlinx.coroutines.flow.first

/**
 * When the header of the chat opens and closes by itself:
 *
 * - It opens once, when the day is known for the first time, if nobody has touched the screen yet and the chat leaves room.
 * - It makes room: when a line comes or the newest one grows, the chat no longer fits under the open header, and the reader
 *   follows the newest line. Opened again by hand, it stays until the next new line.
 * - While the keyboard is there, it is the bar, and afterwards what it was before.
 * - When the chat starts empty again after a pause, it opens.
 * - A question in the preview panel closes it: while that is open it is the bar, and it does not open by itself after it.
 *
 * Everything else is the finger's and [CollapsibleHeaderState]'s.
 */
@Stable
class TodayState internal constructor(settled: Boolean, byHand: Boolean, openPx: Int) {
    /** How high the header is when fully open, as last measured; 0 before the first time. */
    internal var openPx by mutableIntStateOf(openPx)
    /** [openPx] is the height of a day, not of a header that knows nothing yet. */
    internal var dayMeasured by mutableStateOf(false)
    /** The one opening by itself is over, whether it happened or not. */
    internal var decided by mutableStateOf(settled)
    /** The bar says the name until the day has had its first appearance, so that it does not flash up on the way there. */
    internal var named by mutableStateOf(!settled)
    /** A person opened it since the last new line. */
    internal var byHand by mutableStateOf(byHand)
    internal var touched = false
    /** The list's bottom padding once the keyboard is gone. */
    internal var bottomAtRestPx by mutableIntStateOf(0)
    /** The keyboard or the preview panel holds the header at the height of its bar. */
    internal var held by mutableStateOf(false)
    private var openingItself = false

    internal lateinit var header: CollapsibleHeaderState
    internal lateinit var list: LazyListState
    internal lateinit var follow: ChatFollow

    private val wholeChatIsLaidOut get() = list.layoutInfo.run { visibleItemsInfo.size == totalItemsCount }

    /**
     * Whether the whole chat has room between the open header and the controls. Judged by what the lines need, not by whether the
     * list scrolls right now: its bottom may still be on the way down with the keyboard, and the header at any height.
     */
    private fun fitsUnderTheOpenHeader(): Boolean {
        val info = list.layoutInfo
        if (!wholeChatIsLaidOut) return false
        val newest = info.visibleItemsInfo.firstOrNull() ?: return true
        val oldest = info.visibleItemsInfo.last()
        val gap = info.afterContentPadding - header.placedPx
        return openPx + gap + (oldest.offset + oldest.size - newest.offset) + bottomAtRestPx <= info.viewportSize.height
    }

    /** The day is known for the first time. */
    internal suspend fun appear() {
        snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
        decided = true
        try {
            // The bar is all there is room for in the window.
            if (openPx <= header.heightPx) return
            if (touched || held || !fitsUnderTheOpenHeader()) return
            openingItself = true
            header.expand()
            snapshotFlow { header.isOpen && header.collapseFraction > 0f }.first { !it }
        } finally {
            named = false
        }
    }

    /** The chat starts empty, with the day open, whatever the header was before. A hand that comes first is not disturbed. */
    internal suspend fun startAgain() {
        touched = false
        snapshotFlow { dayMeasured && decided && !held }.first { it }
        if (!touched && !header.isOpen) { openingItself = true; header.expand() }
        byHand = false
    }

    internal suspend fun noticeHands() {
        var open = header.isOpen
        snapshotFlow { header.isOpen }.collect { now ->
            if (now && !open) { byHand = !openingItself; openingItself = false }
            open = now
        }
    }

    private var lines = -1
    internal suspend fun makeRoom() {
        // What the list has laid out, not what it is about to: the room is judged by the same layout.
        snapshotFlow { list.layoutInfo.run { totalItemsCount to visibleItemsInfo.firstOrNull { it.index == 0 }?.size } }.collect { (count, _) ->
            if (lines in 0 until count) byHand = false
            lines = count
            if (!held) giveWay()
        }
    }

    private fun giveWay() {
        if (header.isOpen && !byHand && follow.following && !fitsUnderTheOpenHeader()) header.collapse()
    }

    internal suspend fun hold(shown: Boolean) {
        // Judged before the header comes back, so that it does not open only to close again. What the keyboard still pushes out
        // of sight cannot be judged yet, but it comes back with the last of the keyboard.
        if (!shown && held && header.isOpen) {
            snapshotFlow { wholeChatIsLaidOut || list.layoutInfo.beforeContentPadding <= bottomAtRestPx + 1 }.first { it }
            giveWay()
        }
        held = shown
    }

    internal companion object {
        val Saver = listSaver<TodayState, Int>(
            save = { listOf(if (it.decided) 1 else 0, if (it.byHand) 1 else 0, it.openPx) },
            restore = { (decided, byHand, openPx) -> TodayState(decided == 1, byHand == 1, openPx) },
        )
    }
}

/** @param reopen the one place that says when the header opens again on the way back to older lines. */
@Composable
internal fun rememberTodayState(list: LazyListState, follow: ChatFollow, today: DayNow?, keyboard: Boolean, panel: Boolean, bottomAtRest: Dp, barHeight: Dp, reopen: HeaderReopen): TodayState {
    val state = rememberSaveable(saver = TodayState.Saver) { TodayState(false, false, 0) }
    val density = LocalDensity.current
    val barPx = with(density) { barHeight.roundToPx() }
    val canOpen = today != null && state.openPx > barPx
    val target = if (canOpen && !state.held) state.openPx.toFloat() else barPx.toFloat()
    // Other content, or the keyboard: an open header goes to its new height instead of jumping there.
    val most by animateFloatAsState(target, if (IrisMotion.level.moves) spring(stiffness = Spring.StiffnessMedium) else snap(), label = "today")
    state.list = list
    state.follow = follow
    state.bottomAtRestPx = with(density) { bottomAtRest.roundToPx() }
    state.header = rememberCollapsibleHeaderState(list, barHeight, with(density) { most.toDp() }, reopen, reverseLayout = true, initiallyOpen = false)
    LaunchedEffect(state, state.dayMeasured) { if (state.dayMeasured && !state.decided) state.appear() }
    LaunchedEffect(state, state.header) { state.noticeHands() }
    LaunchedEffect(state, state.header) { state.makeRoom() }
    LaunchedEffect(state, keyboard, panel) {
        if (panel) state.header.collapse()
        state.hold(keyboard || panel)
    }
    return state
}
