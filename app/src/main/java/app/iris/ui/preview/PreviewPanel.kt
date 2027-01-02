package app.iris.ui.preview

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lengths of the panel that its neighbours need too. */
internal object PanelMeasures {
    val Strip = 64.dp
    val Corner = 28.dp
    /** Between the panel and the input bar. */
    val Gap = 8.dp
    /** Of the chat this much stays visible, two lines. */
    val Chat = 96.dp
    /** Under this width, or from this font scale on, the panel leaves out what is only nice to have. */
    const val COMPACT_WIDTH = 360
    const val COMPACT_FONT = 1.3f
    /** So long the ✓ of a new question takes no touch: nobody has read it before. */
    const val UNTOUCHED_MS = 500L
}

/**
 * The place of the panel between chat and input bar. Shows [asked], fades over to the next question and leaves when there is none.
 * What is on its way out takes no taps. [room]: the height between the top bar and the input bar, of which the slot also takes the gap below.
 * [closed]: only one row of it, until the user opens it ([onOpen]). [beside]: a second question that waits, as one line above ([onLook]).
 * [onPropose]: asks for a new proposal after something stood in the way of a yes.
 */
@Composable
internal fun PreviewPanelSlot(asked: PanelQuestion?, room: Dp, keyboard: Boolean, onConfirm: (String) -> Unit, onCancel: (String) -> Unit, modifier: Modifier = Modifier, closed: Boolean = false, onOpen: () -> Unit = {}, beside: PanelQuestion? = null, onLook: (String) -> Unit = {}, onPropose: (String) -> Unit = {}) {
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val moves = IrisMotion.level.moves
    val resize = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val travel = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    // little room and a keyboard: the line that only waits gives way first
    val line = beside?.takeIf { asked != null && (!keyboard || room >= PanelMeasures.Strip + PanelMeasures.Chat + WaitHeight) }
    var lineHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    Column(modifier) {
    line?.let { WaitLine(it, Modifier.onSizeChanged { size -> lineHeight = with(density) { size.height.toDp() } }.padding(bottom = PanelMeasures.Gap)) { onLook(it.question.id) } }
    AnimatedContent(
        // on its lower edge: while the place grows or shrinks, the panel stays above the input bar
        asked, contentAlignment = Alignment.BottomCenter, contentKey = { it?.question?.id }, label = "preview",
        transitionSpec = {
            // it comes up from the input bar and goes back there; between two questions nothing travels
            val opens = initialState == null; val closes = targetState == null
            ContentTransform(
                if (opens && moves) fadeIn(fade) + slideInVertically(travel) { it / 3 } else fadeIn(fade),
                if (closes && moves) fadeOut(fade) + slideOutVertically(travel) { it / 3 } else fadeOut(fade),
                sizeTransform = SizeTransform(clip = false) { _, _ -> if (moves) resize else snap() },
            )
        },
    ) { shown ->
        // as wide as the panel, so that the place only ever changes its height
        if (shown == null) return@AnimatedContent Spacer(Modifier.fillMaxWidth())
        val live = shown.question.id == asked?.question?.id
        val free = room - PanelMeasures.Gap - if (line != null) lineHeight else 0.dp
        PreviewPanel(shown, free, keyboard, { if (live) onConfirm(shown.question.id) }, { if (live) onCancel(shown.question.id) }, Modifier.padding(bottom = PanelMeasures.Gap).then(if (live) Modifier else Modifier.clearAndSetSemantics {}), closed && live, onPropose = { if (live) onPropose(shown.question.id) }) { if (live) onOpen() }
    }
    }
}

/** What Iris wants to do, for the user to confirm or to cancel. It is no dialog: chat, input bar and microphone stay in use beside it. */
@Composable
internal fun PreviewPanel(asked: PanelQuestion, room: Dp, keyboard: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier, closed: Boolean = false, onPropose: () -> Unit = {}, onOpen: () -> Unit = {}) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val compact = configuration.screenWidthDp < PanelMeasures.COMPACT_WIDTH || LocalDensity.current.fontScale >= PanelMeasures.COMPACT_FONT
    val preview = remember(asked.question.action, asked.question.args, asked.question.consent, asked.question.draft, asked.conflicts, configuration) { ActionPreviews(context).of(asked.question, asked.conflicts) }
    val words = PanelWords.of(asked, preview)

    // It may come up, or take the place of another question, right under a finger that meant something else.
    var settled by remember(asked.question.id) { mutableStateOf(false) }
    LaunchedEffect(asked.question.id) { delay(PanelMeasures.UNTOUCHED_MS); settled = true }

    var wish by rememberSaveable(asked.question.id) { mutableStateOf(PanelSize.PART) }
    fun wants(size: PanelSize) { wish = size; if (closed && size != PanelSize.STRIP) onOpen() }
    var sizes by remember(asked.question.id) { mutableStateOf<PanelSizes?>(null) }
    val drag = remember(asked.question.id) { AnchoredDraggableState(PanelSize.PART) }
    val scope = rememberCoroutineScope()
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val moves = IrisMotion.level.moves
    suspend fun go(to: PanelSize) { if (moves) drag.animateTo(to, spring) else drag.snapTo(to) }
    val size = sizes?.size
    LaunchedEffect(size) { if (size != null && drag.targetValue != size) go(size) }

    val strip = size == PanelSize.STRIP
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
    val at = order.indexOf(size)
    val resize = listOf(R.string.preview_larger to at + 1, R.string.preview_smaller to at - 1).mapNotNull { (label, next) ->
        val to = order.getOrNull(next)?.takeIf { at >= 0 } ?: return@mapNotNull null
        CustomAccessibilityAction(stringResource(label)) { wants(to); true }
    }

    val rim by animateColorAsState(if (asked.phase == PanelPhase.ASKED) MaterialTheme.colorScheme.primary else Color.Transparent, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "rim")
    val least = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() } + PanelContentPadding * 2 + 8.dp
    Surface(
        modifier.fillMaxWidth().testTag("preview-panel").semantics { paneTitle = words.pane; isTraversalGroup = true; customActions = resize },
        shape = RoundedCornerShape(PanelMeasures.Corner), color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 2.dp, shadowElevation = 6.dp,
        border = BorderStroke(2.dp, rim),
    ) {
        // Both looks are always there, because the open one has to be measured to know whether it fits. Only one can be seen, touched and read out.
        Layout(listOf(
            { Box(dragged.then(opens).unseen(!strip)) { PanelStrip(asked, preview, words, compact, settled, onConfirm, onCancel, speaks = strip && keyboard, takesFocus = strip && !keyboard, onPropose) } },
            { Box(dragged.unseen(strip)) { PanelHead(asked, preview, words, compact) } },
            { Box(Modifier.unseen(strip)) { PanelContent(preview, compact) } },
            { Box(Modifier.unseen(strip)) { PanelFoot(asked, compact, settled, onConfirm, onCancel, takesFocus = !strip, onPropose) } },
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
            val content = contentPart.first().measure(wide.copy(maxHeight = (body - frame).coerceAtLeast(0)))
            val opened = if (now.heights.size == 1 && height <= row.height) 0f else if (open <= row.height) 1f else ((height - row.height).toFloat() / (open - row.height)).coerceIn(0f, 1f)
            layout(constraints.maxWidth, height) {
                if (opened > 0f && (now.heights.size > 1 || height > row.height)) {
                    val seen = (opened * 2 - 1).coerceIn(0f, 1f)
                    head.placeWithLayer(0, 0) { alpha = seen }
                    content.placeWithLayer(0, head.height) { alpha = seen }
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
