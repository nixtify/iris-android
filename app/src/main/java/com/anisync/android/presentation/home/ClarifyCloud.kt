package com.anisync.android.presentation.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * One thought cloud that rises from the left end of the input bar when Iris was not sure what was meant. It lists up to
 * three readings of the sentence, each a whole request in clear type; a tap runs it. The words stand still; only the
 * cloud's outline breathes. A downward swipe (or the accessibility action) puts it away.
 */
@Composable
fun ClarifyCloud(suggestions: List<String>, motion: Boolean, onPick: (String) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    // The last non-empty list stays on screen while the cloud shrinks away.
    var shown by remember { mutableStateOf(suggestions) }
    if (suggestions.isNotEmpty()) shown = suggestions
    AnimatedVisibility(
        visible = suggestions.isNotEmpty(),
        modifier = modifier,
        // It grows out of the bar's left end and goes back the same way.
        enter = scaleIn(spring(dampingRatio = if (motion) 0.7f else 1f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.3f, transformOrigin = TransformOrigin(0.08f, 1f)) + fadeIn(tween(160)),
        exit = scaleOut(tween(160), targetScale = 0.3f, transformOrigin = TransformOrigin(0.08f, 1f)) + fadeOut(tween(140)),
    ) {
        val threshold = with(LocalDensity.current) { 44.dp.toPx() }
        var dragged by remember { mutableFloatStateOf(0f) }
        val hideLabel = stringResource(R.string.local_hide_suggestions)
        val container = MaterialTheme.colorScheme.secondaryContainer
        val content = MaterialTheme.colorScheme.onSecondaryContainer
        val breath: State<Float> = if (motion) rememberInfiniteTransition(label = "cloud").animateFloat(
            initialValue = 0f, targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart), label = "breath",
        ) else remember { mutableFloatStateOf(0f) }

        Column(
            Modifier
                .padding(start = FloatingEdge, end = 96.dp, bottom = 2.dp)
                .semantics { customActions = listOf(CustomAccessibilityAction(hideLabel) { onDismiss(); true }) }
                .pointerInput(threshold) {
                    detectVerticalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = { if (dragged >= threshold) onDismiss(); dragged = 0f },
                        onDragCancel = { dragged = 0f },
                    ) { change, amount ->
                        dragged = (dragged + amount).coerceAtLeast(0f)
                        if (dragged > 0f) change.consume()
                    }
                }
                .graphicsLayer { translationY = dragged; alpha = (1f - dragged / (threshold * 3)).coerceIn(.2f, 1f) },
        ) {
            Column(
                Modifier
                    .widthIn(min = 200.dp, max = 320.dp)
                    .width(IntrinsicSize.Max)
                    // Only the outline is drawn again as it breathes; the text is not recomposed or moved.
                    .drawBehind { drawPath(cloudOutline(size, 17.dp.toPx(), breath.value), container) }
                    .padding(horizontal = 22.dp, vertical = 20.dp),
            ) {
                Text(
                    stringResource(R.string.clarify_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = content.copy(alpha = 0.72f),
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 2.dp),
                )
                shown.forEachIndexed { index, text ->
                    if (index > 0) Box(Modifier.padding(horizontal = 10.dp).fillMaxWidth().height(1.dp).drawBehind { drawRect(content.copy(alpha = 0.16f)) })
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button) { onPick(text) }
                            .heightIn(min = 44.dp)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = content, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            // Two shrinking bubbles lead down to the left end of the bar.
            Box(Modifier.padding(start = 26.dp, top = 1.dp).size(9.dp).clip(CircleShape).drawBehind { drawRect(container) })
            Box(Modifier.padding(start = 16.dp, top = 2.dp).size(5.dp).clip(CircleShape).drawBehind { drawRect(container) })
        }
    }
}

private val Puff = floatArrayOf(1.0f, 0.9f, 0.97f, 0.86f, 0.94f, 0.88f, 0.99f)

/**
 * A cloud of any size: a rounded body with puffs all the way round, their number following the edge lengths. [breath]
 * (radians) lets each puff swell and shrink a little, out of step with its neighbours. Stays inside [size].
 */
internal fun cloudOutline(size: Size, puff: Float, breath: Float): Path {
    val inset = puff
    val left = inset; val top = inset; val right = size.width - inset; val bottom = size.height - inset
    return Path().apply {
        if (right <= left || bottom <= top) { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(min(size.width, size.height) / 2))); return@apply }
        addRoundRect(RoundRect(left, top, right, bottom, CornerRadius(puff)))
        val across = max(2, ((right - left) / (puff * 1.5f)).roundToInt())
        val down = max(1, ((bottom - top) / (puff * 1.5f)).roundToInt())
        var i = 0
        fun puffAt(x: Float, y: Float) {
            val r = puff * Puff[i % Puff.size] * (0.92f + 0.08f * sin(breath + i * 1.7f))
            addOval(Rect(Offset(x, y), min(r, inset)))
            i++
        }
        for (k in 0 until across) puffAt(left + (right - left) * (k + 0.5f) / across, top)
        for (k in 0 until down) puffAt(right, top + (bottom - top) * (k + 0.5f) / down)
        for (k in 0 until across) puffAt(right - (right - left) * (k + 0.5f) / across, bottom)
        for (k in 0 until down) puffAt(left, bottom - (bottom - top) * (k + 0.5f) / down)
    }
}
