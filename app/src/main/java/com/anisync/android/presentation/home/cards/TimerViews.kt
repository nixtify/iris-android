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
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.local.LocalEntry
import app.iris.local.LocalFormat
import app.iris.local.LocalStore
import app.iris.local.ReminderScheduler
import com.anisync.android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
 */
@Composable
fun TimerPanel(entry: LocalEntry, showTitle: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = entry.pending && !entry.paused
    LaunchedEffect(entry.dueAt, running) {
        now = System.currentTimeMillis()
        while (running && now < (entry.dueAt ?: 0)) { delay(200); now = System.currentTimeMillis() }
    }
    val left = if (entry.pending) entry.leftAt(now) else 0L
    val ended = !entry.pending || (running && left == 0L)
    fun act(step: ReminderScheduler.(String) -> Unit) { scope.launch(Dispatchers.IO) { runCatching { ReminderScheduler(context).step(entry.id) } } }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (ended) stringResource(R.string.local_timer_ended) else LocalFormat.clock((left + 999) / 1000),
                style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = if (entry.paused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            val note = listOfNotNull(entry.title.takeIf { showTitle }, stringResource(R.string.local_timer_paused).takeIf { entry.paused }).joinToString(" · ")
            if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(bottom = 6.dp))
        }
        if (!ended && entry.durationMs > 0) LinearProgressIndicator(
            progress = { (left.toFloat() / entry.durationMs).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!ended) {
                FilledIconButton(onClick = { if (entry.paused) act { resume(it) } else act { pause(it) } }) {
                    if (entry.paused) Icon(Icons.Outlined.PlayArrow, stringResource(R.string.local_timer_resume)) else Icon(Icons.Outlined.Pause, stringResource(R.string.local_timer_pause))
                }
                FilledTonalButton(onClick = { act { extend(it, 60_000) } }) { Text(stringResource(R.string.local_timer_add_minute)) }
            }
            if (entry.durationMs > 0) FilledTonalIconButton(onClick = { act { restart(it) } }) { Icon(Icons.Outlined.Replay, stringResource(R.string.local_timer_restart)) }
            Spacer(Modifier.weight(1f))
            FilledTonalIconButton(onClick = { act { done(it) } }) { Icon(Icons.Outlined.Stop, stringResource(R.string.local_timer_stop), Modifier.size(22.dp)) }
        }
    }
}
