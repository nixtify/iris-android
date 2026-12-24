package app.iris.ui.timer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.local.LocalFormat
import app.iris.local.TimerSequence
import com.anisync.android.R
import com.anisync.android.presentation.home.cards.CardTile
import com.anisync.android.presentation.home.cards.LocalCardsLive

/** How many of the steps ahead are named; the others are counted. */
private const val NAMED = 3

/**
 * What comes after the step that runs: the next steps with their lengths, the first with the button that goes on to it now. Nothing
 * after the last one. [waiting]: the step is over and the sequence waits, so the large button in the ring goes on and there is no second one.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SequenceAhead(sequence: TimerSequence, waiting: Boolean, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    val ahead = sequence.ahead.toList()
    if (ahead.isEmpty()) return
    CardTile(modifier.testTag("sequence-ahead")) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val skips = !waiting && LocalCardsLive.current
                val label = stringResource(if (sequence.step.wait && !waiting) R.string.sequence_ahead_waits else R.string.sequence_ahead)
                Ahead(sequence, ahead.first(), label, Modifier.weight(1f).padding(end = if (skips) 0.dp else 8.dp))
                if (skips) FilledTonalIconButton(onClick = onSkip, shapes = IconButtonDefaults.shapes(), modifier = Modifier.testTag("sequence-skip")) {
                    Icon(Icons.Outlined.SkipNext, stringResource(R.string.sequence_next))
                }
            }
            ahead.drop(1).take(NAMED - 1).forEach { Ahead(sequence, it, null, Modifier.fillMaxWidth().padding(end = 8.dp, top = 4.dp, bottom = 4.dp)) }
            val more = ahead.size - NAMED
            if (more > 0) Text(
                pluralStringResource(R.plurals.sequence_more, more, more), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
        }
    }
}

/** The step at position [at] in one line: its name and its length, below a [label] if it has one. */
@Composable
private fun Ahead(sequence: TimerSequence, at: Int, label: String?, modifier: Modifier) {
    val step = sequence.stepAt(at)
    val name = stepName(sequence, at)
    val seconds = step.durationMs / 1000
    val said = listOfNotNull(label, name, LocalFormat.duration(seconds, LocalConfiguration.current.locales[0].language == "de")).joinToString(", ")
    Column(modifier.clearAndSetSemantics { contentDescription = said }) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(LocalFormat.clock(seconds), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** The name of the step at position [at], or its number when it has none. */
@Composable
internal fun stepName(sequence: TimerSequence, at: Int): String =
    sequence.stepAt(at).name.ifBlank { stringResource(R.string.sequence_step_number, at % sequence.steps.size + 1) }
