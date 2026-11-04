package com.anisync.android.presentation.settings.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.iris.skills.TaskFailure
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel

/**
 * Tasks on your own CalDAV server (the one Tasks.org syncs with). With it set up, "add a task ..." is saved on the
 * server and Iris says so only after the server confirmed; without it, Iris can only hand the text to the task app.
 */
@Composable
fun TasksSection(state: ServicesUiState, viewModel: ServicesViewModel) {
    var url by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    SettingsSectionLabel(stringResource(R.string.services_section_tasks))
    SettingsGroup {
        if (state.tasksConfigured) {
            SettingsItem(icon = Icons.Outlined.Checklist, title = stringResource(R.string.tasks_connected), subtitle = state.tasksSummary, onClick = {}, enabled = false)
            SettingsBlock {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TasksResult(state)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = viewModel::testTasks, enabled = !state.tasksBusy) { Text(stringResource(R.string.untis_test)) }
                        OutlinedButton(onClick = viewModel::clearTasks) { Text(stringResource(R.string.untis_remove)) }
                    }
                }
            }
        } else {
            SettingsBlock {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.tasks_intro), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(url, { url = it }, singleLine = true, label = { Text(stringResource(R.string.tasks_url)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(user, { user = it }, singleLine = true, label = { Text(stringResource(R.string.untis_user)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        password, { password = it }, singleLine = true, label = { Text(stringResource(R.string.untis_password)) },
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.tasksBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    TasksResult(state)
                    Button(
                        onClick = { viewModel.saveTasks(url, user, password); password = "" },
                        enabled = !state.tasksBusy && url.isNotBlank() && user.isNotBlank() && password.isNotBlank(),
                    ) { Text(stringResource(R.string.untis_save)) }
                }
            }
        }
    }
}

@Composable
private fun TasksResult(state: ServicesUiState) {
    if (state.tasksOk) Text(stringResource(R.string.untis_ok), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
    state.tasksResult?.let { f ->
        Text(
            stringResource(
                when (f) {
                    TaskFailure.LOGIN -> R.string.tasks_failed_login
                    TaskFailure.NETWORK -> R.string.tasks_failed_network
                    TaskFailure.SETUP -> R.string.untis_invalid
                    else -> R.string.tasks_failed_other
                }
            ),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
        )
    }
}
