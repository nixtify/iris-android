package com.anisync.android.presentation.settings.memory

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.undo.UndoBar
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem
import com.anisync.android.presentation.settings.components.IrisTextField
import com.anisync.android.presentation.settings.components.SwipeToDelete
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.Remembered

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
    var factDialog by rememberSaveable { mutableStateOf(false) }
    var askHistory by rememberSaveable { mutableStateOf(false) }
    /** Why the last text was not taken. */
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }

    val bar = remember { SnackbarHostState() }
    UndoBar(state.undo, bar, viewModel::undo, viewModel::undoIsOver)

    SettingsScreenScaffold(
        title = stringResource(R.string.memory_title),
        onBackClick = onBackClick,
        modifier = modifier,
        bar = bar,
    ) {
        SettingsSectionLabel(stringResource(R.string.memory_section_facts))
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Outlined.Psychology,
                title = stringResource(R.string.memory_use_title),
                subtitle = stringResource(R.string.memory_use_desc),
                checked = state.useMemory,
                onCheckedChange = viewModel::setUseMemory,
            )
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
                    SwipeToDelete(fact, onDelete = { viewModel.remove(fact) }) {
                        SettingsItem(
                            icon = Icons.Outlined.Psychology, title = fact, onClick = {},
                            trailingContent = { IconButton(onClick = { viewModel.remove(fact) }) { Icon(Icons.Outlined.Delete, stringResource(R.string.memory_delete_entry, fact)) } },
                        )
                    }
                }
            }
            SettingsItem(
                icon = Icons.Outlined.Add,
                title = stringResource(R.string.memory_add),
                onClick = { problem = null; factDialog = true },
            )
            if (state.facts.isNotEmpty()) SettingsItem(
                icon = Icons.Outlined.Delete,
                title = stringResource(R.string.memory_clear),
                onClick = viewModel::clearMemory,
            )
        }
        if (factDialog) {
            com.anisync.android.presentation.settings.components.IrisDialog(
                title = stringResource(R.string.memory_add),
                confirmLabel = stringResource(R.string.memory_add), cancelLabel = stringResource(android.R.string.cancel),
                confirmEnabled = newFact.isNotBlank(),
                onConfirm = {
                    problem = when (viewModel.add(newFact)) {
                        is Remembered.Kept -> null
                        Remembered.Full -> R.string.memory_page_full
                        Remembered.TooLong, Remembered.Refused -> R.string.memory_page_refused
                    }
                    if (problem == null) { newFact = ""; factDialog = false }
                },
                // in a full memory the text waits while the user makes room
                onDismiss = { if (state.facts.size < MemoryDoc.MAX_BULLETS) newFact = ""; factDialog = false },
            ) {
                IrisTextField(newFact, { newFact = it.take(MemoryDoc.MAX_BULLET); problem = null }, stringResource(R.string.memory_add_label), isError = problem != null)
                problem?.let {
                    Text(stringResource(it, MemoryDoc.MAX_BULLETS), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        SettingsSectionLabel(stringResource(R.string.memory_section_history))
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Outlined.Forum,
                title = stringResource(R.string.memory_history_save),
                subtitle = stringResource(
                    when {
                        state.historySaved -> R.string.memory_history_desc
                        state.logEnabled -> R.string.memory_history_off_log
                        else -> R.string.memory_history_off
                    },
                ),
                checked = state.historySaved,
                onCheckedChange = viewModel::setHistorySaved,
            )
            SettingsItem(
                icon = Icons.Outlined.Delete,
                title = stringResource(R.string.memory_history_delete),
                subtitle = state.historyDeleted?.let { stringResource(if (it) R.string.memory_history_deleted else R.string.memory_history_delete_failed) },
                onClick = { askHistory = true },
            )
        }
        if (askHistory) {
            com.anisync.android.presentation.settings.components.IrisDialog(
                title = stringResource(R.string.memory_history_delete_title),
                confirmLabel = stringResource(R.string.memory_history_delete), cancelLabel = stringResource(android.R.string.cancel),
                confirmEnabled = true,
                onConfirm = { askHistory = false; viewModel.deleteHistory() },
                onDismiss = { askHistory = false },
            ) { Text(stringResource(R.string.memory_history_delete_message)) }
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
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
