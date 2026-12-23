package com.anisync.android.presentation.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.iris.assistant.Clarifier
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** One Material surface group, anchored at the input's left edge. Gaps are genuinely transparent. */
@Composable
fun ClarifyCloud(suggestions: List<Clarifier.Offer>, onPick: (Clarifier.Offer) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(suggestions.take(Clarifier.MAX)) }
    LaunchedEffect(suggestions) { if (suggestions.isNotEmpty()) shown = suggestions.take(Clarifier.MAX) }
    val moves = IrisMotion.level.moves
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedVisibility(
        visible = suggestions.isNotEmpty(), modifier = modifier,
        enter = if (!moves) fadeIn(fade) else scaleIn(IrisMotion.bouncySpring(.72f, Spring.StiffnessMediumLow), initialScale = .78f, transformOrigin = TransformOrigin(0f, 1f)) +
            fadeIn(tween(130)) + slideInVertically(tween(210)) { it / 6 },
        exit = if (!moves) fadeOut(fade) else scaleOut(tween(140), targetScale = .84f, transformOrigin = TransformOrigin(0f, 1f)) +
            fadeOut(tween(130)) + slideOutVertically(tween(140)) { it / 5 },
    ) {
        val threshold = with(LocalDensity.current) { 44.dp.toPx() }
        var dragged by remember { mutableFloatStateOf(0f) }
        val dismiss = stringResource(R.string.local_hide_suggestions)
        val pane = stringResource(R.string.clarify_accessibility_title)
        val entries = if (suggestions.isNotEmpty()) suggestions.take(Clarifier.MAX) else shown
        val colors = MaterialTheme.colorScheme
        val phase = if (IrisMotion.level.decorates) {
            rememberInfiniteTransition(label = "thought-outline").animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(5800, easing = LinearEasing)), label = "breath")
        } else remember { mutableFloatStateOf(0f) }
        // Intrinsic width follows the longest label, capped only by the host pane. Long labels wrap.
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = FloatingEdge, vertical = 4.dp)) {
            Column(Modifier.widthIn(max = maxWidth).width(IntrinsicSize.Max)
                .testTag("clarification-cloud")
                .semantics { paneTitle = pane; isTraversalGroup = true; customActions = listOf(CustomAccessibilityAction(dismiss) { onDismiss(); true }) }
                .pointerInput(threshold) {
                    detectVerticalDragGestures(onDragStart = { dragged = 0f }, onDragCancel = { dragged = 0f }, onDragEnd = { if (dragged >= threshold) onDismiss(); dragged = 0f }) { change, distance ->
                        dragged = (dragged + distance).coerceAtLeast(0f)
                        if (dragged > 0f) change.consume()
                    }
                }.graphicsLayer { translationY = dragged; alpha = (1f - dragged / (threshold * 2.8f)).coerceIn(.1f, 1f) },
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                entries.forEachIndexed { i, offer ->
                    key(offer.token) {
                        val shape = remember(i, entries.size, phase) { ThoughtSegment(i == 0, i == entries.lastIndex, phase) }
                        Surface(onClick = { onPick(offer) }, shape = shape,
                            color = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .dropShadow(shape, Shadow(radius = 12.dp, color = Color.Black.copy(alpha = .19f), offset = DpOffset(0.dp, 6.dp)))
                                .testTag("clarify-${offer.label}")) {
                            Box(Modifier.clip(shape).drawBehind {
                                drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .13f), Color.Transparent, colors.primary.copy(alpha = .04f)), Offset.Zero, Offset(size.width, size.height)))
                            }.padding(horizontal = 29.dp, vertical = if (i == 0 || i == entries.lastIndex) 20.dp else 17.dp)) {
                                Text(offer.display, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 3)
                            }
                        }
                    }
                }
                // The diminishing trail points to the composer, rather than to the middle of the screen.
                Column(Modifier.padding(start = 19.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Surface(Modifier.padding(start = 8.dp).size(9.dp), shape = CircleShape, color = colors.primaryContainer, shadowElevation = 4.dp) {}
                    Surface(Modifier.size(5.dp), shape = CircleShape, color = colors.primaryContainer, shadowElevation = 2.dp) {}
                }
            }
        }
    }
}

/** Flat inner edges keep the six-dp gaps clean; only the group's outer silhouette breathes. */
private class ThoughtSegment(private val first: Boolean, private val last: Boolean, private val phase: State<Float>) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val wave = with(density) { 6.dp.toPx() }
        val inset = with(density) { 4.dp.toPx() }
        val left = inset
        val right = size.width - inset
        val top = if (first) wave else 0f
        val bottom = if (last) size.height - wave else size.height
        val radius = min(with(density) { 21.dp.toPx() }, min((right - left) / 3, (bottom - top) / 2))
        val path = Path()
        // Wide, tangent-continuous lobes read as a soft cloud, rather than a scalloped border.
        // All movement stays inside this outline, so the straight transparent gaps never close.
        fun waves(from: Offset, to: Offset, outward: Offset, enabled: Boolean, count: Int) {
            if (!enabled) { path.lineTo(to.x, to.y); return }
            val step = (to - from) / count.toFloat()
            repeat(count) { n ->
                val a = from + step * n.toFloat()
                val amplitude = .72f + .24f * sin(phase.value + n * 1.9f)
                val bulge = outward * amplitude
                val c1 = a + step * .25f
                val c2 = c1 + bulge
                val peak = a + step * .5f + bulge
                path.cubicTo(c1.x, c1.y, c2.x, c2.y, peak.x, peak.y)
                val c3 = a + step * .75f + bulge
                val c4 = a + step * .75f
                val end = a + step
                path.cubicTo(c3.x, c3.y, c4.x, c4.y, end.x, end.y)
            }
        }
        val across = max(2, ((right - left - radius * 2) / with(density) { 55.dp.toPx() }).toInt())
        path.moveTo(left + radius, top)
        waves(Offset(left + radius, top), Offset(right - radius, top), Offset(0f, -wave), first, across)
        path.quadraticTo(right, top, right, top + radius)
        waves(Offset(right, top + radius), Offset(right, bottom - radius), Offset(inset, 0f), true, 1)
        path.quadraticTo(right, bottom, right - radius, bottom)
        waves(Offset(right - radius, bottom), Offset(left + radius, bottom), Offset(0f, wave), last, across)
        path.quadraticTo(left, bottom, left, bottom - radius)
        waves(Offset(left, bottom - radius), Offset(left, top + radius), Offset(-inset, 0f), true, 1)
        path.quadraticTo(left, top, left + radius, top)
        path.close()
        return Outline.Generic(path)
    }
}
