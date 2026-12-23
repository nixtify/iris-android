package app.iris.ui.header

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

/**
 * A header of any content that floats above [content] and shrinks with [state] while the content scrolls underneath.
 *
 * @param header fills the height it is given; every size and alpha in it is a function of the collapse fraction, from 0 (fully
 *   open) to 1 (only the bar), so nothing in it jumps.
 * @param belowHeader an optional strip, for example tabs, that keeps its height and hangs on the header's lower edge.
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
        Box(Modifier.fillMaxWidth().height(height).onGloballyPositioned { state.placed(it.size.height) }) { header(state.collapseFraction) }
    }
}
