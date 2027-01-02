package app.iris.ui.preview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The panel itself, whatever it shows: a strip, as high as its content, or large, and the finger that goes from one to the other
 * (docs/DESIGN.md, section 6). It is no dialog: chat, input bar and microphone stay in use beside it.
 *
 * @param key another one is another thing in the panel, which stands at its own height again.
 * @param pane what a screen reader says when it comes up.
 * @param closed only the strip, until the user opens it ([onOpen]).
 * @param at how high it stands at first.
 * @param strip all of it in one row; told whether that is what can be seen. [head], [content], which scrolls by itself, and [foot] are the open panel.
 */
@Composable
internal fun PanelFrame(
    key: Any,
    pane: String,
    room: Dp,
    keyboard: Boolean,
    modifier: Modifier = Modifier,
    rim: Color = Color.Transparent,
    closed: Boolean = false,
    onOpen: () -> Unit = {},
    at: PanelSize = PanelSize.PART,
    strip: @Composable (shown: Boolean) -> Unit,
    head: @Composable () -> Unit,
    content: @Composable () -> Unit,
    foot: @Composable (shown: Boolean) -> Unit,
) {
    var wish by rememberSaveable(key) { mutableStateOf(at) }
    fun wants(size: PanelSize) { wish = size; if (closed && size != PanelSize.STRIP) onOpen() }
    var sizes by remember(key) { mutableStateOf<PanelSizes?>(null) }
    val drag = remember(key) { AnchoredDraggableState(PanelSize.PART) }
    val scope = rememberCoroutineScope()
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val moves = IrisMotion.level.moves
    suspend fun go(to: PanelSize) { if (moves) drag.animateTo(to, spring) else drag.snapTo(to) }
    val size = sizes?.size
    LaunchedEffect(size) { if (size != null && drag.targetValue != size) go(size) }

    val isStrip = size == PanelSize.STRIP
    val dragged = Modifier.draggable(
        rememberDraggableState { drag.dispatchRawDelta(-it) }, Orientation.Vertical,
        onDragStopped = { velocity ->
            val heights = sizes?.heights.orEmpty()
            val to = settleAt(heights, drag.requireOffset(), -velocity) ?: return@draggable
            wants(to)
            scope.launch { go(to) }
        },
    )
    val opens = if (closed && !keyboard) Modifier.clickable(onClickLabel = stringResource(R.string.preview_open)) { wants(PanelSize.PART) } else Modifier
    val order = sizes?.heights?.keys?.sorted().orEmpty()
    val step = order.indexOf(size)
    val resize = listOf(R.string.preview_larger to step + 1, R.string.preview_smaller to step - 1).mapNotNull { (label, next) ->
        val to = order.getOrNull(next)?.takeIf { step >= 0 } ?: return@mapNotNull null
        CustomAccessibilityAction(stringResource(label)) { wants(to); true }
    }

    val least = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() } + PanelContentPadding * 2 + 8.dp
    Surface(
        modifier.fillMaxWidth().testTag("preview-panel").semantics { paneTitle = pane; isTraversalGroup = true; customActions = resize },
        shape = RoundedCornerShape(PanelMeasures.Corner), color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 2.dp, shadowElevation = 6.dp,
        border = BorderStroke(2.dp, rim),
    ) {
        // Both looks are always there, because the open one has to be measured to know whether it fits. Only one can be seen, touched and read out.
        Layout(listOf(
            { Box(dragged.then(opens).unseen(!isStrip)) { strip(isStrip) } },
            { Box(dragged.unseen(isStrip)) { head() } },
            { Box(Modifier.unseen(isStrip)) { content() } },
            { Box(Modifier.unseen(isStrip)) { foot(!isStrip) } },
        )) { (stripPart, headPart, contentPart, footPart), constraints ->
            val wide = constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
            val row = stripPart.first().measure(wide.copy(maxHeight = room.roundToPx().coerceAtLeast(0)))
            val head = headPart.first().measure(wide)
            val foot = footPart.first().measure(wide)
            val frame = head.height + foot.height
            val now = panelSizes(
                room.roundToPx(), PanelMeasures.Chat.roundToPx(), row.height, frame,
                contentPart.first().maxIntrinsicHeight(constraints.maxWidth), least.roundToPx(), keyboard, if (closed) PanelSize.STRIP else wish,
            )
            if (sizes != now) {
                // the first time it stands right at once; later a change of the size itself is animated, see above
                val stays = if (sizes == null) now.size else drag.targetValue.takeIf { it in now.heights } ?: now.size
                drag.updateAnchors(DraggableAnchors { now.heights.forEach { (size, height) -> size at height.toFloat() } }, stays)
                sizes = now
            }
            val height = drag.requireOffset().roundToInt()
            val open = now.heights.filterKeys { it != PanelSize.STRIP }.values.minOrNull() ?: frame
            val body = max(height, open)
            val inside = contentPart.first().measure(wide.copy(maxHeight = (body - frame).coerceAtLeast(0)))
            val opened = if (now.heights.size == 1 && height <= row.height) 0f else if (open <= row.height) 1f else ((height - row.height).toFloat() / (open - row.height)).coerceIn(0f, 1f)
            layout(constraints.maxWidth, height) {
                if (opened > 0f && (now.heights.size > 1 || height > row.height)) {
                    val seen = (opened * 2 - 1).coerceIn(0f, 1f)
                    head.placeWithLayer(0, 0) { alpha = seen }
                    inside.placeWithLayer(0, head.height) { alpha = seen }
                    foot.placeWithLayer(0, body - foot.height) { alpha = seen }
                }
                if (opened < 1f) row.placeWithLayer(0, 0) { alpha = (1 - opened * 2).coerceIn(0f, 1f) }
            }
        }
    }
}

/** The look that is not the current one stays in the layout, but nobody finds it there. */
private fun Modifier.unseen(unseen: Boolean): Modifier = if (unseen) clearAndSetSemantics {} else this

/** Where a panel of [height] comes to rest when it is let go with [velocity] (up is positive): a flick goes one step on, otherwise the nearest. */
internal fun settleAt(heights: Map<PanelSize, Int>, height: Float, velocity: Float): PanelSize? {
    val order = heights.entries.sortedBy { it.value }
    val nearest = order.minByOrNull { abs(it.value - height) } ?: return null
    return when {
        velocity > FLICK -> order.firstOrNull { it.value > height }
        velocity < -FLICK -> order.lastOrNull { it.value < height }
        else -> nearest
    }?.key ?: nearest.key
}

/** Pixels in a second. */
private const val FLICK = 600f
