package com.anisync.android.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.BuildConfig
import com.anisync.android.R

/** A tonal Material block; theme tokens keep the hub in the same palette as the rest of Iris. */
@Composable
internal fun SettingsIdentityCard(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth().padding(bottom = 16.dp), shape = RoundedCornerShape(30.dp), color = c.surfaceContainerLow) {
        Row(Modifier.background(Brush.linearGradient(listOf(c.primaryContainer.copy(alpha = .7f), c.surfaceContainerLow, c.tertiaryContainer.copy(alpha = .35f)))).padding(22.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = c.primaryContainer) {
                Icon(Icons.Outlined.AutoAwesome, null, Modifier.padding(16.dp).size(26.dp), tint = c.onPrimaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (BuildConfig.APPLICATION_ID.endsWith(".v2beta")) Surface(shape = MaterialTheme.shapes.small, color = c.primary) {
                    Text(stringResource(R.string.settings_beta_badge), Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, color = c.onPrimary)
                }
                Text(stringResource(R.string.settings_personal_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.settings_personal_desc), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
        }
    }
}
