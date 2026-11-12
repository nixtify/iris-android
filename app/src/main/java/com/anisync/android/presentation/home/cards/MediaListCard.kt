package com.anisync.android.presentation.home.cards

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.iris.skills.TrackerCoverPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.assistant.ChatCard
import coil3.compose.AsyncImage
import com.anisync.android.R

/**
 * A compact list of shows with their covers: title (English where there is one), episode and time. Tapping a row opens
 * that show in the tracker app that supplied it. Shows at most a handful; the rest is a count.
 */
@Composable
fun MediaListCard(card: ChatCard.MediaList, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences(TrackerCoverPolicy.PREFERENCES, android.content.Context.MODE_PRIVATE) }
    var remoteCovers by remember(preferences) { mutableStateOf(preferences.getBoolean(TrackerCoverPolicy.REMOTE_COVERS, false)) }
    DisposableEffect(preferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == TrackerCoverPolicy.REMOTE_COVERS || key == null) remoteCovers = prefs.getBoolean(TrackerCoverPolicy.REMOTE_COVERS, false)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        remoteCovers = preferences.getBoolean(TrackerCoverPolicy.REMOTE_COVERS, false)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(24.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(card.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            card.items.forEach { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = item.url != null) {
                            item.url?.let { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                        val cover = TrackerCoverPolicy.model(item.cover, remoteCovers)
                        if (cover != null) AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.size(width = 44.dp, height = 62.dp))
                        else Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(width = 44.dp, height = 62.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Movie, null, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (card.more > 0) Text(
                stringResource(R.string.card_more, card.more),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}
