package com.anisync.android.presentation.settings.services

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.IrisTextField
import org.stypox.dicio.iris.untis.UntisFailure

/** School timetable (WebUntis): one row; signing in happens in a pop-up. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UntisSection(state: ServicesUiState, viewModel: ServicesViewModel) {
    var dialog by rememberSaveable { mutableStateOf(false) }
    var schoolMenu by rememberSaveable { mutableStateOf(false) }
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
                subtitle = untisStatus(state) ?: state.untisSummary,
                onClick = viewModel::testUntis,
                trailingContent = {
                    Row { IconButton(onClick = viewModel::testUntis, enabled = !state.untisBusy) { Icon(Icons.Outlined.NetworkCheck, stringResource(R.string.untis_test)) }
                    IconButton(onClick = viewModel::clearUntis) { Icon(Icons.Outlined.Delete, stringResource(R.string.untis_remove)) } }
                },
            )
        } else {
            SettingsItem(icon = Icons.Outlined.School, title = stringResource(R.string.services_section_school), subtitle = untisStatus(state), onClick = { dialog = true })
        }
    }
    if (dialog) {
        IrisDialog(
            title = stringResource(R.string.services_section_school),
            confirmLabel = stringResource(R.string.untis_save),
            cancelLabel = stringResource(android.R.string.cancel),
            confirmEnabled = !state.untisBusy && server.isNotBlank() && school.isNotBlank() && user.isNotBlank() && password.isNotBlank(),
            onConfirm = { viewModel.saveUntis(server, school, user, password); password = ""; dialog = false },
            onDismiss = { dialog = false },
        ) {
            val searchOpen = schoolMenu && state.untisSchools.isNotEmpty()
            ExposedDropdownMenuBox(expanded = searchOpen, onExpandedChange = { schoolMenu = it }) {
                IrisTextField(
                    query,
                    {
                        query = it
                        schoolMenu = it.length >= 3
                        if (it.length >= 3) viewModel.searchSchools(it) else viewModel.cancelSchoolSearch()
                    },
                    stringResource(R.string.untis_search),
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
                )
                // Bounded and scrollable, so the list never covers the fields below it when the keyboard is up.
                ExposedDropdownMenu(expanded = searchOpen, onDismissRequest = { schoolMenu = false }, modifier = Modifier.heightIn(max = 240.dp)) {
                    state.untisSchools.take(8).forEach { s ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(s.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    // Untis does not always return an address; then only the server shows, never a made-up place.
                                    Text(
                                        s.address.ifBlank { s.server },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                            onClick = { server = s.server; school = s.loginName; query = s.displayName; schoolMenu = false; viewModel.cancelSchoolSearch() },
                        )
                    }
                }
            }
            // The slot always takes its height, so the loading bar never moves the fields below it.
            val searching = state.untisSearching || state.untisBusy
            val busyText = stringResource(R.string.untis_busy)
            Box(Modifier.fillMaxWidth().height(4.dp).semantics { if (searching) contentDescription = busyText }) {
                if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (query.length >= 3 && !state.untisSearching && state.untisSchools.isEmpty()) {
                Text(stringResource(R.string.untis_no_results), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Server and school are identifiers, not credentials: they advertise no autofill type, so a password manager leaves them alone.
            IrisTextField(server, { server = it }, stringResource(R.string.untis_server))
            IrisTextField(school, { school = it }, stringResource(R.string.untis_school))
            IrisTextField(user, { user = it }, stringResource(R.string.untis_user), autofillType = androidx.compose.ui.autofill.ContentType.Username)
            IrisTextField(password, { password = it }, stringResource(R.string.untis_password), secret = true)
        }
    }
}

@Composable
private fun untisStatus(state: ServicesUiState): String? {
    val r = state.untisResult ?: return null
    return when (r) {
        UntisResult.Ok -> stringResource(R.string.untis_ok)
        UntisResult.InvalidInput -> stringResource(R.string.untis_invalid)
        is UntisResult.Failed -> stringResource(
            when (r.failure) {
                UntisFailure.LOGIN -> R.string.untis_failed_login
                UntisFailure.NETWORK -> R.string.untis_failed_network
                UntisFailure.BLOCKED -> R.string.untis_failed_blocked
                else -> R.string.untis_failed_other
            }
        )
    }
}
