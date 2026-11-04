package com.anisync.android.presentation.settings.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.School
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
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import org.stypox.dicio.iris.untis.UntisFailure

/** Settings block for the school timetable (WebUntis): sign in with your own account, test it, remove it. */
@Composable
fun UntisSection(state: ServicesUiState, viewModel: ServicesViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var server by rememberSaveable { mutableStateOf("") }
    var school by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    SettingsSectionLabel(stringResource(R.string.services_section_school))
    SettingsGroup {
        if (state.untisConfigured) {
            SettingsItem(
                icon = Icons.Outlined.School,
                title = stringResource(R.string.untis_signed_in),
                subtitle = state.untisSummary,
                onClick = {},
                enabled = false,
            )
            SettingsBlock {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    UntisResultText(state)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = viewModel::testUntis, enabled = !state.untisBusy) { Text(stringResource(R.string.untis_test)) }
                        OutlinedButton(onClick = viewModel::clearUntis) { Text(stringResource(R.string.untis_remove)) }
                    }
                }
            }
        } else {
            SettingsBlock {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.untis_intro), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        label = { Text(stringResource(R.string.untis_search)) }, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(onClick = { viewModel.searchSchools(query) }, enabled = query.isNotBlank() && !state.untisBusy) {
                        Text(stringResource(R.string.untis_search_button))
                    }
                    state.untisSchools.take(8).forEach { s ->
                        SettingsItem(
                            title = s.displayName,
                            subtitle = s.address,
                            onClick = { server = s.server; school = s.loginName },
                        )
                    }
                    OutlinedTextField(value = server, onValueChange = { server = it }, singleLine = true, label = { Text(stringResource(R.string.untis_server)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = school, onValueChange = { school = it }, singleLine = true, label = { Text(stringResource(R.string.untis_school)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = user, onValueChange = { user = it }, singleLine = true, label = { Text(stringResource(R.string.untis_user)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = password, onValueChange = { password = it }, singleLine = true,
                        label = { Text(stringResource(R.string.untis_password)) },
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.untisBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    UntisResultText(state)
                    Button(
                        onClick = { viewModel.saveUntis(server, school, user, password); password = "" },
                        enabled = !state.untisBusy && server.isNotBlank() && school.isNotBlank() && user.isNotBlank() && password.isNotBlank(),
                    ) { Text(stringResource(R.string.untis_save)) }
                    Text(stringResource(R.string.untis_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun UntisResultText(state: ServicesUiState) {
    val r = state.untisResult ?: return
    when (r) {
        UntisResult.Ok -> Text(stringResource(R.string.untis_ok), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        UntisResult.InvalidInput -> Text(stringResource(R.string.untis_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        is UntisResult.Failed -> Text(
            stringResource(
                when (r.failure) {
                    UntisFailure.LOGIN -> R.string.untis_failed_login
                    UntisFailure.NETWORK -> R.string.untis_failed_network
                    UntisFailure.BLOCKED -> R.string.untis_failed_blocked
                    else -> R.string.untis_failed_other
                }
            ),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
        )
    }
}
