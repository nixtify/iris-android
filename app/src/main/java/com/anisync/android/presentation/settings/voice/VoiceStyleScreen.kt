package com.anisync.android.presentation.settings.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.marmalade.tts.data.Expressiveness
import app.marmalade.tts.data.SentencePause
import app.marmalade.tts.data.db.VoiceAlias
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import java.util.Locale

/** Voice and speech: the voice of the active profile, how fast it speaks, how expressive and how long it pauses. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceStyleScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VoiceSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active = state.active
    val sampleEn = stringResource(R.string.voice_sample_en)
    val sampleDe = stringResource(R.string.voice_sample_de)
    val sample = if (state.activeVoice?.languageCode?.startsWith("de", true) == true) sampleDe else sampleEn

    SettingsScreenScaffold(
        title = stringResource(R.string.voice_style_title),
        onBackClick = onBackClick,
        modifier = modifier,
        actions = {
            if (active != null) IconButton(onClick = { viewModel.preview(sample) }) {
                Icon(if (state.previewing) Icons.Filled.Stop else Icons.Filled.PlayArrow, stringResource(R.string.voice_preview))
            }
        },
    ) {
        if (state.voices.isEmpty()) {
            SettingsGroup {
                SettingsItem(
                    icon = Icons.Outlined.RecordVoiceOver,
                    title = stringResource(R.string.voice_none_title),
                    subtitle = stringResource(R.string.voice_none_desc2),
                    onClick = {},
                    enabled = false,
                )
            }
            return@SettingsScreenScaffold
        }

        SettingsSectionLabel(stringResource(R.string.voice_section_voices))
        SettingsGroup {
            state.voices.forEach { voice ->
                SettingsItem(
                    icon = Icons.Outlined.RecordVoiceOver,
                    title = voice.spokenName,
                    subtitle = Locale.forLanguageTag(voice.languageCode).getDisplayName(Locale.getDefault()),
                    onClick = { viewModel.selectVoice(voice) },
                    trailingContent = {
                        if (voice.id == active?.voiceId) Icon(Icons.Filled.CheckCircle, stringResource(R.string.voice_selected), tint = MaterialTheme.colorScheme.primary)
                    },
                )
            }
        }

        if (active != null) {
            SettingsSectionLabel(stringResource(R.string.voice_section_speech))
            SettingsGroup {
                SettingsBlock {
                    SliderRow(
                        label = stringResource(R.string.voice_speed),
                        valueText = String.format(Locale.US, "%.2f×", active.speed),
                        value = active.speed,
                        range = VoiceAlias.MIN_SPEED..VoiceAlias.MAX_SPEED,
                        steps = 29,
                        onChangeFinished = viewModel::setSpeed,
                    )
                }
                if (state.toneApplies) {
                    SettingsBlock {
                        SliderRow(
                            label = stringResource(R.string.voice_tone),
                            valueText = stringResource(
                                when {
                                    (active.expressiveness ?: Expressiveness.POCKET_DEFAULT) < 0.35f -> R.string.voice_tone_calm
                                    (active.expressiveness ?: Expressiveness.POCKET_DEFAULT) < 0.55f -> R.string.voice_tone_lively
                                    else -> R.string.voice_tone_excited
                                }
                            ),
                            value = active.expressiveness ?: Expressiveness.POCKET_DEFAULT,
                            range = Expressiveness.MIN..Expressiveness.MAX,
                            steps = 4,
                            onChangeFinished = viewModel::setTone,
                        )
                    }
                }
                SettingsBlock {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.voice_pause), style = MaterialTheme.typography.titleSmall)
                        val options = SentencePause.entries
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            options.forEachIndexed { i, option ->
                                SegmentedButton(
                                    selected = SentencePause.fromMs(active.sentencePauseMs) == option,
                                    onClick = { viewModel.setPause(option) },
                                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                                ) {
                                    Text(
                                        stringResource(
                                            when (option) {
                                                SentencePause.NATURAL -> R.string.voice_pause_natural
                                                SentencePause.SHORT -> R.string.voice_pause_short
                                                SentencePause.MEDIUM -> R.string.voice_pause_medium
                                                SentencePause.LONG -> R.string.voice_pause_long
                                            }
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.voice_style_note, active.name),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChangeFinished: (Float) -> Unit,
) {
    var drag by remember(value) { mutableFloatStateOf(value) }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = drag,
            onValueChange = { drag = it },
            onValueChangeFinished = { onChangeFinished(drag) },
            valueRange = range,
            steps = steps,
        )
    }
}
