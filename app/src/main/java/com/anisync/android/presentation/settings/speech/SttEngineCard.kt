package com.anisync.android.presentation.settings.speech

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.marmalade.stt.R as Stt
import app.marmalade.stt.install.InstallState
import com.anisync.android.R
import java.util.Locale

/**
 * One speech model, laid out like Marmalade STT's engine card (name and description, then SPEED, QUALITY and
 * LANGUAGES side by side so models compare straight down the list) with Iris's theme. The model in use is outlined.
 * Everything about a model happens on its card: download, pause, use, remove.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SttEngineCard(
    row: SttEngineRow,
    ratingLanguage: String,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onUse: () -> Unit,
    onRemove: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = row.engine
    val s = row.install
    val inUse = row.selected && s is InstallState.Installed
    Surface(
        color = if (inUse) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge,
        border = if (inUse) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(e.displayName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (inUse) Icon(Icons.Filled.CheckCircle, stringResource(R.string.speech_selected), tint = MaterialTheme.colorScheme.primary)
            }
            if (row.recommended) {
                Text(stringResource(Stt.string.engine_badge_recommended), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Text(stringResource(e.description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            EngineSpecBlock(engine = e, speedTier = row.speedTier, language = ratingLanguage)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text(size(e.sizeBytes)) })
                AssistChip(onClick = {}, label = { Text(e.licenseId) })
            }

            if (s is InstallState.Downloading) {
                LinearProgressIndicator(
                    progress = { if (s.totalBytes > 0) s.bytesDone.toFloat() / s.totalBytes else 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("${size(s.bytesDone)} / ${size(s.totalBytes)}", style = MaterialTheme.typography.labelMedium)
            }
            if (s is InstallState.Failed) Text(s.reason, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (s is InstallState.Corrupt) Text(stringResource(R.string.speech_state_corrupt), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    row.downloading -> OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.speech_cancel)) }
                    s is InstallState.Installed -> {
                        if (!row.selected) Button(onClick = onUse) { Text(stringResource(R.string.speech_use)) }
                        OutlinedButton(onClick = onRemove) { Text(stringResource(R.string.speech_remove)) }
                    }
                    else -> {
                        Button(onClick = onDownload) {
                            Text(stringResource(if (s is InstallState.Paused) R.string.speech_resume else R.string.speech_download) + " · " + size(e.sizeBytes))
                        }
                        if (s is InstallState.Paused || (s is InstallState.Failed && s.bytesOnDisk > 0)) {
                            OutlinedButton(onClick = onDiscard) { Text(stringResource(R.string.speech_discard)) }
                        }
                    }
                }
            }
        }
    }
}

private fun size(bytes: Long): String =
    if (bytes >= 1_000_000_000L) String.format(Locale.US, "%.1f GB", bytes / 1e9) else "${(bytes / 1_000_000L).coerceAtLeast(1)} MB"
