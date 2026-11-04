package com.anisync.android.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.anisync.android.R
import org.stypox.dicio.iris.music.MusicDestination
import org.stypox.dicio.iris.music.RecognizedTrack

/**
 * Result of a song question: the cover the provider reported (if any), title, artist and which provider said so.
 * The chips open that music app's search for the track; they do not claim anything is playing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongCard(
    track: RecognizedTrack,
    source: String?,
    onOpen: (MusicDestination) -> Boolean,
    modifier: Modifier = Modifier,
) {
    var failed by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)).also { },
                    contentAlignment = Alignment.Center,
                ) {
                    if (track.cover != null) {
                        AsyncImage(model = track.cover, contentDescription = stringResource(R.string.song_cover), contentScale = ContentScale.Crop, modifier = Modifier.size(84.dp))
                    } else {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(84.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.MusicNote, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium)
                    track.artist?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    source?.let { Text(stringResource(R.string.song_reported_by, it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            Text(stringResource(R.string.song_search_in), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MusicDestination.entries.forEach { d ->
                    AssistChip(onClick = { failed = !onOpen(d) }, label = { Text(d.label) })
                }
            }
            if (failed) Text(stringResource(R.string.song_no_app), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}
