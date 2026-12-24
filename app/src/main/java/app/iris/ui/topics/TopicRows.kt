@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.topics

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import app.iris.history.LooseTalk
import app.iris.history.Reading
import app.iris.history.Topic
import app.iris.skills.ClockFormat
import app.iris.ui.list.DayWords
import app.iris.ui.list.MarkedText
import app.iris.ui.list.Piece
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionTonalIcon
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal val Topic.name: String @Composable get() = title ?: stringResource(R.string.topic_untitled)

/** A topic in a group of [of]. A tap reads it; what else can be done with it is in its menu. [found]: the title as a search marked it. */
@Composable
internal fun TopicRow(topic: Topic, index: Int, of: Int, model: TopicsModel, modifier: Modifier = Modifier, found: List<Piece>? = null) {
    val name = topic.name
    ItemRow(
        name, found, topic.lastAt, topic.id, if (topic.pinned) Icons.Outlined.PushPin else Icons.Outlined.Forum, index, of, model, modifier,
        iconSays = if (topic.pinned) stringResource(R.string.topic_pinned) else null, onOpen = { model.open(Reading.OfTopic(topic.id)) },
        choices = listOf(
            Choice(R.string.topic_rename, Icons.Outlined.Edit) { model.askTitle(topic) },
            Choice(if (topic.pinned) R.string.topic_unpin else R.string.topic_pin, Icons.Outlined.PushPin) { model.pin(topic) },
            Choice(R.string.topic_delete, Icons.Outlined.DeleteOutline) { model.askDelete(topic) },
        ),
    )
}

/** A talk without a topic, known by its first words. */
@Composable
internal fun TalkRow(talk: LooseTalk, index: Int, of: Int, model: TopicsModel, modifier: Modifier = Modifier, found: List<Piece>? = null) {
    ItemRow(
        talk.words, found, talk.lastAt, talk.id, Icons.Outlined.ChatBubbleOutline, index, of, model, modifier, onOpen = { model.open(Reading.OfTalk(talk.id)) },
        choices = listOf(
            Choice(R.string.topic_move, Icons.AutoMirrored.Outlined.DriveFileMove) { model.askPlace(talk) },
            Choice(R.string.topic_delete, Icons.Outlined.DeleteOutline) { model.askDelete(talk) },
        ),
    )
}

/** A line in the menu of a row. */
private class Choice(@param:StringRes val label: Int, val icon: ImageVector, val act: () -> Unit)

@Composable
private fun ItemRow(
    name: String, found: List<Piece>?, lastAt: Instant, id: String, icon: ImageVector, index: Int, of: Int, model: TopicsModel, modifier: Modifier,
    iconSays: String? = null, onOpen: () -> Unit, choices: List<Choice>,
) {
    val colors = MaterialTheme.colorScheme
    val going = id in model.going
    SegmentedListItem(
        onClick = onOpen,
        enabled = !going,
        shapes = ListItemDefaults.segmentedShapes(index, of),
        modifier = modifier.testTag("row-$id"),
        colors = ListItemDefaults.segmentedColors(containerColor = colors.surfaceContainer, disabledContainerColor = colors.surfaceContainer),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = { OrionTonalIcon(icon, Modifier.semantics { if (iconSays != null) contentDescription = iconSays }) },
        supportingContent = { Text(if (going) stringResource(R.string.topic_deleting) else dayOf(lastAt)) },
        trailingContent = { if (going) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp) else RowMenu(name, id, choices) },
    ) { MarkedText(found ?: listOf(Piece(name)), MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto), if (going) colors.onSurfaceVariant else colors.onSurface) }
}

@Composable
private fun RowMenu(name: String, id: String, choices: List<Choice>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }, Modifier.testTag("menu-$id")) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.topic_menu, name)) }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            choices.forEach { DropdownMenuItem(text = { Text(stringResource(it.label)) }, leadingIcon = { Icon(it.icon, null) }, onClick = { open = false; it.act() }) }
        }
    }
}

/** "Heute, 14:20", "Gestern", "Montag", "2. Dezember". */
@Composable
private fun dayOf(at: Instant): String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val today = LocalDate.now()
    return remember(at, today, configuration) {
        val then = at.atZone(ZoneId.systemDefault())
        DayWords(context, today, ClockFormat.formatter(context, configuration.locales[0])).sayPast(then.toLocalDate(), then.toLocalTime())
    }
}
