@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import com.anisync.android.presentation.util.LocalAppSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What a held microphone offers. Four of these sit on the arc; which four is chosen under Look and feel. */
enum class MicShortcut(val title: Int, val icon: ImageVector) {
    TIMER(R.string.local_timers, Icons.Outlined.Timer),
    REMINDER(R.string.local_reminders, Icons.Outlined.NotificationsActive),
    LIST(R.string.local_lists, Icons.Outlined.Checklist),
    NOTE(R.string.local_notes, Icons.Outlined.EditNote),
    CHAT(R.string.shortcut_chat, Icons.AutoMirrored.Outlined.Chat),
    APP(R.string.shortcut_app, Icons.AutoMirrored.Outlined.OpenInNew),
}

private val MicSize = 68.dp
/** Distance from the microphone's centre to each target's centre: wide enough that neighbours never touch. */
private val ArcRadius = 124.dp

/** Where target [index] of [count] rests, from the microphone's centre: a quarter circle from the left to straight up. */
private fun arcOffset(index: Int, count: Int, radius: Float): Offset {
    val angle = if (count > 1) PI / 2 * index / (count - 1) else PI / 4
    return Offset(-radius * cos(angle).toFloat(), -radius * sin(angle).toFloat())
}

/**
 * The microphone with its shortcuts. A short tap starts or stops listening. Holding it opens the arc: slide to a target
 * and let go to choose it, or let go on the microphone and tap a target. Letting go anywhere else, or a tap outside,
 * closes the arc without choosing.
 */
@Composable
fun ShortcutMic(listening: Boolean, onClick: () -> Unit, onShortcut: (MicShortcut) -> Unit, modifier: Modifier = Modifier, onMenuOpen: () -> Unit = {}, muted: Boolean = false) {
    val settings = LocalAppSettings.current
    val choices by settings.micShortcuts.collectAsStateWithLifecycle()
    val tap by rememberUpdatedState(onClick)
    val pick by rememberUpdatedState(onShortcut)
    val opened by rememberUpdatedState(onMenuOpen)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val targetSize = IconButtonDefaults.mediumContainerSize().width
    val targets = remember(density, choices.size) { with(density) { List(choices.size) { arcOffset(it, choices.size, ArcRadius.toPx()) } } }
    // A finger counts for a target a little beyond its edge, and for the microphone anywhere on it.
    val reach = with(density) { (targetSize / 2 + 12.dp).toPx() }
    val home = with(density) { (MicSize / 2).toPx() }

    var open by remember { mutableStateOf(false) }
    // The popup stays until the targets have travelled back.
    var shown by remember { mutableStateOf(false) }
    var focused by remember { mutableIntStateOf(-1) }
    LaunchedEffect(focused) { if (focused >= 0) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) }

    fun show() { focused = -1; opened(); shown = true; open = true }
    fun choose(choice: MicShortcut) { open = false; focused = -1; pick(choice) }

    val micLabel = stringResource(if (muted) R.string.home_mic_muted else R.string.home_mic)
    val menuLabel = stringResource(R.string.mic_shortcuts_title)
    Box(
        modifier.size(MicSize).pointerInput(targets, reach) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val held = awaitLongPressOrCancellation(down.id)
                if (held == null) {
                    // Only a short press that ends on the button starts audio; a cancelled or wandering one does nothing.
                    val up = currentEvent.changes.firstOrNull { it.id == down.id }
                    if (up != null && up.changedToUpIgnoreConsumed() && up.position.x in 0f..size.width.toFloat() && up.position.y in 0f..size.height.toFloat()) tap()
                    return@awaitEachGesture
                }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                show()
                val centre = Offset(size.width / 2f, size.height / 2f)
                var last = held.position - centre
                val released = drag(held.id) { change ->
                    last = change.position - centre
                    focused = targets.indices.minByOrNull { (last - targets[it]).getDistance() }?.takeIf { (last - targets[it]).getDistance() <= reach } ?: -1
                    change.consume()
                }
                val choice = choices.getOrNull(focused)
                focused = -1
                when {
                    released && choice != null -> choose(choice)
                    // Let go on the microphone: the arc stays, and its targets can be tapped.
                    released && last.getDistance() <= home -> Unit
                    else -> open = false
                }
            }
        }.clearAndSetSemantics {
            contentDescription = micLabel; role = Role.Button
            onClick { tap(); true }
            onLongClick(label = menuLabel) { show(); true }
        },
    ) {
        FloatingMicButton(listening, onClick = {}, size = MicSize, menuActive = open && IrisMotion.level.decorates, muted = muted)
        if (shown) Popup(alignment = Alignment.BottomEnd, onDismissRequest = { open = false }) {
            ShortcutMenu(choices, focused, expanded = open, onPick = ::choose, onClosed = { shown = false })
        }
    }
}

/**
 * The arc of targets. Its bottom end corner lies on the microphone's, so the targets fan out from the microphone's
 * centre, one after the other with a turn, and travel back the same way. The target under the finger swells, leans out
 * towards it and fills with colour while its neighbours step back; nothing is written next to it. Without movement the
 * targets fade in where they belong, and the colour alone marks the one under the finger.
 */
@Composable
internal fun ShortcutMenu(choices: List<MicShortcut>, focused: Int, expanded: Boolean, onPick: (MicShortcut) -> Unit, onClosed: () -> Unit = {}) {
    val density = LocalDensity.current
    val targetSize = IconButtonDefaults.mediumContainerSize().width
    val moves = IrisMotion.level.moves
    val out = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val travel = remember(choices.size) { List(choices.size) { Animatable(0f) } }
    LaunchedEffect(expanded, moves) {
        coroutineScope {
            travel.forEachIndexed { index, progress ->
                launch {
                    when {
                        !moves -> progress.animateTo(if (expanded) 1f else 0f, fade)
                        expanded -> { delay(index * 40L); progress.animateTo(1f, out) }
                        else -> { delay((travel.lastIndex - index) * 20L); progress.animateTo(0f, tween(140)) }
                    }
                }
            }
        }
        if (!expanded) onClosed()
    }
    // Square, with the microphone in the bottom end corner and half a grown target of air beyond the arc.
    val side: Dp = ArcRadius * 1.08f + targetSize * 0.65f + MicSize / 2 + 8.dp
    Box(Modifier.size(side).testTag("mic-shortcuts-menu")) {
        choices.forEachIndexed { index, choice ->
            val rest = with(density) { arcOffset(index, choices.size, ArcRadius.toPx()) }
            val focus by animateFloatAsState(
                targetValue = when { !moves -> 1f; focused == index -> 1.3f; focused >= 0 -> 0.82f; else -> 1f },
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(), label = "shortcut-focus",
            )
            // 0 at rest, 1 under the finger: drives the lean outwards and the turn.
            val pull by animateFloatAsState(if (moves && focused == index) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "shortcut-pull")
            FilledTonalIconButton(
                onClick = { if (expanded) onPick(choice) },
                // The microphone's own cookie shape; a press rounds it off.
                shapes = IconButtonShapes(MaterialShapes.Cookie9Sided.toShape(), MaterialShapes.Circle.toShape()),
                colors = if (focused == index) IconButtonDefaults.filledIconButtonColors()
                else IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset {
                        val centre = (MicSize / 2 - targetSize / 2).toPx()
                        val p = if (moves) travel[index].value else 1f
                        // Under the finger the target leans a little further out along its own direction.
                        val reach = p + pull * 0.08f
                        IntOffset((rest.x * reach - centre).roundToInt(), (rest.y * reach - centre).roundToInt())
                    }
                    .graphicsLayer {
                        val p = travel[index].value.coerceIn(0f, 1f)
                        if (!moves) { alpha = p; return@graphicsLayer }
                        val scale = (0.4f + 0.6f * p) * focus
                        scaleX = scale; scaleY = scale
                        // A quarter turn on the way out, and a small one when it is aimed at.
                        rotationZ = (1f - travel[index].value) * -90f + pull * 20f
                        alpha = (p * 3f).coerceAtMost(1f)
                    }
                    .size(targetSize)
                    .testTag("shortcut-target-$index"),
            ) { Icon(choice.icon, stringResource(choice.title)) }
        }
    }
}
