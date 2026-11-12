@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.home.cards

import com.anisync.android.presentation.components.orion.orionReveal
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import com.anisync.android.presentation.components.orion.OrionAccent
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

/** The school day as a table inside the school card: times on the left, a block per lesson, a quiet gap row for breaks. */
@Composable
fun TimetableCard(card: ChatCard.Timetable, modifier: Modifier = Modifier) {
    OrionCard(stringResource(R.string.card_title_timetable), Icons.Outlined.School, OrionAccent.Teal, MaterialShapes.Cookie9Sided, modifier) {
        card.days.forEach { day ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(day.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                day.rows.forEach { row ->
                    when (row) {
                        is ChatCard.Timetable.Row.Pause -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(56.dp))
                            Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            Text("  " + stringResource(R.string.school_break_minutes, row.minutes) + "  ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        }
                        is ChatCard.Timetable.Row.Lesson -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).orionReveal(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TimeColumn(row)
                            LessonBlock(row, Modifier.weight(1f))
                        }
                        // An event or exam with the lessons it replaced beside it, not below it.
                        is ChatCard.Timetable.Row.Parallel -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).orionReveal(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

@Composable
private fun TimeColumn(row: ChatCard.Timetable.Row.Lesson) {
    Column(Modifier.width(56.dp), horizontalAlignment = Alignment.End) {
        Text(row.start, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp))
        Text(row.end, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp))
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
        LessonMark.REGULAR -> MaterialTheme.colorScheme.surface.copy(alpha = .72f) to MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier.heightIn(min = if (compact) 0.dp else 44.dp)
            .graphicsLayer { alpha = if (row.dim) 0.45f else 1f }.clip(RoundedCornerShape(14.dp)).background(container).padding(horizontal = 10.dp, vertical = if (compact) 4.dp else 6.dp),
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
        if (row.room != null) Text(row.room, style = MaterialTheme.typography.labelLarge, color = onContainer, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 72.dp).padding(start = 8.dp))
    }
}

/** Homework per subject: the subject as a tonal chip, the task, the due date; done tasks are ticked. */
@Composable
fun HomeworkCard(card: ChatCard.Homework, modifier: Modifier = Modifier) {
    OrionCard(stringResource(R.string.card_title_homework), Icons.Outlined.Assignment, OrionAccent.Orange, MaterialShapes.Sunny, modifier) {
        card.items.forEachIndexed { i, h ->
            CardTile(index = i) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            h.subject.ifBlank { "–" }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                        if (h.done) Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Box(Modifier.weight(1f))
                        h.due?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                    }
                    Text(h.text, style = MaterialTheme.typography.bodyMedium, textDecoration = if (h.done) TextDecoration.LineThrough else null)
                }
            }
        }
    }
}

/** Exams: the date on a coloured block on the left, subject, name and room next to it. */
@Composable
fun ExamsCard(card: ChatCard.Exams, modifier: Modifier = Modifier) {
    OrionCard(stringResource(R.string.card_title_exams), Icons.Outlined.Quiz, OrionAccent.Pink, MaterialShapes.Gem, modifier) {
        card.items.forEachIndexed { i, x ->
            CardTile(index = i) {
                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.errorContainer), contentAlignment = Alignment.Center) {
                        Text((x.date ?: "").ifBlank { "–" }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(4.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(x.subject, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        x.time?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        listOfNotNull(x.name, x.room).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

/** The school's messages: unread ones carry a dot and a bold subject. */
@Composable
fun MessagesCard(card: ChatCard.Messages, modifier: Modifier = Modifier) {
    OrionCard(stringResource(R.string.card_title_messages), Icons.Outlined.Mail, OrionAccent.Indigo, MaterialShapes.Flower, modifier) {
        card.items.forEachIndexed { i, m ->
            CardTile(index = i) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape).background(if (m.unread) MaterialTheme.colorScheme.primary else Color.Transparent))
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

/** The accent and the shape of a lesson's state: regular cyan, changed orange, cancelled and exams red, trips teal. */
internal fun markLook(mark: LessonMark): Pair<Color, androidx.graphics.shapes.RoundedPolygon> = when (mark) {
    LessonMark.CANCELLED -> OrionAccent.Pink to MaterialShapes.Pentagon
    LessonMark.EXAM -> OrionAccent.Purple to MaterialShapes.Gem
    LessonMark.CHANGED -> OrionAccent.Orange to MaterialShapes.Sunny
    LessonMark.TRIP, LessonMark.SPECIAL -> OrionAccent.Teal to MaterialShapes.Flower
    LessonMark.REGULAR -> OrionAccent.Cyan to MaterialShapes.Cookie9Sided
}

/** Which room: the room name big in the middle of a tinted hero, the subject above it, the teacher and time below. Cancelled: "Ausfall" instead. */
@Composable
fun RoomCard(card: ChatCard.Room, modifier: Modifier = Modifier) {
    val cancelled = card.mark == LessonMark.CANCELLED
    val trip = card.mark == LessonMark.TRIP
    val (accent, shape) = markLook(card.mark)
    CardHero(accent, shape, modifier) { fg ->
        Text(card.label, style = MaterialTheme.typography.labelLarge, color = fg.copy(alpha = 0.8f))
        Text(card.subject, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            if (cancelled) stringResource(R.string.school_cancelled) else card.room ?: stringResource(if (trip) R.string.school_trip_no_room else R.string.school_room_unknown),
            style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = fg,
            maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 32.sp),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(listOfNotNull(card.teacher, card.time).joinToString(" · "), style = MaterialTheme.typography.titleMedium, color = fg)
        card.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}
