package app.iris.ui.header

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import app.iris.ui.motion.LocalMotionLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** When a collapsed header opens again under the finger. A tap ([CollapsibleHeaderState.expand]) always opens it. */
enum class HeaderReopen {
    /** Only once the list is at its upper end, so that reading back leaves the whole screen to the list. */
    AtOldest,

    /** As soon as the finger goes back towards older lines, wherever the list stands. */
    OnScrollBack,
}

/**
 * The height of a header that gives way to the list under it, and what moves it: the finger on the list or on the header, [expand] and [collapse].
 *
 * Under the finger the height follows the scroll without any spring, written in the nested-scroll callback itself: what is
 * reported as consumed is exactly what the header moved. What it does not need goes on to the list and to whatever surrounds the
 * header, for example a pull gesture that starts once the header is fully open. Let go in between, it settles on the nearer end.
 *
 * The state keeps how far the header is open, not its height, so a header whose heights change (other content, a turned
 * phone, a larger display size) stays open, closed or in between.
 */
@Stable
class CollapsibleHeaderState internal constructor(
    open: Boolean,
    internal val list: ScrollableState,
    private val scope: CoroutineScope,
) {
    /** 1 fully open, 0 only the bar. */
    private var share by mutableFloatStateOf(if (open) 1f else 0f)

    private var minPx by mutableFloatStateOf(0f)
    private var maxPx by mutableFloatStateOf(0f)
    internal var reopen by mutableStateOf(HeaderReopen.AtOldest)
    internal var reverseLayout by mutableStateOf(false)
    /** False when nothing may travel by itself (`MotionLevel.REDUCED`): the header is at the end it is sent to at once. */
    internal var travels = true

    private val range: Float get() = (maxPx - minPx).coerceAtLeast(0f)

    /** The header's height in pixels, on the way as well as at rest. */
    val heightPx: Float get() = minPx + share * range

    /** 0 fully open, 1 collapsed to the bar. A header with nothing to collapse counts as collapsed. */
    val collapseFraction: Float get() = if (range == 0f) 1f else 1f - share

    /** Whether the header is open or on its way there; what a button that toggles it asks. */
    var isOpen by mutableStateOf(open)
        private set

    private var moving: Job? = null
    /** Sent somewhere by [expand] or [collapse]; until the next finger, a fling that is still running does not move the header. */
    private var sent = false
    /** Counts what the finger did to the header, so that it settles after every touch, also one too short to be seen as a scroll. */
    private var touches by mutableIntStateOf(0)

    /** Whether what grows now pushes the lines along, see [pushesLines]. */
    private var pushing = false
    /** The height the list has been laid out with. */
    internal var placedPx = 0
        private set

    /**
     * A list that starts at the top is pushed by a growing header on its own, because its lines hang on the padding. One laid out
     * from the bottom stays where it is, and the header would grow over the oldest line just as the finger pulls it into view.
     * So at the upper end the list goes along. Not while it also shows its newest line: that one stays in place.
     */
    private fun pushesLines() = reverseLayout && listAtUpperEnd && list.canScrollBackward

    /** The heights it moves between. An open header that may be higher now grows like one that is opening, and pushes the lines like it. */
    internal fun limits(min: Float, max: Float) = Snapshot.withoutReadObservation {
        if (max > maxPx && share > 0f && pushesLines()) pushing = true
        minPx = min
        maxPx = max
    }

    /** The header has been laid out with [height] pixels, and the list with the padding that goes with it; nothing is drawn yet. */
    internal fun placed(height: Int) {
        val grown = height - placedPx
        placedPx = height
        if (pushing && grown > 0) list.dispatchRawDelta(grown.toFloat())
        if (share == 0f || share == 1f) pushing = false
    }

    /** Opens the header, wherever the list stands; the lines on screen stay where they are, except at the upper end, where the header pushes them. A finger on the list takes over. */
    fun expand() = send(open = true)

    /** Collapses the header to its bar. A finger on the list takes over. */
    fun collapse() = send(open = false)

    private fun send(open: Boolean) {
        sent = true
        moveTo(open)
    }

    private fun moveTo(open: Boolean) {
        moving?.cancel()
        isOpen = open
        pushing = open && pushesLines()
        val target = if (open) 1f else 0f
        if (!travels || range == 0f) { share = target; return }
        if (share == target) return
        // The spring ends a hundredth of a pixel from its target; the default would end it a hundredth of the way, a visible step.
        val settle = spring(stiffness = Spring.StiffnessMedium, visibilityThreshold = .01f / range)
        moving = scope.launch { animate(share, target, animationSpec = settle) { value, _ -> share = value.coerceIn(0f, 1f) } }
    }

    /** Grows or shrinks by up to [delta] pixels and says how many it took. */
    private fun drag(delta: Float): Offset {
        // Also when there is less room than the bar needs, for example in half of a split screen: it stays the bar.
        if (range == 0f) return Offset.Zero
        val from = heightPx
        val to = (from + delta).coerceIn(minPx, maxPx)
        if (to == from) return Offset.Zero
        touches++
        if (delta > 0f) pushing = pushesLines()
        share = when (to) { maxPx -> 1f; minPx -> 0f; else -> (to - minPx) / range }
        noteEnd()
        return Offset(0f, to - from)
    }

    /** At an end it is what it looks like, also when it was on its way to the other one. */
    private fun noteEnd() { if (share == 0f || share == 1f) isOpen = share == 1f }

    /** Whether the list shows its upper end. A list laid out from the bottom has its upper end where a normal one has its lower. */
    private val listAtUpperEnd: Boolean get() = if (reverseLayout) !list.canScrollForward else !list.canScrollBackward

    /** Hands the header a scroll it may take part in. False while it is on its way and only a fling asks. */
    private fun takesPart(source: NestedScrollSource): Boolean {
        if (source == NestedScrollSource.UserInput) sent = false else if (sent) return false
        if (moving?.isActive == true) { moving?.cancel(); touches++; noteEnd() }
        return true
    }

    internal val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val delta = available.y
            if (delta == 0f || !takesPart(source)) return Offset.Zero
            // Between its two ends the header stays with the finger, both ways. This also carries it through an opening at the
            // upper end: its own growth is added to the list's padding, after which the list is no longer at that end.
            val opens = reopen == HeaderReopen.OnScrollBack || listAtUpperEnd || share > 0f
            return if (delta < 0f || opens) drag(delta) else Offset.Zero
        }

        /** What the list could not use on its way up: a fling that arrives at the upper end opens the header with the rest. */
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
            if (available.y > 0f && takesPart(source)) drag(available.y) else Offset.Zero
    }

    /** Settles on the nearer end whenever the list has come to rest and the header stands in between. Runs with the layout. */
    internal suspend fun settle() {
        snapshotFlow { if (list.isScrollInProgress) null else touches }.collect { resting ->
            if (resting != null && !sent && moving?.isActive != true && share > 0f && share < 1f) moveTo(share > .5f)
        }
    }

    internal companion object {
        fun saver(list: ScrollableState, scope: CoroutineScope) = Saver<CollapsibleHeaderState, Boolean>(
            save = { it.isOpen },
            restore = { CollapsibleHeaderState(it, list, scope) },
        )
    }
}

/**
 * The state of a header between [minHeight] and [maxHeight] over the list scrolled by [list]; it survives turning the phone and
 * leaving the screen.
 *
 * @param reverseLayout as given to the list. In a list laid out from the bottom, like the chat, the upper end is the one it
 *   scrolls forward to.
 */
@Composable
fun rememberCollapsibleHeaderState(
    list: ScrollableState,
    minHeight: Dp,
    maxHeight: Dp,
    reopen: HeaderReopen = HeaderReopen.AtOldest,
    reverseLayout: Boolean = false,
    initiallyOpen: Boolean = true,
): CollapsibleHeaderState {
    val scope = rememberCoroutineScope()
    val state = rememberSaveable(list, saver = CollapsibleHeaderState.saver(list, scope)) { CollapsibleHeaderState(initiallyOpen, list, scope) }
    state.reopen = reopen
    state.reverseLayout = reverseLayout
    state.travels = LocalMotionLevel.current.moves
    with(LocalDensity.current) { state.limits(minHeight.toPx(), maxHeight.toPx()) }
    LaunchedEffect(state) { state.settle() }
    return state
}
