package app.iris.ui.header

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** A finger on the header moves the same header and the same list as one below it; a tap stays with what is under it. */
@Composable
private fun Modifier.scrollsWithTheList(state: CollapsibleHeaderState): Modifier = nestedScroll(state.connection).scrollable(
    state = state.list,
    orientation = Orientation.Vertical,
    overscrollEffect = null,
    reverseDirection = !state.reverseLayout,
    bringIntoViewSpec = StaysPut,
)

/** What gets the focus in the header is already on screen, and the list below has nothing to do with it. */
@OptIn(ExperimentalFoundationApi::class)
private val StaysPut = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

/**
 * A header of any content that floats above [content] and shrinks with [state] while the content scrolls underneath.
 *
 * @param header fills the height it is given; every size and alpha in it is a function of the collapse fraction, from 0 (fully
 *   open) to 1 (only the bar), so nothing in it jumps.
 * @param belowHeader an optional strip, for example tabs, that keeps its height and hangs on the header's lower edge.
 * The header can be swiped like the list itself; [belowHeader] cannot, so that tabs keep their own gestures.
 *
 * @param content receives the space the header and the strip take from the top; a list uses it as the top of its
 *   `contentPadding`. It has to scroll with the state's list, inside this layout, for the header to follow the finger.
 */
@Composable
fun CollapsibleHeaderLayout(
    state: CollapsibleHeaderState,
    header: @Composable (collapseFraction: Float) -> Unit,
    modifier: Modifier = Modifier,
    belowHeader: (@Composable () -> Unit)? = null,
    content: @Composable (topPadding: Dp) -> Unit,
) {
    val density = LocalDensity.current
    var belowPx by remember { mutableIntStateOf(0) }
    val height = with(density) { state.heightPx.toDp() }
    Box(modifier) {
        Box(Modifier.fillMaxSize().nestedScroll(state.connection)) {
            content(height + if (belowHeader == null) 0.dp else with(density) { belowPx.toDp() })
        }
        if (belowHeader != null) Box(
            Modifier.fillMaxWidth().offset { IntOffset(0, state.heightPx.roundToInt()) }.onSizeChanged { belowPx = it.height },
        ) { belowHeader() }
        Box(Modifier.fillMaxWidth().height(height).onGloballyPositioned { state.placed(it.size.height) }.scrollsWithTheList(state)) { header(state.collapseFraction) }
    }
}

/** For what changes on a part of the way only: 0 up to [from], 1 from [to] on, straight in between. */
internal fun ramp(value: Float, from: Float, to: Float) = ((value - from) / (to - from)).coerceIn(0f, 1f)
