package app.iris.local

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anisync.android.R
import com.anisync.android.ui.theme.AppTheme
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * The page of a finished timer, shown over the lock screen and over other apps, like a clock's alarm: the timer's name, Stop,
 * "+10 minutes", and a swipe sideways to stop. It closes by itself when the timer is stopped from the notification or elsewhere.
 */
class TimerRingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val id = intent.getStringExtra(EXTRA_ID)
        if (id == null) { finish(); return }
        val scheduler = ReminderScheduler(this)
        setContent {
            AppTheme(darkTheme = true, dynamicColor = false) {
                RingScreen(
                    timer = { LocalStore(this).get(id)?.let(::page) },
                    onGoOn = { scheduler.resume(id); finish() },
                    onStop = { scheduler.done(id); finish() },
                    onMore = { title -> scheduler.startTimer(MORE_SECONDS, title); scheduler.done(id); finish() },
                    onGone = { finish() },
                )
            }
        }
    }

    /** What the page says of [entry]; null when there is nothing to stop any more, for a sequence also once it has gone on. */
    private fun page(entry: LocalEntry): RingPage? = when {
        entry.sequence == null -> RingPage(getString(R.string.local_timer_finished), entry.title)
        entry.waits -> RingPage(getString(R.string.sequence_step_over, SequenceText.step(this, entry.sequence)),
            entry.sequence.next?.name.orEmpty().let { if (it.isBlank()) entry.title else getString(R.string.sequence_then, it) }, waits = true)
        entry.pending -> null
        else -> RingPage(getString(R.string.local_timer_finished), entry.title)
    }

    companion object {
        const val EXTRA_ID = "timer-id"
        /** The "+10 minutes" button starts a new timer of this length with the same name. */
        const val MORE_SECONDS = 600L
    }
}

/** [waits]: a sequence goes on from here, instead of ten more minutes. */
internal data class RingPage(val headline: String, val name: String, val waits: Boolean = false)

@Composable
internal fun RingScreen(timer: () -> RingPage?, onGoOn: () -> Unit, onStop: () -> Unit, onMore: (String) -> Unit, onGone: () -> Unit) {
    var page by remember { mutableStateOf(timer() ?: RingPage("", "")) }
    // Stopped from the notification or elsewhere: the entry is gone and this page goes with it.
    LaunchedEffect(Unit) { while (true) { delay(1000); val now = timer(); if (now == null) { onGone(); break } else page = now } }
    var drag by remember { mutableStateOf(0f) }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { drag = 0f },
                    onDragCancel = { drag = 0f },
                ) { _, delta -> drag += delta; if (abs(drag) > 220.dp.toPx()) onStop() }
            }
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(page.headline, fontSize = 40.sp, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        if (page.name.isNotBlank()) Text(page.name, fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FilledTonalButton(onClick = { if (page.waits) onGoOn() else onMore(page.name) }, modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(stringResource(if (page.waits) R.string.local_timer_resume else R.string.local_ring_more), fontSize = 20.sp, modifier = Modifier.padding(vertical = 10.dp))
            }
            Button(onClick = onStop, modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(stringResource(R.string.local_timer_stop), fontSize = 20.sp, modifier = Modifier.padding(vertical = 10.dp))
            }
        }
        Text(stringResource(R.string.local_ring_swipe), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 24.dp))
    }
}
