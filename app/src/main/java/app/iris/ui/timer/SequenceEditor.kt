package app.iris.ui.timer

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.anisync.android.R
import com.anisync.android.presentation.home.SoftField
import kotlin.math.roundToInt

/** One timer, or several one after the other. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SequenceChoice(sequence: Boolean, onChoose: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        listOf(false to R.string.sequence_single, true to R.string.sequence_title).forEach { (value, label) ->
            ToggleButton(
                checked = sequence == value, onCheckedChange = { onChoose(value) },
                shapes = if (value) ButtonGroupDefaults.connectedTrailingButtonShapes() else ButtonGroupDefaults.connectedLeadingButtonShapes(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(if (value) "timer-sequence" else "timer-single"),
            ) { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize)) }
        }
    }
}

/** The steps of a sequence: each with its name, its length and whether it waits at its end. They are dragged by the handle, or moved in their menu. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SequenceEditor(draft: SequenceDraft, onChange: () -> Unit) {
    val gap = 8.dp
    val gapPx = with(LocalDensity.current) { gap.toPx() }
    val heights = remember { mutableStateMapOf<Int, Int>() }
    var dragged by remember { mutableIntStateOf(-1) }
    var shift by remember { mutableFloatStateOf(0f) }

    /** The step under the finger changes places with its neighbour as soon as it covers half of it. */
    fun drag(step: StepDraft, by: Float) {
        shift += by
        val down = shift > 0
        val neighbour = draft.steps.getOrNull(draft.steps.indexOf(step) + if (down) 1 else -1) ?: return
        val way = (heights[neighbour.id] ?: return) + gapPx
        if (kotlin.math.abs(shift) > way / 2 && draft.move(step, if (down) 1 else -1)) { shift += if (down) -way else way; onChange() }
    }

    Column(Modifier.fillMaxWidth().testTag("sequence-editor"), verticalArrangement = Arrangement.spacedBy(gap)) {
        draft.steps.forEachIndexed { index, step ->
            key(step.id) {
                StepCard(
                    draft, step, index, onChange,
                    Modifier.onSizeChanged { heights[step.id] = it.height }
                        .zIndex(if (dragged == step.id) 1f else 0f)
                        .offset { IntOffset(0, if (dragged == step.id) shift.roundToInt() else 0) },
                    handle = Modifier.draggable(
                        rememberDraggableState { drag(step, it) }, Orientation.Vertical,
                        onDragStarted = { dragged = step.id; shift = 0f }, onDragStopped = { dragged = -1; shift = 0f },
                    ).testTag("step-handle-$index"),
                    lifted = dragged == step.id,
                )
            }
        }
        FilledTonalButton(onClick = { draft.add(); onChange() }, enabled = draft.canAdd, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 48.dp).testTag("step-add")) {
            Icon(Icons.Outlined.Add, null, Modifier.size(ButtonDefaults.IconSize))
            Text(stringResource(R.string.sequence_add_step), Modifier.padding(start = 8.dp))
        }
        Rounds(draft, onChange)
    }
}

@Composable
private fun StepCard(draft: SequenceDraft, step: StepDraft, index: Int, onChange: () -> Unit, modifier: Modifier, handle: Modifier, lifted: Boolean) {
    val colors = MaterialTheme.colorScheme
    val number = stringResource(R.string.sequence_step_number, index + 1)
    Surface(
        shape = MaterialTheme.shapes.extraLarge, color = if (lifted) colors.surfaceContainerHigh else colors.surfaceContainer,
        shadowElevation = if (lifted) 6.dp else 0.dp, modifier = modifier.fillMaxWidth().testTag("step-$index"),
    ) {
        // The last step of the only round has nothing to wait for.
        val last = draft.rounds == 1 && index == draft.steps.lastIndex
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = if (last) 12.dp else 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The menu does the same without dragging, so this is only for the finger.
                Box(handle.size(40.dp, 48.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.DragIndicator, null, tint = colors.onSurfaceVariant) }
                SoftField(
                    step.name, { step.name = it.take(100); onChange() }, hint = number, singleLine = true, textStyle = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).testTag("step-name-$index"),
                )
                StepMenu(draft, step, index, number, onChange)
            }
            BoxWithConstraints(Modifier.padding(start = 40.dp, end = 48.dp)) {
                val minutes: @Composable (Modifier) -> Unit = { Length(step.minutes, { value -> step.minutes = value; onChange() }, stringResource(R.string.sequence_minutes), number, it.testTag("step-minutes-$index")) }
                val seconds: @Composable (Modifier) -> Unit = { Length(step.seconds, { value -> step.seconds = value; onChange() }, stringResource(R.string.sequence_seconds), number, it.testTag("step-seconds-$index")) }
                // Large type on a narrow phone: side by side the unit would leave no room for the figures.
                if (maxWidth < 180.dp * LocalDensity.current.fontScale) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { minutes(Modifier); seconds(Modifier) }
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { minutes(Modifier.weight(1f)); seconds(Modifier.weight(1f)) }
            }
            if (!last) Row(
                Modifier.fillMaxWidth().toggleable(step.wait, role = Role.Switch) { step.wait = it; onChange() }.heightIn(min = 48.dp).padding(start = 40.dp, end = 12.dp).testTag("step-wait-$index"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.sequence_wait), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(step.wait, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun StepMenu(draft: SequenceDraft, step: StepDraft, index: Int, number: String, onChange: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    @Composable fun item(label: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, act: () -> Unit) = DropdownMenuItem(
        text = { Text(stringResource(label)) }, leadingIcon = { Icon(icon, null) }, enabled = enabled, onClick = { open = false; act(); onChange() },
    )
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("step-menu-$index")) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.sequence_step_menu, number)) }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            item(R.string.sequence_step_up, Icons.Outlined.ArrowUpward, index > 0) { draft.move(step, -1) }
            item(R.string.sequence_step_down, Icons.Outlined.ArrowDownward, index < draft.steps.lastIndex) { draft.move(step, 1) }
            item(R.string.sequence_step_delete, Icons.Outlined.DeleteOutline, draft.canRemove) { draft.remove(step) }
        }
    }
}

/** Minutes or seconds of a step, with the unit inside the field. TalkBack hears which step it belongs to. */
@Composable
private fun Length(value: String, onChange: (String) -> Unit, unit: String, step: String, modifier: Modifier) {
    val said = "$step, $unit"
    SoftField(
        value, { onChange(it.filter(Char::isDigit).take(4)) }, hint = "0", singleLine = true, modifier = modifier.semantics { contentDescription = said },
        textStyle = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum", textAlign = TextAlign.End),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number), suffix = unit,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Rounds(draft: SequenceDraft, onChange: () -> Unit) {
    val said = stringResource(R.string.sequence_rounds_said, draft.rounds)
    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.sequence_rounds), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { draft.fewerRounds(); onChange() }, enabled = draft.rounds > 1, shapes = IconButtonDefaults.shapes(), modifier = Modifier.testTag("rounds-fewer")) {
            Icon(Icons.Outlined.Remove, stringResource(R.string.sequence_rounds_fewer))
        }
        Text(
            draft.rounds.toString(), style = MaterialTheme.typography.titleLargeEmphasized.copy(fontFeatureSettings = "tnum"), textAlign = TextAlign.Center,
            modifier = Modifier.semantics { contentDescription = said; liveRegion = LiveRegionMode.Polite }.testTag("rounds"),
        )
        FilledTonalIconButton(onClick = { draft.moreRounds(); onChange() }, enabled = draft.canRepeat, shapes = IconButtonDefaults.shapes(), modifier = Modifier.testTag("rounds-more")) {
            Icon(Icons.Outlined.Add, stringResource(R.string.sequence_rounds_more))
        }
    }
}
