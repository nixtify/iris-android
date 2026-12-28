package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.MoreTime
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.IconButtonDefaults
import app.iris.ui.motion.IrisMotion
import app.iris.ui.timer.SequenceAhead
import app.iris.ui.timer.stepName
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.local.LocalEntry
import app.iris.local.LocalFormat
import app.iris.local.LocalStore
import app.iris.local.ReminderScheduler
import app.iris.local.SequenceText
import app.iris.local.TimerSequence
import com.anisync.android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The last word of a text: "3" in "Step 1 of 3" does not stand alone in a line. */
private val LastWord = Regex(" (\\S+)$")

/** What the store holds for a timer right now. [TimerNow.loaded] false: not read yet. A loaded null entry: the timer is gone. */
data class TimerNow(val loaded: Boolean, val entry: LocalEntry?)

/** Follows one timer in the store, so a card in the conversation shows what voice, list or notification did to it. */
@Composable
fun rememberTimer(id: String): State<TimerNow> {
    val context = LocalContext.current.applicationContext
    val changes by LocalStore.changes.collectAsStateWithLifecycle()
    return produceState(TimerNow(false, null), changes, id) {
        value = withContext(Dispatchers.IO) { runCatching { TimerNow(true, LocalStore(context).get(id)) }.getOrDefault(TimerNow(false, null)) }
    }
}

/**
 * A timer with its controls: the time left in large figures, the bar that empties, and pause or resume, one more
 * minute, start again and stop. A timer that has ended offers only start again and stop (which also ends the ringing).
 * A sequence shows the step it is at in the same way, and below it what comes next.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TimerPanel(entry: LocalEntry, showTitle: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = entry.pending && !entry.paused && !entry.waits
    val sequence = entry.sequence
    LaunchedEffect(entry.dueAt, running) {
        now = System.currentTimeMillis()
        while (running && now < (entry.dueAt ?: 0)) { delay(200); now = System.currentTimeMillis() }
    }
    val left = if (entry.pending) entry.leftAt(now) else 0L
    // Between two steps the time is up for a moment, and nothing has ended.
    val ended = !entry.pending || (running && left == 0L && sequence?.isLast != false)
    fun act(step: ReminderScheduler.(String) -> Unit) { scope.launch(Dispatchers.IO) { runCatching { ReminderScheduler(context).step(entry.id) } } }

    val live = LocalCardsLive.current
    val progress = { if (entry.durationMs > 0) (left.toFloat() / entry.durationMs).coerceIn(0f, 1f) else 0f }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // The ring empties as the time runs; its wave rests while the timer is paused. Pause and resume sit in its middle.
            Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                if (!ended && !entry.waits && entry.durationMs > 0) {
                    if (IrisMotion.level.decorates && !entry.paused) CircularWavyProgressIndicator(progress = progress, modifier = Modifier.fillMaxSize())
                    else CircularProgressIndicator(progress = progress, modifier = Modifier.fillMaxSize())
                }
                if (!live) Unit
                else if (ended) FilledIconButton(shapes = IconButtonDefaults.shapes(), onClick = { act { restart(it) } }, enabled = entry.durationMs > 0, modifier = Modifier.size(IconButtonDefaults.mediumContainerSize())) {
                    Icon(Icons.Outlined.Replay, stringResource(R.string.local_timer_restart))
                }
                else FilledIconButton(shapes = IconButtonDefaults.shapes(), onClick = { if (!running) act { resume(it) } else act { pause(it) } }, modifier = Modifier.size(IconButtonDefaults.mediumContainerSize())) {
                    if (!running) Icon(Icons.Outlined.PlayArrow, stringResource(R.string.local_timer_resume)) else Icon(Icons.Outlined.Pause, stringResource(R.string.local_timer_pause))
                }
            }
            Column(Modifier.weight(1f)) {
                val figures = if (ended || entry.waits) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.displayMediumEmphasized
                Text(
                    when { ended -> stringResource(R.string.local_timer_ended); entry.waits -> stringResource(R.string.sequence_waits); else -> LocalFormat.clock((left + 999) / 1000) },
                    style = figures.copy(fontFeatureSettings = "tnum"),
                    color = if (entry.paused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    // from an hour on there are more figures than fit beside the ring on a small phone
                    maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = figures.fontSize),
                )
                if (sequence != null && !ended) StepLine(sequence, entry.waits)
                val note = listOfNotNull(
                    entry.title.takeIf { showTitle }, sequence?.takeUnless { ended }?.let { SequenceText.place(LocalContext.current, it).replace(LastWord, "\u00A0$1") },
                    stringResource(R.string.local_timer_paused).takeIf { entry.paused },
                ).joinToString(" · ")
                if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (sequence == null) 2 else 4, overflow = TextOverflow.Ellipsis)
            }
        }
        if (sequence != null && !ended) SequenceAhead(sequence, entry.waits, onSkip = { act { skip(it) } })
        if (live) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!ended) FilledTonalButton(onClick = { act { extend(it, 60_000) } }, shapes = ButtonDefaults.shapes()) {
                Icon(Icons.Outlined.MoreTime, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.local_timer_add_minute), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!ended && entry.durationMs > 0) FilledTonalIconButton(shapes = IconButtonDefaults.shapes(), onClick = { act { restart(it) } }) { Icon(Icons.Outlined.Replay, stringResource(R.string.local_timer_restart)) }
            Spacer(Modifier.weight(1f))
            FilledTonalIconButton(shapes = IconButtonDefaults.shapes(), onClick = { act { done(it) } }) { Icon(Icons.Outlined.Stop, stringResource(R.string.local_timer_stop), Modifier.size(22.dp)) }
        }
    }
}

/** The step a sequence is at. One without a name has only its place, which stands below; with rounds that is the round, so its number is said here. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepLine(sequence: TimerSequence, waits: Boolean) {
    if (sequence.step.name.isBlank() && sequence.rounds == 1 && !waits) return
    val name = stepName(sequence, sequence.at)
    Text(
        if (waits) stringResource(R.string.sequence_step_over, name) else name,
        style = MaterialTheme.typography.titleMediumEmphasized.copy(hyphens = Hyphens.Auto), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("sequence-step"),
    )
}
