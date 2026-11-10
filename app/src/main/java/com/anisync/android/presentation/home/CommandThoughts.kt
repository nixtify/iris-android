package com.anisync.android.presentation.home

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.iris.local.CommandIdeas
import com.anisync.android.R

/** Floating thought clouds, painted with Iris theme colours. Tap chooses; a downward swipe dismisses. */
@Composable
fun CommandThoughts(draft: String, motion: Boolean, onPick: (String) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val de = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "de"
    val ideas = remember(draft, de) { CommandIdeas.suggest(draft, de) }
    val density = LocalDensity.current
    val threshold = with(density) { 48.dp.toPx() }
    var dragged by remember { mutableFloatStateOf(0f) }
    val hideLabel = stringResource(R.string.local_hide_suggestions)
    Column(modifier
        .semantics { customActions = listOf(CustomAccessibilityAction(hideLabel) { onDismiss(); true }) }
        .pointerInput(threshold) {
            detectVerticalDragGestures(onDragStart = { dragged = 0f }, onDragEnd = { if (dragged >= threshold) onDismiss(); dragged = 0f }, onDragCancel = { dragged = 0f }) { change, amount ->
                dragged = (dragged + amount).coerceAtLeast(0f)
                if (dragged > 0f) change.consume()
            }
        }
        .graphicsLayer { translationY = dragged; alpha = (1f - dragged / (threshold * 3)).coerceIn(.2f, 1f) }
        .padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ideas.chunked(2).forEachIndexed { row, pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                pair.forEachIndexed { column, idea ->
                    key(idea.id) {
                        val index = row * 2 + column
                        val drift = if (motion) {
                            val transition = rememberInfiniteTransition(label = "thought-${idea.id}")
                            val value by transition.animateFloat(initialValue = -1f, targetValue = 1f, animationSpec = infiniteRepeatable(tween(2200 + index * 380, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
                            value
                        } else 0f
                        Column(Modifier.weight(1f).graphicsLayer {
                            translationY = drift * (3 + index % 2).dp.toPx()
                            translationX = drift * (if (index % 2 == 0) 2 else -2).dp.toPx()
                            rotationZ = drift * .65f
                        }) {
                            Surface(onClick = { onPick(idea.command) }, shape = ThoughtShape, color = if (index % 2 == 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = if (index % 2 == 0) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)) {
                                Box(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                                    Text(idea.label, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
                                }
                            }
                            Surface(Modifier.padding(start = if (column == 0) 34.dp else 80.dp).size(8.dp), shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {}
                            Surface(Modifier.padding(start = if (column == 0) 44.dp else 72.dp, top = 2.dp).size(4.dp), shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {}
                        }
                    }
                }
            }
        }
    }
}

private object ThoughtShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width; val h = size.height
        return Outline.Generic(Path().apply {
            moveTo(.13f*w, .23f*h)
            cubicTo(.08f*w, .04f*h, .28f*w, -.02f*h, .36f*w, .1f*h)
            cubicTo(.44f*w, -.04f*h, .65f*w, -.01f*h, .7f*w, .12f*h)
            cubicTo(.87f*w, .01f*h, 1.01f*w, .19f*h, .94f*w, .38f*h)
            cubicTo(1.05f*w, .55f*h, .98f*w, .82f*h, .87f*w, .8f*h)
            cubicTo(.88f*w, 1.01f*h, .66f*w, 1.04f*h, .6f*w, .91f*h)
            cubicTo(.49f*w, 1.05f*h, .29f*w, 1.02f*h, .25f*w, .89f*h)
            cubicTo(.07f*w, 1.01f*h, -.02f*w, .78f*h, .06f*w, .64f*h)
            cubicTo(-.03f*w, .45f*h, .01f*w, .25f*h, .13f*w, .23f*h)
            close()
        })
    }
}
