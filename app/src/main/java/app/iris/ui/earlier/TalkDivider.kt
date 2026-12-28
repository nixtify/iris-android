package app.iris.ui.earlier

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.skills.ClockFormat
import app.iris.ui.list.DayWords
import com.anisync.android.R
import com.anisync.android.presentation.home.TalkStart
import java.time.LocalDate
import java.time.ZoneId

/**
 * Between two talks: when the lower one began and what it is about. A screen reader jumps from one to the next as headings. A tap offers
 * to go on with its topic, where [onGoOn] can do that.
 */
@Composable
internal fun TalkDivider(start: TalkStart, modifier: Modifier = Modifier, onGoOn: ((topic: String) -> Unit)? = null) {
    val topic = start.topic
    if (topic == null || onGoOn == null) return Start(start, modifier)
    var open by remember { mutableStateOf(false) }
    val options = stringResource(R.string.topic_options)
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        Start(start, Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = options, role = Role.Button) { open = true })
        // at the middle, where the words are
        Box {
            DropdownMenu(open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.topic_go_on)) }, leadingIcon = { Icon(Icons.Outlined.Forum, null) }, onClick = { open = false; onGoOn(topic) })
            }
        }
    }
}

@Composable
private fun Start(start: TalkStart, modifier: Modifier) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val today = LocalDate.now()
    val day = remember(start, today, configuration) {
        val at = start.at.atZone(ZoneId.systemDefault())
        DayWords(context, today, ClockFormat.formatter(context, configuration.locales[0])).say(at.toLocalDate(), DayWords.Weekdays.Past, at.toLocalTime())
    }
    // the first message may have several lines, and the divider has one
    val title = remember(start) { start.title.trim().replace(Whitespace, " ") }
    Row(
        modifier.fillMaxWidth().heightIn(min = 32.dp).padding(vertical = 4.dp).semantics(mergeDescendants = true) { heading() }.testTag("talk"),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        val line = Modifier.weight(1f)
        HorizontalDivider(line, color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            if (title.isEmpty()) day else stringResource(R.string.talk_start, day, title),
            // a long title leaves some of the line on both sides
            Modifier.layout { text, room ->
                val placed = text.measure(room.copy(maxWidth = (room.maxWidth - 48.dp.roundToPx()).coerceAtLeast(room.minWidth)))
                layout(placed.width, placed.height) { placed.place(0, 0) }
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        HorizontalDivider(line, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private val Whitespace = Regex("\\s+")
