@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.local.LocalFormat
import app.iris.today.DayEntry
import app.iris.today.DayNow
import app.iris.today.Part
import app.iris.today.Reading
import app.iris.today.Time
import app.iris.today.UpNext
import app.iris.today.WholeDay.Kind
import app.iris.ui.preview.ButtonHeight
import app.iris.ui.preview.PanelFrame
import app.iris.ui.preview.PanelHandle
import app.iris.ui.preview.PanelMeasures
import app.iris.ui.preview.PanelSize
import com.anisync.android.R
import kotlinx.coroutines.delay

/** The day in the preview panel: what the header has no room for (docs/DESIGN.md, section 11). Nothing in it waits for an answer. */
@Composable
internal fun DayPanel(
    day: DayNow,
    room: Dp,
    keyboard: Boolean,
    onClose: () -> Unit,
    onRetry: (Part) -> Unit,
    opener: (Part) -> ((DayEntry) -> Unit)?,
    modifier: Modifier = Modifier,
    clock: () -> Long = System::currentTimeMillis,
) {
    val title = stringResource(R.string.today_whole)
    PanelFrame(
        "day", title, room - PanelMeasures.Gap, keyboard, modifier,
        // in less room there is hardly more to see than the weather, which the header had too
        at = PanelSize.FULL,
        strip = {
            Row(Modifier.fillMaxWidth().heightIn(min = PanelMeasures.Strip).padding(start = 20.dp, end = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Title(title, Modifier.weight(1f))
                IconButton(onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.preview_close)) }
            }
        },
        head = {
            Column {
                PanelHandle()
                Title(title, Modifier.padding(horizontal = 20.dp))
            }
        },
        content = { DayContent(day, onRetry, opener, clock) },
        foot = { OutlinedButton(onClose, Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().heightIn(min = ButtonHeight)) { Text(stringResource(R.string.preview_close), maxLines = 1) } },
    )
}

@Composable
private fun Title(text: String, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Icon(Icons.Outlined.Today, null, tint = MaterialTheme.colorScheme.primary)
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun DayContent(day: DayNow, onRetry: (Part) -> Unit, opener: (Part) -> ((DayEntry) -> Unit)?, clock: () -> Long) {
    val context = LocalContext.current
    @Composable fun rows(rows: List<UpNext.Row>) = rows.forEach { row ->
        val open = opener(row.entry.part)
        val time = if (row.entry.part == Part.TIMERS) timeLeft(row.entry, clock) else row.timeUnderHeading(context, day.date)
        TodayRow(
            row.entry.icon(), row.entry.title(context), Modifier.testTag("day-row"), time, lines = if (row.entry.part == Part.HOMEWORK) HOMEWORK_LINES else 2,
            onOpen = open?.let { { it(row.entry) } }, opens = stringResource(R.string.today_open, row.entry.part.name(context)),
        )
    }
    Column(
        Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp).verticalScroll(rememberScrollState()).testTag("day-content"),
        Arrangement.spacedBy(8.dp),
    ) {
        TodayDay(day, moving = true, onWeek = null, whole = true)
        if (day.next.free) TodayRow(Icons.Outlined.EventAvailable, AnnotatedString(stringResource(R.string.glance_no_events)))
        if (day.whole.next.isNotEmpty()) { Heading(R.string.today_next); rows(day.whole.next) }
        for (section in day.whole.sections) {
            Heading(when (section.kind) {
                Kind.LESSONS -> R.string.today_part_lessons
                Kind.EVENTS -> R.string.today_events
                Kind.DUE -> R.string.today_due
                Kind.RUNNING -> R.string.today_running
            })
            rows(section.rows)
            section.open.forEach { (part, reading) -> Missing(part, reading, part in day.asking, day, onRetry) }
        }
    }
}

@Composable
private fun Heading(text: Int) = Text(
    stringResource(text), Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() },
    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
)

/** A part that is still being read, or could not be: without a word a missing timetable looks like a day off. */
@Composable
private fun Missing(part: Part, reading: Reading, asking: Boolean, day: DayNow, onRetry: (Part) -> Unit) {
    val context = LocalContext.current
    val name = part.name(context)
    val unreadable = reading as? Reading.Unreadable
    val reads = asking || unreadable == null
    val text = if (reads) stringResource(R.string.today_reading, name) else unreadable!!.trouble(context, part, day.date)
    TodayRow(if (reads) Icons.Outlined.CloudSync else Icons.Outlined.CloudOff, AnnotatedString(text), Modifier.testTag("day-missing-$part"), quiet = true) {
        // where the user has to change something first, asking again only fails again
        if (!reads && unreadable?.why == Reading.Why.NOT_REACHED) {
            val again = stringResource(R.string.today_again_what, name)
            TextButton({ onRetry(part) }, Modifier.semantics { contentDescription = again }) { Text(stringResource(R.string.today_again), maxLines = 1) }
        }
    }
}

/** What is left of a timer, every second anew. */
@Composable
private fun timeLeft(timer: DayEntry, clock: () -> Long): String {
    val end = (timer.time as Time.At).begin.toEpochMilli()
    var left by remember(end) { mutableLongStateOf(end - clock()) }
    LaunchedEffect(end) { while (left > 0) { delay((left - 1) % 1000 + 1); left = end - clock() } }
    return LocalFormat.clock((left + 999) / 1000)
}

/** Homework is a sentence and not a title. */
private const val HOMEWORK_LINES = 6
