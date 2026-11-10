package com.anisync.android.presentation.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.local.CommandIdea
import app.iris.local.CommandIdeas
import com.anisync.android.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Four command ideas as small thought clouds above the input bar. Each cloud is only as wide as its words and trails
 * two bubbles towards the bar. Tap sends the command; a downward swipe (or the accessibility action) puts them away.
 */
@Composable
fun CommandThoughts(draft: String, motion: Boolean, onPick: (String) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val de = LocalConfiguration.current.locales[0].language == "de"
    val ideas = remember(draft, de) { CommandIdeas.suggest(draft, de, hour = java.time.LocalTime.now().hour) }
    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
    var dragged by remember { mutableFloatStateOf(0f) }
    val hideLabel = stringResource(R.string.local_hide_suggestions)
    Column(
        modifier
            .fillMaxWidth()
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
            .graphicsLayer { translationY = dragged; alpha = (1f - dragged / (threshold * 3)).coerceIn(.2f, 1f) }
            .padding(horizontal = 20.dp)
            .padding(top = 4.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ideas.chunked(2).forEachIndexed { row, pair ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Top,
            ) {
                pair.forEachIndexed { column, idea ->
                    key(idea.id) {
                        ThoughtCloud(
                            idea = idea,
                            index = row * 2 + column,
                            leading = column == 0,
                            motion = motion,
                            onPick = onPick,
                            // The right-hand cloud hangs a little lower, so the four do not sit in a grid.
                            modifier = Modifier.weight(1f, fill = false).padding(top = if (column == 1) 6.dp else 0.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThoughtCloud(idea: CommandIdea, index: Int, leading: Boolean, motion: Boolean, onPick: (String) -> Unit, modifier: Modifier) {
    val warm = index == 1 || index == 2
    val container = if (warm) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (warm) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer

    // Each cloud pops in a moment after the one before it; without motion it is simply there.
    val appear = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (!motion) appear.snapTo(1f)
        else { delay(index * 55L); appear.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)) }
    }
    val drift = if (motion) {
        val value by rememberInfiniteTransition(label = "thought-${idea.id}").animateFloat(
            initialValue = -1f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400 + index * 420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "drift",
        )
        value
    } else 0f

    Column(
        modifier.graphicsLayer {
            val p = appear.value
            scaleX = 0.7f + 0.3f * p; scaleY = 0.7f + 0.3f * p
            alpha = p.coerceIn(0f, 1f)
            translationY = drift * (2 + index % 2).dp.toPx()
            translationX = drift * (if (index % 2 == 0) 1.5f else -1.5f).dp.toPx()
        },
        horizontalAlignment = if (leading) Alignment.Start else Alignment.End,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .widthIn(min = 96.dp, max = 184.dp)
                .heightIn(min = 50.dp)
                .cloud(container, seed = index)
                // The touch feedback stays inside the cloud's solid middle.
                .padding(horizontal = 6.dp, vertical = 9.dp)
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button) { onPick(idea.command) }
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(
                idea.label,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Two shrinking bubbles lead from the cloud down to the input bar.
        Box(Modifier.padding(start = if (leading) 30.dp else 0.dp, end = if (leading) 0.dp else 30.dp, top = 1.dp).size(7.dp).clip(CircleShape).drawBehind { drawRect(container) })
        Box(Modifier.padding(start = if (leading) 24.dp else 0.dp, end = if (leading) 0.dp else 24.dp, top = 2.dp).size(4.dp).clip(CircleShape).drawBehind { drawRect(container) })
    }
}

private val PuffTop = floatArrayOf(1.0f, 1.22f, 0.9f, 1.15f, 0.86f, 1.08f)
private val PuffBottom = floatArrayOf(0.9f, 1.1f, 0.84f, 1.18f, 0.95f, 1.04f)

/**
 * Paints a cloud behind the content: a pill with a row of puffs along the top and the bottom edge. The number of
 * puffs follows the width, so a long cloud does not get stretched puffs. Painted, not clipped, and without a shadow:
 * the outline is concave.
 */
private fun Modifier.cloud(color: Color, seed: Int): Modifier = drawWithCache {
    val path = cloudPath(size, 14.dp.toPx(), seed)
    onDrawBehind { drawPath(path, color) }
}

internal fun cloudPath(size: Size, maxPuff: Float, seed: Int): Path {
    val w = size.width; val h = size.height
    val puff = min(h * 0.30f, maxPuff)
    val inset = puff * 0.80f
    val body = h - 2 * inset
    return Path().apply {
        addRoundRect(RoundRect(inset * 0.35f, inset, w - inset * 0.35f, h - inset, CornerRadius(body / 2)))
        val count = max(3, ((w - 2 * inset) / (puff * 1.55f)).roundToInt())
        val start = puff * 1.05f
        val span = w - 2 * start
        for (i in 0 until count) {
            val cx = start + span * (i + 0.5f) / count
            val top = puff * PuffTop[(i + seed) % PuffTop.size]
            addOval(Rect(Offset(cx, inset + top * 0.30f), top))
            val bottom = puff * PuffBottom[(i + seed * 2) % PuffBottom.size]
            addOval(Rect(Offset(cx, h - inset - bottom * 0.30f), bottom))
        }
    }
}
