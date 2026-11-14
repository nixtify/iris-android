package com.anisync.android.presentation.settings.services

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.iris.skills.TaskFailure
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.IrisTextField

/** Tasks on your own CalDAV server: one row, connecting happens in a pop-up. */
@Composable
fun TasksSection(state: ServicesUiState, viewModel: ServicesViewModel) {
    var dialog by rememberSaveable { mutableStateOf(false) }
    var url by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    val status = when {
        state.tasksOk -> stringResource(R.string.untis_ok)
        state.tasksResult != null -> stringResource(
            when (state.tasksResult) {
                TaskFailure.LOGIN -> R.string.tasks_failed_login
                TaskFailure.NETWORK -> R.string.tasks_failed_network
                TaskFailure.SETUP -> R.string.untis_invalid
                else -> R.string.tasks_failed_other
            }
        )
        else -> null
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh() }
    SettingsSectionLabel(stringResource(R.string.services_section_tasks))
    SettingsGroup {
        val context = androidx.compose.ui.platform.LocalContext.current
        var useTasks by rememberSaveable { mutableStateOf(app.iris.skills.TasksChoice.enabled(context)) }
        com.anisync.android.presentation.settings.SwitchSettingsItem(
            icon = Icons.Outlined.Checklist,
            title = stringResource(R.string.tasks_org_use_title),
            subtitle = stringResource(R.string.tasks_org_use_desc),
            checked = useTasks,
            onCheckedChange = { useTasks = it; app.iris.skills.TasksChoice.set(context, it) },
        )
        var destination by rememberSaveable { mutableStateOf(app.iris.core.CoreChoice.destination(context)) }
        listOf("local" to R.string.reminder_dest_local, "tasks" to R.string.reminder_dest_tasks, "calendar" to R.string.reminder_dest_calendar, "both" to R.string.reminder_dest_both).forEach { (code, label) ->
            com.anisync.android.presentation.settings.RadioSettingsItem(
                title = stringResource(label), selected = destination == code,
                onClick = { destination = code; app.iris.core.CoreChoice.setDestination(context, code) },
            )
        }
        var useCore by rememberSaveable { mutableStateOf(app.iris.core.CoreChoice.enabled(context)) }
        com.anisync.android.presentation.settings.SwitchSettingsItem(
            icon = Icons.Outlined.Checklist,
            title = stringResource(R.string.core_use_title),
            subtitle = stringResource(R.string.core_use_desc),
            checked = useCore,
            onCheckedChange = { useCore = it; app.iris.core.CoreChoice.set(context, it) },
        )
    }
    SettingsGroup {
        SettingsItem(
            icon = Icons.Outlined.Checklist,
            title = stringResource(R.string.tasks_org_title),
            subtitle = stringResource(if (!state.tasksOrgInstalled) R.string.tasks_org_missing else if (state.tasksOrgPermitted) R.string.tasks_org_ready else R.string.tasks_org_permission_needed),
            onClick = { if (state.tasksOrgInstalled && !state.tasksOrgPermitted) permission.launch(app.iris.skills.TasksOrg.PERMISSION) },
        )
    }
    SettingsGroup {
        if (state.tasksConfigured) {
            SettingsItem(
                icon = Icons.Outlined.Checklist, title = stringResource(R.string.tasks_connected), subtitle = status ?: state.tasksSummary,
                onClick = viewModel::testTasks,
                trailingContent = {
                    IconButton(onClick = viewModel::testTasks, enabled = !state.tasksBusy) { Icon(Icons.Outlined.NetworkCheck, stringResource(R.string.untis_test)) }
                    IconButton(onClick = viewModel::clearTasks) { Icon(Icons.Outlined.Delete, stringResource(R.string.untis_remove)) }
                },
            )
        } else {
            SettingsItem(icon = Icons.Outlined.Checklist, title = stringResource(R.string.services_section_tasks), subtitle = status, onClick = { dialog = true })
        }
    }
    if (dialog) {
        IrisDialog(
            title = stringResource(R.string.services_section_tasks),
            confirmLabel = stringResource(R.string.untis_save),
            cancelLabel = stringResource(android.R.string.cancel),
            confirmEnabled = !state.tasksBusy && url.isNotBlank() && user.isNotBlank() && password.isNotBlank(),
            onConfirm = { viewModel.saveTasks(url, user, password); password = ""; dialog = false },
            onDismiss = { dialog = false },
        ) {
            IrisTextField(url, { url = it }, stringResource(R.string.tasks_url))
            IrisTextField(user, { user = it }, stringResource(R.string.untis_user))
            IrisTextField(password, { password = it }, stringResource(R.string.untis_password), secret = true)
        }
    }
}
