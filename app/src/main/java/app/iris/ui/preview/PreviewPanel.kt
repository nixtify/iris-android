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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.ui.motion.IrisMotion
import kotlinx.coroutines.delay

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

/** What stands in the place of the panel: a question, or something the user wanted to look at. */
private data class InPanel(val asked: PanelQuestion?, val view: (@Composable (Modifier) -> Unit)?) {
    val key: Any? get() = asked?.question?.id ?: view?.let { InPanel::class }
}

/**
 * The place of the panel between chat and input bar. Shows [asked], fades over to the next question and leaves when there is none.
 * Without a question it shows [view], a [PanelFrame] with the modifier it is given.
 * What is on its way out takes no taps. [room]: the height between the top bar and the input bar, of which the slot also takes the gap below.
 * [closed]: only one row of it, until the user opens it ([onOpen]).
 */
@Composable
internal fun PreviewPanelSlot(asked: PanelQuestion?, room: Dp, keyboard: Boolean, onConfirm: (String) -> Unit, onCancel: (String) -> Unit, modifier: Modifier = Modifier, closed: Boolean = false, onOpen: () -> Unit = {}, view: (@Composable (Modifier) -> Unit)? = null) {
    val target = InPanel(asked, view.takeIf { asked == null })
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val moves = IrisMotion.level.moves
    val resize = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val travel = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    AnimatedContent(
        // on its lower edge: while the place grows or shrinks, the panel stays above the input bar
        target, modifier, contentAlignment = Alignment.BottomCenter, contentKey = { it.key }, label = "preview",
        transitionSpec = {
            // it comes up from the input bar and goes back there; between two questions nothing travels
            val opens = initialState.key == null; val closes = targetState.key == null
            ContentTransform(
                if (opens && moves) fadeIn(fade) + slideInVertically(travel) { it / 3 } else fadeIn(fade),
                if (closes && moves) fadeOut(fade) + slideOutVertically(travel) { it / 3 } else fadeOut(fade),
                sizeTransform = SizeTransform(clip = false) { _, _ -> if (moves) resize else snap() },
            )
        },
    ) { shown ->
        // as wide as the panel, so that the place only ever changes its height
        if (shown.key == null) return@AnimatedContent Spacer(Modifier.fillMaxWidth())
        val live = shown.key == target.key
        val place = Modifier.padding(bottom = PanelMeasures.Gap).then(if (live) Modifier else Modifier.clearAndSetSemantics {})
        val question = shown.asked ?: return@AnimatedContent shown.view!!(if (live) place else place.untouchable(true))
        PreviewPanel(question, room - PanelMeasures.Gap, keyboard, { if (live) onConfirm(question.question.id) }, { if (live) onCancel(question.question.id) }, place, closed && live) { if (live) onOpen() }
    }
}

/** What Iris wants to do, for the user to confirm or to cancel. It is no dialog: chat, input bar and microphone stay in use beside it. */
@Composable
internal fun PreviewPanel(asked: PanelQuestion, room: Dp, keyboard: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier, closed: Boolean = false, onOpen: () -> Unit = {}) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val compact = configuration.screenWidthDp < PanelMeasures.COMPACT_WIDTH || LocalDensity.current.fontScale >= PanelMeasures.COMPACT_FONT
    val preview = remember(asked.question.action, asked.question.args, asked.question.consent, configuration) { ActionPreviews(context).of(asked.question) }
    val words = PanelWords.of(asked, preview)

    // It may come up, or take the place of another question, right under a finger that meant something else.
    var settled by remember(asked.question.id) { mutableStateOf(false) }
    LaunchedEffect(asked.question.id) { delay(PanelMeasures.UNTOUCHED_MS); settled = true }

    val rim by animateColorAsState(if (asked.phase == PanelPhase.ASKED) MaterialTheme.colorScheme.primary else Color.Transparent, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "rim")
    PanelFrame(
        asked.question.id, words.pane, room, keyboard, modifier, rim, closed, onOpen,
        strip = { shown -> PanelStrip(asked, preview, words, compact, settled, onConfirm, onCancel, speaks = shown && keyboard, takesFocus = shown && !keyboard) },
        head = { PanelHead(asked, preview, words, compact) },
        content = { PanelContent(preview, compact) },
        foot = { shown -> PanelFoot(asked, compact, settled, onConfirm, onCancel, takesFocus = shown) },
    )
}
