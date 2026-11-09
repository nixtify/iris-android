package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.anisync.android.R
import app.iris.assistant.ChatCard
import app.iris.assistant.LessonMark

/** The school day as a table: times on the left, a coloured block per lesson, a quiet gap row for breaks. */
@Composable
fun TimetableCard(card: ChatCard.Timetable, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            card.days.forEach { day ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(day.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    day.rows.forEach { row ->
                        when (row) {
                            is ChatCard.Timetable.Row.Pause -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(56.dp))
                                Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                                Text("  " + stringResource(R.string.school_break_minutes, row.minutes) + "  ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            }
                            is ChatCard.Timetable.Row.Lesson -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TimeColumn(row)
                                LessonBlock(row, Modifier.weight(1f))
                            }
                            // An event or exam with the lessons it replaced beside it, not below it.
                            is ChatCard.Timetable.Row.Parallel -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TimeColumn(row.main)
                                LessonBlock(row.main, Modifier.weight(1f).fillMaxHeight())
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    row.others.forEach { o -> LessonBlock(o, Modifier.fillMaxWidth(), compact = true) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeColumn(row: ChatCard.Timetable.Row.Lesson) {
    Column(Modifier.width(46.dp), horizontalAlignment = Alignment.End) {
        Text(row.start, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text(row.end, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One coloured block: exams and events each have their own colour, cancelled lessons are red and struck through. */
@Composable
private fun LessonBlock(row: ChatCard.Timetable.Row.Lesson, modifier: Modifier = Modifier, compact: Boolean = false) {
    val (container, onContainer) = when (row.state) {
        LessonMark.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        LessonMark.CHANGED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        LessonMark.SPECIAL, LessonMark.TRIP -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        LessonMark.EXAM -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        LessonMark.REGULAR -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier.heightIn(min = if (compact) 0.dp else (32 + row.durationMinutes.coerceIn(30, 285) * 0.8f).dp)
            .graphicsLayer { alpha = if (row.dim) 0.45f else 1f }.clip(RoundedCornerShape(14.dp)).background(container).padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (compact) Text("${row.start}–${row.end}", style = MaterialTheme.typography.labelSmall, color = onContainer.copy(alpha = 0.8f))
            Text(
                row.subject, style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = onContainer, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textDecoration = if (row.state == LessonMark.CANCELLED) TextDecoration.LineThrough else null,
            )
            row.info?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = onContainer.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        if (row.room != null) Text(row.room, style = MaterialTheme.typography.labelLarge, color = onContainer)
    }
}

/** Homework per subject: the subject as a coloured chip, the task, the due date; done tasks are ticked. */
@Composable
fun HomeworkCard(card: ChatCard.Homework, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            card.items.forEach { h ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(10.dp).padding(top = 0.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary).align(Alignment.Top).padding(top = 6.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(h.subject.ifBlank { "–" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                            if (h.done) Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Text(h.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textDecoration = if (h.done) TextDecoration.LineThrough else null)
                        h.due?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }
    }
}

/** Exams: the date big on the left, subject, name and room next to it. */
@Composable
fun ExamsCard(card: ChatCard.Exams, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            card.items.forEach { x ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.width(5.dp).fillMaxHeight().background(MaterialTheme.colorScheme.error, RoundedCornerShape(3.dp)))
                    Column {
                        Text(x.subject, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(listOfNotNull(x.date, x.time).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOfNotNull(x.name, x.room).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

/** The school's messages: unread ones carry a dot. */
@Composable
fun MessagesCard(card: ChatCard.Messages, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            card.items.forEach { m ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.padding(top = 7.dp).size(10.dp).clip(CircleShape).background(if (m.unread) MaterialTheme.colorScheme.primary else Color.Transparent))
                    Column(Modifier.weight(1f)) {
                        Text(m.subject, style = MaterialTheme.typography.titleMedium, fontWeight = if (m.unread) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(m.sender, m.date).joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        m.preview?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
    }
}

/** Which room: the room name big in the middle, the subject above it, the teacher and time below. Cancelled: "Ausfall" instead. */
@Composable
fun RoomCard(card: ChatCard.Room, modifier: Modifier = Modifier) {
    val cancelled = card.mark == LessonMark.CANCELLED
    val trip = card.mark == LessonMark.TRIP
    val exam = card.mark == LessonMark.EXAM
    val container = if (cancelled || exam) MaterialTheme.colorScheme.errorContainer else if (trip) MaterialTheme.colorScheme.secondaryContainer else if (card.mark == LessonMark.CHANGED) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
    val onContainer = if (cancelled || exam) MaterialTheme.colorScheme.onErrorContainer else if (trip) MaterialTheme.colorScheme.onSecondaryContainer else if (card.mark == LessonMark.CHANGED) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(color = container, contentColor = onContainer, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(card.label, style = MaterialTheme.typography.labelLarge, color = onContainer.copy(alpha = 0.8f))
            Text(card.subject, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (cancelled) stringResource(R.string.school_cancelled) else card.room ?: stringResource(if (trip) R.string.school_trip_no_room else R.string.school_room_unknown),
                style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Text(listOfNotNull(card.teacher, card.time).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
            card.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = onContainer.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}
