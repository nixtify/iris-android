package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.assistant.ChatCard
import app.iris.local.EntryKind
import app.iris.local.LocalFormat
import app.iris.local.LocalStore
import com.anisync.android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The icon that stands for a kind of entry, the same on the card and in the list of entries. */
fun entryIcon(kind: EntryKind): ImageVector = when (kind) {
    EntryKind.REMINDER -> Icons.Outlined.NotificationsActive
    EntryKind.TIMER -> Icons.Outlined.Timer
    EntryKind.NOTE -> Icons.AutoMirrored.Outlined.StickyNote2
    EntryKind.LIST_ITEM -> Icons.Outlined.Checklist
}

/**
 * Iris' own entries in the conversation: what was just saved, or what was asked for. A timer counts down live.
 * A tap anywhere opens the list of entries on the matching tab.
 */
@Composable
fun LocalItemsCard(card: ChatCard.LocalItems, onManage: () -> Unit) {
    val kind = remember(card.kind) { runCatching { EntryKind.valueOf(card.kind) }.getOrDefault(EntryKind.REMINDER) }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).clickable(role = Role.Button, onClickLabel = stringResource(R.string.local_manage), onClick = onManage),
    ) {
        Column(Modifier.padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(36.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(entryIcon(kind), null, Modifier.size(20.dp)) }
                }
                Text(card.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            card.items.forEach { item ->
                if (item.dueAt != null) TimerRow(item, named = !item.title.equals(card.title, true))
                else Column(Modifier.padding(end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (item.done && kind == EntryKind.LIST_ITEM) TextDecoration.LineThrough else null,
                        color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    if (item.detail.isNotBlank()) Text(item.detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (card.more > 0) Text(stringResource(R.string.local_more, card.more), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A timer on the card: live, with its controls, while it exists; afterwards one honest word about how it ended. */
@Composable
private fun TimerRow(item: ChatCard.LocalItems.Item, named: Boolean) {
    val due = item.dueAt ?: return
    val timer by rememberTimer(item.id)
    val entry = timer.entry
    if (entry != null) { TimerPanel(entry, showTitle = named, modifier = Modifier.padding(end = 4.dp)); return }
    Text(
        // Gone before its time: stopped. Gone after it: it ran out.
        if (!timer.loaded) LocalFormat.clock(((due - System.currentTimeMillis()).coerceAtLeast(0) + 999) / 1000)
        else stringResource(if (System.currentTimeMillis() < due) R.string.local_timer_stopped else R.string.local_timer_ended),
        style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
