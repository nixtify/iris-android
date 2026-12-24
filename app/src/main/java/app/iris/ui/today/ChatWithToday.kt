package app.iris.ui.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.today.DayNow
import app.iris.ui.header.CollapsibleHeaderLayout
import app.iris.ui.header.HeaderReopen
import com.anisync.android.presentation.home.ChatFollow

/**
 * The chat under the day: [content] with the header that gives way to it (docs/DESIGN.md, section 5).
 *
 * @param list the chat's list, laid out from the bottom. [content] has to use the padding it is given as the top of the list's.
 * @param keyboard whether the keyboard is on screen; the header is then only its bar.
 * @param panel whether the preview panel is open; the header is then only its bar, and stays that afterwards.
 * @param bottomAtRest the bottom of the list's padding without the keyboard, also while the real one still follows the keyboard down.
 * @param reopen when the header opens again while the reader goes back to older lines.
 * @param onWeek a tap on the weather.
 */
@Composable
fun ChatWithToday(
    day: DayNow?,
    list: LazyListState,
    follow: ChatFollow,
    keyboard: Boolean,
    bottomAtRest: Dp,
    panel: Boolean = false,
    reopen: HeaderReopen,
    onWeek: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (topPadding: Dp) -> Unit,
) {
    val today = day?.takeIf { it.saysSomething }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bar = statusBar + BarHeight
    val state = rememberTodayState(list, follow, today, keyboard, panel, bottomAtRest, bar, reopen)
    val header = state.header
    // The chat never gets less than half of the window.
    val most = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height / 2).toDp() }
    val barPx = with(LocalDensity.current) { bar.roundToPx() }
    val canOpen = today != null && !state.held && state.openPx > barPx
    val openShare = { ((header.heightPx - barPx) / (state.openPx - barPx).coerceAtLeast(1)).coerceIn(0f, 1f) }
    val page = MaterialTheme.colorScheme.background
    val hidden by animateFloatAsState(if (list.canScrollForward) 1f else 0f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "hidden")
    CollapsibleHeaderLayout(
        state = header,
        modifier = modifier.fillMaxSize().nestedScroll(follow.reader).pointerInput(state) {
            awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); state.touched = true }
        },
        header = {
            TodayHeader(
                today = today,
                named = state.named,
                open = canOpen && header.isOpen,
                atRestAsBar = header.collapseFraction == 1f,
                statusBar = statusBar,
                most = most,
                onToggle = if (canOpen) ({ if (header.isOpen) header.collapse() else header.expand() }) else null,
                onWeek = onWeek,
                onOpenHeight = { state.openPx = it; state.dayMeasured = today != null },
                modifier = Modifier.testTag("today"),
                openShare = openShare,
                actions = actions,
            )
        },
        content = { top ->
            Box(Modifier.fillMaxSize()) {
                content(top)
                // Where the header has the colour of the page, older lines dissolve under it. The bar has its own colour and an edge.
                Box(
                    Modifier.padding(top = top).fillMaxWidth().height(24.dp).graphicsLayer { alpha = hidden * if (today?.hasLine != true || state.named) 1f else openShare() }
                        .background(Brush.verticalGradient(listOf(page, Color.Transparent))),
                )
            }
        },
    )
}
