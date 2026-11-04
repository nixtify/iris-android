package com.anisync.android.presentation.settings.voice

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.marmalade.tts.install.InstallState
import app.marmalade.tts.install.QualityGrade
import app.marmalade.tts.install.SpeedTier
import com.anisync.android.R
import com.anisync.android.presentation.settings.speech.Meter
import com.anisync.android.presentation.settings.speech.languageName
import java.util.Locale

/**
 * One voice engine as a card in the same layout as the speech-model cards: name, SPEED and QUALITY meters (the same
 * Marmalade ratings) and the languages, with its download actions underneath.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TtsEngineCard(
    row: VoiceEngineRow,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = row.engine
    val s = row.install
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(e.displayName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (s is InstallState.Installed) Icon(Icons.Filled.CheckCircle, stringResource(R.string.speech_state_installed), tint = MaterialTheme.colorScheme.primary)
            }
            if (e.isRecommended) Text(stringResource(R.string.speech_recommended), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Spec(stringResource(app.marmalade.stt.R.string.engine_detail_speed)) {
                    Meter(fill = e.speedTier.meterFill, segments = 4)
                    Caption(speedWord(e.speedTier))
                }
                Spec(stringResource(app.marmalade.stt.R.string.engine_detail_quality)) {
                    Meter(fill = e.quality.meterFill, segments = 4)
                    Caption(qualityWord(e.quality))
                }
                Spec(stringResource(app.marmalade.stt.R.string.engine_detail_languages)) {
                    Text(
                        e.languageCodes.map { languageName(it) }.distinct().joinToString(", "),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text(size(e.downloadSizeBytes)) })
            }
            Text(e.licenseNotice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (s is InstallState.Downloading) {
                LinearProgressIndicator(
                    progress = { if (s.totalBytes > 0) s.bytesFetched.toFloat() / s.totalBytes else 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("${size(s.bytesFetched)} / ${size(s.totalBytes)}", style = MaterialTheme.typography.labelMedium)
            }
            if (s is InstallState.Extracting) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (s is InstallState.Failed) Text(s.reason, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    row.downloading -> OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.speech_cancel)) }
                    s is InstallState.Installed -> OutlinedButton(onClick = onRemove) { Text(stringResource(R.string.speech_remove)) }
                    else -> {
                        Button(onClick = onDownload) {
                            Text(stringResource(if (s is InstallState.Failed && s.partialDownloadBytes > 0) R.string.speech_resume else R.string.speech_download) + " · " + size(e.downloadSizeBytes))
                        }
                        if (s is InstallState.Failed && s.partialDownloadBytes > 0) OutlinedButton(onClick = onDiscard) { Text(stringResource(R.string.speech_discard)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Spec(label: String, value: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label.uppercase(Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        value()
    }
}

@Composable
private fun Caption(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun speedWord(t: SpeedTier) = stringResource(
    when (t) {
        SpeedTier.FASTEST -> R.string.voice_speed_fastest
        SpeedTier.FAST -> R.string.voice_speed_fast
        SpeedTier.MODERATE -> R.string.voice_speed_moderate
        SpeedTier.HEAVY -> R.string.voice_speed_heavy
    }
)

@Composable
private fun qualityWord(q: QualityGrade) = stringResource(
    when (q) {
        QualityGrade.EXCELLENT -> R.string.voice_quality_excellent
        QualityGrade.GOOD -> R.string.voice_quality_good
        QualityGrade.BASIC -> R.string.voice_quality_basic
        else -> R.string.voice_quality_experimental
    }
)

private fun size(bytes: Long): String =
    if (bytes >= 1_000_000_000L) String.format(Locale.US, "%.1f GB", bytes / 1e9) else "${(bytes / 1_000_000L).coerceAtLeast(1)} MB"
