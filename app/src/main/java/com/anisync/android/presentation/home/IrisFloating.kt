package com.anisync.android.presentation.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import com.anisync.android.data.NavBarStyle
import com.anisync.android.presentation.components.RoundedIconButton
import com.anisync.android.ui.theme.decorativeAvatarShape

/**
 * The two floating controls of the assistant, built only from AniSync parts so they follow the
 * same settings as the rest of the app:
 *  - the surface, elevation and corner radius are the floating navigation bar's
 *    ([com.anisync.android.presentation.components.navigation.CompactNavBar]), driven by the
 *    "Bottom bar" settings;
 *  - the microphone button wears the avatar shape the user picked in Look and feel.
 */

/** Distance the floating controls keep from the screen edge, shared by Home and the preview. */
val FloatingEdge = 16.dp

/** Height the content must leave free at its bottom end so nothing is hidden behind the controls. */
val FloatingControlsHeight = 88.dp

/** Bottom inset that also follows the on-screen keyboard, so only the controls ride up with it. */
@Composable
fun floatingBottomInsetWithKeyboard(): Dp {
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val ime = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val target = if (ime > nav) ime else nav
    // Without movement of its own the bar is simply where the keyboard ends.
    if (!IrisMotion.level.moves) return target
    // The bar chases the keyboard with a bouncy spring: a small jump when it opens and closes.
    val animated by androidx.compose.animation.core.animateDpAsState(
        targetValue = target,
        animationSpec = IrisMotion.bouncySpring(0.72f),
        label = "controls-inset",
    )
    // Overshoot may dip a little below the resting position, never off-screen.
    return if (animated < nav - 10.dp) nav - 10.dp else animated
}

@Composable
fun floatingBottomInset(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * Floating message field. [text] is hoisted so Home can clear it after sending; [onSend] is
 * called with the trimmed text.
 */
@Composable
fun FloatingComposer(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    style: NavBarStyle,
    cornerRadius: Float,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Voice mode: the bar shows what was heard and cannot be typed into or sent by hand. */
    voiceActive: Boolean = false,
    /** In voice mode: the recogniser has really started. Until then the bar says that the microphone is starting. */
    voiceReady: Boolean = true,
    /** In voice mode: ends the listening turn now and sends what was understood. Null hides the button. */
    onSendNow: (() -> Unit)? = null,
    /** A conversation without hands runs: the bar stays in voice mode, also while she answers, until it ends. */
    inConversation: Boolean = false,
    /** In a conversation: the microphone is off until it is tapped. */
    muted: Boolean = false,
    /** In a conversation: something else speaks, and Iris waits. */
    held: Boolean = false,
    /** Starts one; the button stands where Send is while the field is empty. Null hides it. */
    onStartConversation: (() -> Unit)? = null,
    onEndConversation: () -> Unit = {},
) {
    val moves = IrisMotion.level.moves
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val radius = cornerRadius.dp
    val shape = when (style) {
        NavBarStyle.FLOATING -> RoundedCornerShape(radius)
        NavBarStyle.ANCHORED -> RoundedCornerShape(radius)
    }
    // The text cursor belongs to typing only: it goes away when the keyboard closes or voice mode starts.
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val imeVisible = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    var imeWasShown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(imeVisible, voiceActive) {
        if (imeVisible) imeWasShown = true
        else if (imeWasShown) { imeWasShown = false; focusManager.clearFocus() }
        if (voiceActive) focusManager.clearFocus()
    }
    // While Iris really listens the bar wears a thin accent outline; it is not there while the microphone still starts.
    val outline by animateColorAsState(
        targetValue = if (voiceActive && voiceReady) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.tertiary.copy(alpha = 0f),
        animationSpec = tween(350),
        label = "composer-outline",
    )
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = shape,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, outline),
        modifier = modifier,
    ) {
        AnimatedContent(
            targetState = voiceActive || inConversation,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "composer-mode",
        ) { voice ->
            if (voice) {
                VoiceLine(heard = if (voiceActive) text else "", ready = voiceReady, answering = !voiceActive, muted = muted, held = held, onSendNow = onSendNow, onEnd = onEndConversation.takeIf { inConversation })
            } else Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Box(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                    if (text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.home_input_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        enabled = enabled,
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(if (focused && imeVisible) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                    )
                }
                // The button of a conversation stands where Send was: a second tap on Send must not start one and cut the answer off.
                var sentAt by remember { androidx.compose.runtime.mutableLongStateOf(Long.MIN_VALUE / 2) }
                // Fixed slot so the field never jumps while the send button comes and goes.
                Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    if (onStartConversation != null && text.isBlank()) androidx.compose.material3.IconButton(onClick = { if (android.os.SystemClock.uptimeMillis() - sentAt > 600) onStartConversation() }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Forum, contentDescription = stringResource(R.string.home_conversation_start), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = text.isNotBlank(),
                        enter = if (moves) scaleIn(IrisMotion.bouncySpring(0.6f)) + fadeIn() else fadeIn(fade),
                        exit = if (moves) scaleOut() + fadeOut() else fadeOut(fade),
                    ) {
                        androidx.compose.material3.FilledIconButton(onClick = { sentAt = android.os.SystemClock.uptimeMillis(); onSend() }, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.home_send),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The bar in voice mode. It says what is really happening in words: "starting" until the recogniser is ready, "listening" once
 * it is, then the words as they are understood (the newest stay visible). The microphone button carries the animation.
 */
@Composable
private fun VoiceLine(heard: String, ready: Boolean, answering: Boolean = false, muted: Boolean = false, held: Boolean = false, onSendNow: (() -> Unit)? = null, onEnd: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        // the button of a conversation stands as close to the edge as Send does
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = if (onEnd != null) 8.dp else 20.dp, top = 8.dp, bottom = 8.dp).heightIn(min = 44.dp),
    ) {
        val words = heard.trim()
        Text(
            text = when {
                muted -> stringResource(R.string.home_conversation_muted)
                held -> stringResource(R.string.home_conversation_held)
                answering -> stringResource(R.string.home_conversation_answering)
                !ready -> stringResource(R.string.home_voice_starting)
                words.isEmpty() -> stringResource(R.string.home_listening_hint)
                else -> newestWords(words)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = if (!answering && ready && words.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        // Fixed slot: the bar does not change size when the button appears once there is something to send. In a conversation the same
        // place ends it while there is nothing to send, so that the words keep their room on a narrow phone.
        val sends = onSendNow != null && !answering && ready && words.isNotEmpty()
        if (onSendNow != null || onEnd != null) Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            if (sends) androidx.compose.material3.FilledIconButton(onClick = onSendNow!!, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.home_send_now), modifier = Modifier.size(20.dp))
            } else if (onEnd != null) androidx.compose.material3.FilledTonalIconButton(onClick = onEnd, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.home_conversation_end), modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** A long sentence keeps its end in view: the beginning gives way to an ellipsis at a word boundary. */
internal fun newestWords(text: String, limit: Int = 96): String {
    if (text.length <= limit) return text
    val tail = text.takeLast(limit)
    return "… " + tail.substringAfter(' ', tail)
}


/**
 * Floating microphone button. At rest it is a solid avatar-shaped button; while [listening] the
 * shape slowly turns, three rings pulse outwards and the icon becomes a level meter. [listening]
 * is a parameter, not state: Home only drives it from a real recogniser, the Look and feel
 * preview drives it by hand to show the animation.
 */
@Composable
fun FloatingMicButton(
    listening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    menuActive: Boolean = false,
    /** The conversation goes on with the microphone off. */
    muted: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val moves = IrisMotion.level.moves
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val iconSpring = IrisMotion.bouncySpring<Float>(Spring.DampingRatioMediumBouncy)
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = when {
            !moves -> 1f
            pressed -> 0.88f
            menuActive -> 0.90f
            listening -> 1.06f
            else -> 1f
        },
        animationSpec = IrisMotion.bouncySpring(0.6f, Spring.StiffnessMediumLow),
        label = "mic-scale",
    )
    val container by animateColorAsState(
        targetValue = when {
            listening -> MaterialTheme.colorScheme.tertiaryContainer
            muted -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = tween(600),
        label = "mic-container",
    )
    val content by animateColorAsState(
        targetValue = when {
            listening -> MaterialTheme.colorScheme.onTertiaryContainer
            muted -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = tween(600),
        label = "mic-content",
    )
    val ringColor = if (menuActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    // Spin and rings ease in and out instead of switching on and off.
    val spin by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (listening || menuActive) 1f else 0f,
        animationSpec = tween(900),
        label = "mic-spin",
    )

    val transition = rememberInfiniteTransition(label = "mic-loop")
    val turn by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "mic-turn",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "mic-pulse",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            // requiredSize: the button must stay a true circle-like avatar whatever space the parent offers.
            .requiredSize(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .drawBehind {
                if (spin <= 0.001f) return@drawBehind
                // Three rings, a third of a cycle apart, growing and fading.
                repeat(3) { i ->
                    val phase = (pulse + i / 3f) % 1f
                    drawCircle(
                        color = ringColor.copy(alpha = (1f - phase) * 0.35f * spin),
                        radius = this.size.minDimension / 2f * (1f + phase * 0.65f),
                        center = Offset(this.size.width / 2f, this.size.height / 2f),
                    )
                }
            },
    ) {
        Surface(
            color = container,
            contentColor = content,
            shape = decorativeAvatarShape(),
            // No hardware shadow: the avatar shapes are concave and Skia's concave shadow
            // tessellator hung the RenderThread (ANR) while the shape scaled/rotated.
            tonalElevation = 3.dp,
            modifier = Modifier
                .requiredSize(size)
                .graphicsLayer { rotationZ = turn * spin }
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        ) {}
        // The icon sits above the turning shape so it stays upright.
        AnimatedContent(
            targetState = when {
                listening -> Icons.Outlined.GraphicEq
                muted -> Icons.Outlined.MicOff
                else -> Icons.Outlined.Mic
            },
            transitionSpec = {
                if (moves) (scaleIn(iconSpring) + fadeIn()) togetherWith (scaleOut() + fadeOut())
                else fadeIn(fade) togetherWith fadeOut(fade)
            },
            label = "mic-icon",
        ) { icon ->
            Icon(
                imageVector = icon,
                contentDescription = stringResource(if (muted) R.string.home_mic_muted else R.string.home_mic),
                tint = content,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

/**
 * The one-line bar is 60 dp tall and the microphone 68 dp. Both stand on the same lower edge (so the bar grows upward and the
 * microphone never drifts), and the bar is lifted by half the difference so that a single line is centred on the microphone, as before.
 */
private val ComposerLift = 4.dp

/**
 * Lays the composer and the microphone out the way the "Bottom bar" setting says: floating keeps
 * both detached with margins, anchored docks them into one full-width bar with rounded top corners.
 */
@Composable
fun FloatingControls(
    composer: @Composable (Modifier) -> Unit,
    mic: @Composable (Modifier) -> Unit,
    style: NavBarStyle,
    cornerRadius: Float,
    modifier: Modifier = Modifier,
    bottomInset: Dp = floatingBottomInsetWithKeyboard(),
) {
    when (style) {
        NavBarStyle.FLOATING -> Row(
            // Bottom: when the composer grows to several lines, the microphone stays on the bar's lower edge instead of drifting up.
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier
                .fillMaxWidth()
                .padding(start = FloatingEdge, end = FloatingEdge, bottom = bottomInset + 12.dp),
        ) {
            composer(Modifier.weight(1f).padding(bottom = ComposerLift))
            mic(Modifier)
        }

        NavBarStyle.ANCHORED -> Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = cornerRadius.dp, topEnd = cornerRadius.dp),
            modifier = modifier.fillMaxWidth(),
        ) {
            Row(
                // Bottom: when the composer grows to several lines, the microphone stays on the bar's lower edge instead of drifting up.
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(
                    start = 12.dp, end = 12.dp, top = 12.dp, bottom = bottomInset + 12.dp
                ),
            ) {
                composer(Modifier.weight(1f).padding(bottom = ComposerLift))
                mic(Modifier)
            }
        }
    }
}
