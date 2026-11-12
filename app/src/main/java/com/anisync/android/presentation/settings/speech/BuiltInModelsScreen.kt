package com.anisync.android.presentation.settings.speech

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsScreenScaffold

/** The speech models: download, choose, remove. Its own page so the recognition settings stay short. */
@Composable
fun BuiltInModelsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SpeechRecognitionViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreenScaffold(title = stringResource(R.string.speech_section_models), onBackClick = onBackClick, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.engines.forEach { row ->
                SttEngineCard(
                    row = row,
                    ratingLanguage = state.ratingLanguage,
                    onDownload = { viewModel.download(row.engine.id) },
                    onCancel = { viewModel.cancelDownload(row.engine.id) },
                    onUse = { viewModel.select(row.engine.id) },
                    onRemove = { viewModel.remove(row.engine.id) },
                    onDiscard = { viewModel.discard(row.engine.id) },
                )
            }
        }
    }
}
