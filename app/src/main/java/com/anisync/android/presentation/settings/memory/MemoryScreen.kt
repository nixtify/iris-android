package com.anisync.android.presentation.settings.memory

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem

/** Memory: the short list of facts Iris keeps about you, and the optional on-device conversation log. */
@Composable
fun MemoryScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MemoryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    var newFact by rememberSaveable { mutableStateOf("") }

    SettingsScreenScaffold(
        title = stringResource(R.string.memory_title),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        SettingsSectionLabel(stringResource(R.string.memory_section_facts))
        SettingsGroup {
            if (state.facts.isEmpty()) {
                SettingsItem(
                    icon = Icons.Outlined.Psychology,
                    title = stringResource(R.string.memory_empty_title),
                    subtitle = stringResource(R.string.memory_empty_desc),
                    onClick = {},
                    enabled = false,
                )
            } else {
                state.facts.forEach { fact ->
                    com.anisync.android.presentation.settings.components.SwipeToDelete(onDelete = { viewModel.remove(fact) }) { SettingsItem(
                        icon = Icons.Outlined.Psychology,
                        title = fact,
                        onClick = {},
                        trailingContent = {
                            IconButton(onClick = { viewModel.remove(fact) }) {
                                Icon(Icons.Outlined.Delete, stringResource(R.string.memory_delete))
                            }
                        },
                    ) }
                }
            }
            SettingsBlock {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newFact, onValueChange = { newFact = it.take(140) }, singleLine = true,
                        label = { Text(stringResource(R.string.memory_add_label)) }, modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.add(newFact); newFact = "" }, enabled = newFact.isNotBlank()) {
                            Text(stringResource(R.string.memory_add))
                        }
                        if (state.facts.isNotEmpty()) OutlinedButton(onClick = viewModel::clearMemory) { Text(stringResource(R.string.memory_clear)) }
                    }
                    Text(stringResource(R.string.memory_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SettingsSectionLabel(stringResource(R.string.memory_section_log))
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Outlined.History,
                title = stringResource(R.string.memory_log_enable),
                subtitle = stringResource(R.string.memory_log_enable_desc),
                checked = state.logEnabled,
                onCheckedChange = viewModel::setLogEnabled,
            )
            if (state.logEnabled) {
                SettingsBlock {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.memory_log_count, state.logCount), style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).setType("text/markdown")
                                        .putExtra(Intent.EXTRA_TEXT, viewModel.exportMarkdown())
                                    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                },
                                enabled = state.logCount > 0,
                            ) { Text(stringResource(R.string.memory_log_export)) }
                            OutlinedButton(onClick = viewModel::clearLog, enabled = state.logCount > 0) { Text(stringResource(R.string.memory_log_clear)) }
                        }
                    }
                }
            }
        }
    }
}
