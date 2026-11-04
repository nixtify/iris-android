package com.anisync.android.presentation.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    // The bar chases the keyboard with a bouncy spring: a small jump when it opens and closes.
    val animated by androidx.compose.animation.core.animateDpAsState(
        targetValue = target,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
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
) {
    val radius = cornerRadius.dp
    val shape = when (style) {
        NavBarStyle.FLOATING -> RoundedCornerShape(radius)
        NavBarStyle.ANCHORED -> RoundedCornerShape(radius)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = shape,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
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
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.fillMaxWidth(),
                )
            }
            // Fixed slot so the field never jumps; the arrow has no background of its own.
            Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = text.isNotBlank(),
                    enter = scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                ) {
                    androidx.compose.material3.IconButton(onClick = onSend) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.home_send),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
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
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = when {
            pressed -> 0.88f
            listening -> 1.06f
            else -> 1f
        },
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
        label = "mic-scale",
    )
    val container by animateColorAsState(
        targetValue = if (listening) MaterialTheme.colorScheme.tertiaryContainer
        else MaterialTheme.colorScheme.primaryContainer,
        label = "mic-container",
    )
    val content by animateColorAsState(
        targetValue = if (listening) MaterialTheme.colorScheme.onTertiaryContainer
        else MaterialTheme.colorScheme.onPrimaryContainer,
        label = "mic-content",
    )
    val ringColor = MaterialTheme.colorScheme.tertiary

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
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .drawBehind {
                if (!listening) return@drawBehind
                // Three rings, a third of a cycle apart, growing and fading.
                repeat(3) { i ->
                    val phase = (pulse + i / 3f) % 1f
                    drawCircle(
                        color = ringColor.copy(alpha = (1f - phase) * 0.35f),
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
                .size(size)
                .graphicsLayer { rotationZ = if (listening) turn else 0f }
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        ) {}
        // The icon sits above the turning shape so it stays upright.
        AnimatedContent(
            targetState = listening,
            transitionSpec = {
                (scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith
                    (scaleOut() + fadeOut())
            },
            label = "mic-icon",
        ) { active ->
            Icon(
                imageVector = if (active) Icons.Outlined.GraphicEq else Icons.Outlined.Mic,
                contentDescription = stringResource(R.string.home_mic),
                tint = content,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier
                .fillMaxWidth()
                .padding(start = FloatingEdge, end = FloatingEdge, bottom = bottomInset + 12.dp),
        ) {
            composer(Modifier.weight(1f))
            mic(Modifier)
        }

        NavBarStyle.ANCHORED -> Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = cornerRadius.dp, topEnd = cornerRadius.dp),
            modifier = modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(
                    start = 12.dp, end = 12.dp, top = 12.dp, bottom = bottomInset + 12.dp
                ),
            ) {
                composer(Modifier.weight(1f))
                mic(Modifier)
            }
        }
    }
}
