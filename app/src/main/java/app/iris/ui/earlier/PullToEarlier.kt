package app.iris.ui.earlier

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.iris.history.EarlierChat
import app.iris.ui.motion.IrisMotion
import com.anisync.android.presentation.home.ChatFollow
import com.anisync.android.presentation.util.rememberHapticFeedback
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far the chat gives way to a finger that goes on pulling at its upper end (docs/DESIGN.md, section 10). All lengths in one unit. */
class PullResistance(private val most: Float, private val full: Float) {
    /** The chat follows the finger less and less and never gets further than [most]. */
    fun shift(finger: Float): Float = most * (1f - exp(-finger / most))
    /** Where the finger is when the chat has moved by [shift]. */
    fun finger(shift: Float): Float = -most * ln(1f - (shift / most).coerceAtMost(.999f))
    /** From here on, letting go brings the earlier talk. */
    val threshold: Float = finger(full)
    /** How full the circle is, 0 to 1. */
    fun share(finger: Float): Float = if (finger >= threshold) 1f else (shift(finger) / full).coerceIn(0f, 1f)

    companion object {
        val Most = 120.dp
        val Full = 72.dp
    }
}

/**
 * The gesture at the upper end of the chat that brings the talk before, and what keeps the lines in their place when it comes. It takes
 * only what the header and the list leave of the finger's way, so the header opens first, and nothing of a fling.
 */
@Stable
class PullToEarlier internal constructor(private val earlier: EarlierChat, private val list: LazyListState, private val follow: ChatFollow, private val scope: CoroutineScope) {
    internal var resistance = PullResistance(1f, .5f)
    /** False when nothing may travel (`MotionLevel.REDUCED`): the circle alone shows how far the finger is. */
    internal var travels = true
    internal lateinit var spring: FiniteAnimationSpec<Float>
    internal var tick: () -> Unit = {}

    /** The finger's way since the pull began; 0 while nobody pulls. */
    private var finger by mutableFloatStateOf(0f)
    /** How far below its place the chat is drawn, in pixels; above it when negative. */
    var shift by mutableFloatStateOf(0f)
        private set
    private var moving: Job? = null
    /** A finger is on the screen; a wheel pulls nothing, it cannot let go. */
    private var touched = false
    private var lifted = false

    /** How often a talk came because the user asked for it. */
    val brought: Int get() = earlier.brought
    val pulling: Boolean get() = finger > 0f
    val share: Float get() = resistance.share(finger)
    /** Letting go now brings the earlier talk. */
    val armed: Boolean get() = finger >= resistance.threshold

    /** Let go past the threshold: the chat stays there until the lines are in it. */
    private var held = false
    /** The newest line when the finger let go. */
    private var newest: Any? = null
    private fun newestNow() = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }?.key

    private fun pull(to: Float) {
        moving?.cancel()
        val before = armed
        finger = to.coerceAtLeast(0f)
        if (travels) shift = resistance.shift(finger)
        if (armed && !before) tick()
    }

    internal val connection = object : NestedScrollConnection {
        /** On the way back the chat goes to its place first, before the list or the header get anything of it. */
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!pulling || source != NestedScrollSource.UserInput) return Offset.Zero
            val from = finger
            pull(from + available.y)
            return Offset(0f, finger - from)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (available.y <= 0f || source != NestedScrollSource.UserInput || !touched || !earlier.canAsk) return Offset.Zero
            // caught on its way back
            val from = if (pulling) finger else resistance.finger(shift.coerceAtLeast(0f))
            pull(from + available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (!pulling) return Velocity.Zero
            val go = armed && lifted
            finger = 0f
            val loading = if (go) earlier.load() else null
            if (loading == null) rest() else {
                held = true; newest = newestNow()
                // Lines that came have ended it, see [comes]; otherwise nothing came of it.
                scope.launch { loading.join(); if (held) rest() }
            }
            return available
        }
    }

    /** A finger that was taken away by the system asks for nothing: it did not let go. */
    internal suspend fun PointerInputScope.watchFinger() = awaitPointerEventScope {
        while (true) {
            val changes = awaitPointerEvent(PointerEventPass.Initial).changes
            touched = changes.any { it.pressed }
            lifted = !touched && changes.any { it.changedToUp() }
        }
    }

    private fun rest() {
        held = false
        moving?.cancel()
        if (!travels) { shift = 0f; return }
        if (shift != 0f) moving = scope.launch { animate(shift, 0f, animationSpec = spring) { value, _ -> shift = value } }
    }

    /** A line on screen, and how far its lower edge was above the end of the list, as seen. */
    private data class Anchor(val key: Any, val above: Float)
    private var anchor: Anchor? = null

    /**
     * Older lines come above the others with the next layout. What is on screen is to stay where the finger left it, so its place is
     * noted now: a layout may be there before anything is composed again.
     */
    internal fun comes() {
        val saidMeanwhile = held && follow.following && newestNow() != newest
        held = false
        moving?.cancel()
        // whoever says something while they wait wants to see the answer, not the place they had left
        if (saidMeanwhile) return rest()
        val first = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key != EARLIER_KEY } ?: return rest()
        if (shift != 0f || first.offset > 0) anchor = Anchor(first.key, first.offset - shift)
    }

    /** The list has a new layout, and nothing is drawn yet. */
    internal fun laidOut() = Snapshot.withoutReadObservation {
        val was = anchor ?: return@withoutReadObservation
        anchor = null
        val now = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == was.key }
        shift = if (now == null || !travels) 0f else now.offset - was.above
        // A list cannot scroll while it is being laid out; until the next frame the shift alone holds everything in its place.
        if (shift != 0f) moving = scope.launch { withFrameNanos {}; arrive() }
    }

    /** Where there are older lines to scroll to, they are what the pull has uncovered. A chat too short for that glides to its new place. */
    private fun arrive() {
        if (shift > 0f) {
            val scrolled = list.dispatchRawDelta(shift)
            if (scrolled != 0f) { follow.following = false; shift -= scrolled }
        }
        // less than a pixel is what the list rounds to
        if (abs(shift) < 1f) shift = 0f else rest()
    }

    /** On the list. */
    internal val moved = Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        laidOut()
        layout(placeable.width, placeable.height) { placeable.placeWithLayer(0, 0) { translationY = shift } }
    }

    companion object { internal const val EARLIER_KEY = "earlier" }
}

/** The pull for [earlier] on the chat's [list]; null when nothing is kept that it could bring. */
@Composable
fun rememberPullToEarlier(earlier: EarlierChat, list: LazyListState, follow: ChatFollow): PullToEarlier? {
    if (!earlier.keeps) return null
    val scope = rememberCoroutineScope()
    val pull = remember(earlier, list, follow) { PullToEarlier(earlier, list, follow, scope) }
    val haptic = rememberHapticFeedback()
    val density = LocalDensity.current
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val moves = IrisMotion.level.moves
    DisposableEffect(earlier, pull) {
        earlier.beforeLines = pull::comes
        onDispose { earlier.beforeLines = {} }
    }
    SideEffect {
        with(density) { pull.resistance = PullResistance(PullResistance.Most.toPx(), PullResistance.Full.toPx()) }
        pull.spring = spring
        pull.travels = moves
        pull.tick = { haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    }
    return pull
}

/** Around everything that scrolls the chat, the header included. */
fun Modifier.pullsEarlier(pull: PullToEarlier?): Modifier =
    if (pull == null) this else nestedScroll(pull.connection).pointerInput(pull) { with(pull) { watchFinger() } }
