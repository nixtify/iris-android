package com.anisync.android.presentation.home.cards

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.iris.assistant.ChatCard

/** An app that was opened: its own icon and name, so the answer shows what happened and not only says it. */
@Composable
fun OpenedAppCard(card: ChatCard.OpenedApp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val icon: Drawable? = remember(card.packageName) {
        card.packageName?.let { runCatching { context.packageManager.getApplicationIcon(it) }.getOrNull() }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(24.dp), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (icon != null) Image(icon.toBitmap(128, 128).asImageBitmap(), null, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
            else Icon(Icons.Outlined.Apps, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(card.label, style = MaterialTheme.typography.titleMedium)
                card.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
