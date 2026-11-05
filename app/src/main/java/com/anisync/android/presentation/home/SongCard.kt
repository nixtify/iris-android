package com.anisync.android.presentation.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.anisync.android.R
import org.stypox.dicio.iris.music.MusicDestination
import org.stypox.dicio.iris.music.RecognizedTrack

/**
 * The result of a song question, with what Audile shows: cover, title, artist, album and year, ISRC, one chip per music
 * service the provider (and song.link) gave a link for, and the lyrics when the provider sent them. The cover also fills
 * the background, blurred. On arrival the cover turns from a round shape (the listening blob) into its rounded square.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongCard(
    track: RecognizedTrack,
    source: String?,
    onOpen: (MusicDestination) -> Boolean,
    onLink: (String) -> Boolean,
    onLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var failed by remember { mutableStateOf(false) }
    val hiddenServices = androidx.compose.ui.platform.LocalContext.current.let { c -> remember { org.stypox.dicio.iris.music.MusicPrefs.hiddenServices(c) } }
    val morph = remember { Animatable(0f) }
    LaunchedEffect(Unit) { morph.animateTo(1f, spring(0.62f, Spring.StiffnessLow)) }
    val corner = (48f + (18f - 48f) * morph.value).coerceAtLeast(18f).dp
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.secondaryContainer)) {
        if (track.cover != null) AsyncImage(track.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().blur(40.dp))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.40f), Color.Black.copy(alpha = 0.70f)))))
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(
                    Modifier.size(104.dp)
                        .graphicsLayer { val s = 0.55f + 0.45f * morph.value; scaleX = s; scaleY = s; rotationZ = (1f - morph.value) * -60f }
                        .clip(RoundedCornerShape(corner)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (track.cover != null) AsyncImage(track.cover, stringResource(R.string.song_cover), contentScale = ContentScale.Crop, modifier = Modifier.size(104.dp))
                    else Box(Modifier.size(104.dp).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.MusicNote, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(track.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                    track.artist?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.9f)) }
                    listOfNotNull(track.album, track.year?.toString()).takeIf { it.isNotEmpty() }?.let {
                        Text(it.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
                    }
                    track.isrc?.let { Text("ISRC $it", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f)) }
                    source?.let { Text(stringResource(R.string.song_reported_by, it), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f)) }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val shown = track.links.filterKeys { it !in hiddenServices }
                if (track.links.isNotEmpty()) {
                    shown.forEach { (name, url) -> AssistChip(onClick = { failed = !onLink(url) }, label = { Text(name) }, colors = chipColors()) }
                } else {
                    MusicDestination.entries.forEach { d -> AssistChip(onClick = { failed = !onOpen(d) }, label = { Text(d.label) }, colors = chipColors()) }
                }
                if (track.lyrics != null) AssistChip(
                    onClick = onLyrics, label = { Text(stringResource(R.string.song_lyrics)) },
                    leadingIcon = { Icon(Icons.Outlined.Lyrics, null, Modifier.size(18.dp)) }, colors = chipColors(),
                )
            }
            if (failed) Text(stringResource(R.string.song_no_app), color = Color(0xFFFFB4AB), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun chipColors() = AssistChipDefaults.assistChipColors(containerColor = Color.White.copy(alpha = 0.16f), labelColor = Color.White, leadingIconContentColor = Color.White)
