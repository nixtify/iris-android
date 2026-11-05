package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.iris.assistant.ChatCard
import app.iris.assistant.LessonMark
import com.anisync.android.R

/** One lesson, not a miniature timetable. Uses the same AniSync surfaces, typography and theme. */
@Composable
fun SingleLessonCard(card: ChatCard.Lesson, modifier: Modifier = Modifier) {
    val colors = when (card.mark) {
        LessonMark.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        LessonMark.TRIP, LessonMark.SPECIAL -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        LessonMark.EXAM -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = colors.first, contentColor = colors.second) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(card.label, style = MaterialTheme.typography.labelLarge)
            Text(card.subject, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(card.date, style = MaterialTheme.typography.titleMedium)
            Text("${card.start}–${card.end}", style = MaterialTheme.typography.headlineSmall)
            Text(when {
                card.mark == LessonMark.CANCELLED -> stringResource(R.string.school_cancelled)
                card.mark == LessonMark.TRIP -> stringResource(R.string.school_trip_no_room)
                card.room != null -> stringResource(R.string.school_room_number, card.room)
                else -> stringResource(R.string.school_room_unknown)
            }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            card.teacher?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
            card.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
