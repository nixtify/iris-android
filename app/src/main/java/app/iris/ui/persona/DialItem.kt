package app.iris.ui.persona

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.components.rememberControlledSliderState
import com.anisync.android.presentation.util.rememberHapticFeedback
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** One step of a [DialItem]: its name, what it does, and how Iris may sound on it. */
data class DialStep(val name: String, val about: String, val example: String? = null)

/**
 * A slider with named steps (docs/design/persona.md): its name, the step it stands on, the slider, what the step does and an example.
 * [at] counts the [steps] from 0. While the finger moves only this item changes; [onTurn] comes once it lets go. There is never a number
 * or a percentage, and nothing below moves while dragging, because the item has room for its longest step from the start.
 */
@Composable
fun DialItem(name: String, steps: List<DialStep>, at: Int, onTurn: (Int) -> Unit, modifier: Modifier = Modifier) {
    var shown by remember(at) { mutableIntStateOf(at) }
    val haptic = rememberHapticFeedback()
    fun show(step: Int) {
        val next = step.coerceIn(steps.indices)
        if (next == shown) return
        shown = next
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    fun turn(step: Int) { show(step); if (shown != at) onTurn(shown) }

    val position = stringResource(R.string.persona_step_of, steps[shown].name, shown + 1, steps.size)
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(4.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // the slider says both
            DialHead(name, steps.map { it.name }, shown, Modifier.clearAndSetSemantics {})
            Slider(
                state = rememberControlledSliderState(shown.toFloat(), 0f..steps.lastIndex.toFloat(), steps.size - 2),
                onValueChange = { show(it.roundToInt()) },
                onValueChangeFinished = { turn(shown) },
                modifier = Modifier
                    // Of two steps the slider makes a continuous one, which TalkBack and the arrow keys move by a fraction: here every push is a whole step.
                    .onPreviewKeyEvent { event ->
                        val by = when (event.key) { Key.DirectionRight -> if (rightToLeft) -1 else 1; Key.DirectionLeft -> if (rightToLeft) 1 else -1; else -> return@onPreviewKeyEvent false }
                        if (event.type == KeyEventType.KeyDown) turn(shown + by)
                        true
                    }
                    .semantics {
                        contentDescription = name
                        stateDescription = position
                        setProgress { to -> turn((if (to > shown) ceil(to) else floor(to)).toInt()); true }
                    },
            )
            val step = steps[shown]
            val heard = step.example?.let { stringResource(R.string.persona_step_heard, step.about, it) } ?: step.about
            Box(Modifier.clearAndSetSemantics { contentDescription = heard; liveRegion = LiveRegionMode.Polite }) {
                steps.forEachIndexed { i, one -> StepText(one, Modifier.shownIf(i == shown)) }
            }
        }
    }
}

/** What the step does and, like a small bubble of Iris, how it sounds. */
@Composable
private fun StepText(step: DialStep, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(step.about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    step.example?.let {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp)) {
            Text(it, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** [name] at the start and the shown one of [labels] at the end. If the widest label does not fit beside the name, all of them stand below it. */
@Composable
private fun DialHead(name: String, labels: List<String>, shown: Int, modifier: Modifier = Modifier) = Layout(
    modifier = modifier.fillMaxWidth(),
    content = {
        Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        labels.forEachIndexed { i, label -> Text(label, Modifier.shownIf(i == shown), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
    },
) { measurables, constraints ->
    val texts = measurables.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
    val title = texts.first()
    val steps = texts.drop(1)
    val beside = title.width + 12.dp.roundToPx() + steps.maxOf { it.width } <= constraints.maxWidth
    val top = if (beside) 0 else title.height
    layout(constraints.maxWidth, maxOf(title.height, top + steps.maxOf { it.height })) {
        title.placeRelative(0, 0)
        steps.forEach { it.placeRelative(if (beside) constraints.maxWidth - it.width else 0, top) }
    }
}

/** All steps lie on top of each other, so the item is as high as the highest needs; the one that counts is faded in. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Modifier.shownIf(on: Boolean): Modifier {
    val alpha by animateFloatAsState(if (on) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "step")
    return graphicsLayer { this.alpha = alpha }
}
