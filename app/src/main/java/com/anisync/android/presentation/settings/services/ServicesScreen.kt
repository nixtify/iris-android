package com.anisync.android.presentation.settings.services

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import java.text.DateFormat
import java.util.Date

/**
 * Services: what the assistant can do with other apps and data, and the permission each one needs, on one page.
 * Nothing is requested before you tap Allow here (or in setup).
 */
@Composable
fun ServicesScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ServicesViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { viewModel.refresh() }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh() }
    val openAppSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
    var cityDialog by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var city by rememberSaveable(state.defaultCity) { mutableStateOf(state.defaultCity) }

    SettingsScreenScaffold(
        title = stringResource(R.string.services_title),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        // Reminders: where they are kept. Iris keeps them itself unless a task list or the calendar is chosen.
        SettingsSectionLabel(stringResource(R.string.skills_section_reminders))
        SettingsGroup {
            var destination by rememberSaveable { mutableStateOf(app.iris.core.CoreChoice.destination(context)) }
            listOf("local" to R.string.reminder_dest_local, "tasks" to R.string.reminder_dest_tasks, "calendar" to R.string.reminder_dest_calendar, "both" to R.string.reminder_dest_both).forEach { (code, label) ->
                com.anisync.android.presentation.settings.RadioSettingsItem(
                    title = stringResource(label), selected = destination == code,
                    onClick = { destination = code; app.iris.core.CoreChoice.setDestination(context, code) },
                )
            }
        }

        TasksSection(state, viewModel)

        SettingsSectionLabel(stringResource(R.string.services_section_calendar))
        SettingsGroup {
            PermissionItem(
                icon = Icons.Outlined.CalendarMonth,
                title = stringResource(R.string.services_calendar_read),
                subtitle = stringResource(R.string.services_calendar_read_desc),
                granted = state.calendarRead,
                onAllow = { calendarLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR)) },
                onSettings = openAppSettings,
            )
            PermissionItem(
                icon = Icons.Outlined.CalendarMonth,
                title = stringResource(R.string.services_calendar_write),
                subtitle = stringResource(R.string.services_calendar_write_desc),
                granted = state.calendarWrite,
                onAllow = { calendarLauncher.launch(arrayOf(Manifest.permission.WRITE_CALENDAR)) },
                onSettings = openAppSettings,
            )
        }

        SettingsSectionLabel(stringResource(R.string.services_section_weather))
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Outlined.Cloud,
                title = stringResource(R.string.services_weather_enable),
                subtitle = stringResource(R.string.services_weather_enable_desc),
                checked = state.weatherEnabled,
                onCheckedChange = viewModel::setWeatherEnabled,
            )
            SettingsItem(
                icon = Icons.Outlined.LocationCity,
                title = stringResource(R.string.services_weather_status),
                subtitle = when {
                    !state.weatherEnabled -> stringResource(R.string.services_weather_off)
                    state.weatherPlaces.isEmpty() -> stringResource(R.string.services_weather_none)
                    else -> stringResource(
                        R.string.services_weather_received,
                        state.weatherPlaces.joinToString(", "),
                        state.weatherReceivedAt?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it)) } ?: "?",
                    )
                },
                onClick = {},
                enabled = false,
            )
            SettingsItem(
                icon = Icons.Outlined.Place,
                title = stringResource(R.string.services_weather_city),
                subtitle = state.defaultCity.ifBlank { null },
                onClick = { cityDialog = true },
            )
        }
        if (cityDialog) {
            com.anisync.android.presentation.settings.components.IrisDialog(
                title = stringResource(R.string.services_weather_city),
                confirmLabel = stringResource(R.string.services_weather_city_save), cancelLabel = stringResource(android.R.string.cancel),
                confirmEnabled = city.trim() != state.defaultCity,
                onConfirm = { viewModel.setDefaultCity(city); cityDialog = false },
                onDismiss = { cityDialog = false },
            ) { com.anisync.android.presentation.settings.components.IrisTextField(city, { city = it }, stringResource(R.string.services_weather_city)) }
        }

        SettingsSectionLabel(stringResource(R.string.services_section_contacts))
        SettingsGroup {
            PermissionItem(
                icon = Icons.Outlined.Contacts,
                title = stringResource(R.string.services_contacts),
                subtitle = "",
                granted = state.contactsGranted,
                onAllow = { micLauncher.launch(Manifest.permission.READ_CONTACTS) },
                onSettings = openAppSettings,
            )
            PermissionItem(
                icon = Icons.Outlined.Contacts,
                title = stringResource(R.string.services_call_direct),
                subtitle = stringResource(R.string.services_call_direct_desc),
                granted = state.callGranted,
                onAllow = { micLauncher.launch(Manifest.permission.CALL_PHONE) },
                onSettings = openAppSettings,
            )
        }

        UntisSection(state, viewModel)

        SettingsSectionLabel(stringResource(R.string.services_section_tracker))
        SettingsGroup {
            val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh() }
            SettingsItem(
                icon = Icons.Outlined.Movie,
                title = state.trackerApp ?: stringResource(R.string.tracker_none),
                subtitle = stringResource(if (state.trackerApp == null) R.string.tracker_none_desc else if (state.trackerPermitted) R.string.tracker_ready else R.string.tracker_needs_permission),
                onClick = { state.trackerPermission?.let { if (!state.trackerPermitted) permLauncher.launch(it) } },
                trailingContent = {
                    if (state.trackerApp != null && state.trackerPermitted) Icon(Icons.Filled.CheckCircle, stringResource(R.string.onb_perm_granted), tint = MaterialTheme.colorScheme.primary)
                    else if (state.trackerApp != null) Button(onClick = { state.trackerPermission?.let { permLauncher.launch(it) } }) { Text(stringResource(R.string.onb_perm_allow)) }
                },
            )
            if (state.trackerApp != null) {
                // Changing the anime list is a separate, default-off permission: Iris asks for yes in the chat before every change.
                val trackerService = androidx.compose.runtime.remember { app.iris.skills.TrackerService(context) }
                var writeOn by rememberSaveable { mutableStateOf(trackerService.writeEnabled) }
                val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh() }
                SwitchSettingsItem(
                    icon = Icons.Outlined.Movie,
                    title = stringResource(R.string.tracker_write),
                    subtitle = stringResource(R.string.tracker_write_desc),
                    checked = writeOn,
                    onCheckedChange = { on -> writeOn = on; trackerService.writeEnabled = on; if (on && !trackerService.writePermitted) trackerService.writePermission()?.let { writeLauncher.launch(it) } },
                )
            }
            val coverPrefs = context.getSharedPreferences(app.iris.skills.TrackerCoverPolicy.PREFERENCES, android.content.Context.MODE_PRIVATE)
            var remoteCovers by rememberSaveable { mutableStateOf(coverPrefs.getBoolean(app.iris.skills.TrackerCoverPolicy.REMOTE_COVERS, false)) }
            SwitchSettingsItem(
                icon = Icons.Outlined.Movie,
                title = stringResource(R.string.tracker_remote_covers),
                subtitle = stringResource(R.string.tracker_remote_covers_desc),
                checked = remoteCovers,
                onCheckedChange = { remoteCovers = it; coverPrefs.edit().putBoolean(app.iris.skills.TrackerCoverPolicy.REMOTE_COVERS, it).apply() },
            )
        }

        SettingsSectionLabel(stringResource(R.string.services_section_clock))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.Alarm,
                title = stringResource(R.string.services_clock_title),
                subtitle = stringResource(R.string.services_clock_desc),
                onClick = {},
                enabled = false,
            )
        }

        SettingsSectionLabel(stringResource(R.string.services_section_search))
        SettingsGroup {
            val prefs = context.getSharedPreferences("iris-search", android.content.Context.MODE_PRIVATE)
            var engine by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(prefs.getString("engine", null)) }
            var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            SettingsItem(
                icon = Icons.Outlined.Search,
                title = stringResource(R.string.services_search_engine),
                subtitle = org.stypox.dicio.iris.actions.SearchProvider.find(engine)?.label ?: stringResource(R.string.services_search_default),
                onClick = { open = true },
            )
            val online = context.getSharedPreferences("iris-online", android.content.Context.MODE_PRIVATE)
            var lookups by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(online.getBoolean("lookups", false)) }
            SwitchSettingsItem(
                icon = Icons.Outlined.Search,
                title = stringResource(R.string.services_online_lookups),
                subtitle = stringResource(R.string.services_online_lookups_desc),
                checked = lookups,
                onCheckedChange = { lookups = it; online.edit().putBoolean("lookups", it).apply() },
            )
            if (open) {
                @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { open = false }) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                        SettingsItem(
                            title = stringResource(R.string.services_search_default),
                            onClick = { prefs.edit().remove("engine").apply(); engine = null; open = false },
                            trailingContent = { if (engine == null) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
                        )
                        org.stypox.dicio.iris.actions.SearchProvider.entries.forEach { p ->
                            SettingsItem(
                                title = p.label,
                                onClick = { prefs.edit().putString("engine", p.name).apply(); engine = p.name; open = false },
                                trailingContent = { if (engine == p.name) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
                            )
                        }
                    }
                }
            }
        }

        // Reading notifications (and what is playing) needs Android's notification access.
        SettingsSectionLabel(stringResource(R.string.services_section_notifications))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.Notifications,
                title = stringResource(R.string.services_notifications_title),
                subtitle = stringResource(if (state.notificationAccess) R.string.services_notifications_on else R.string.services_notifications_desc),
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
                trailingContent = {
                    if (state.notificationAccess) Icon(Icons.Filled.CheckCircle, stringResource(R.string.onb_perm_granted), tint = MaterialTheme.colorScheme.primary)
                },
            )
        }
    }
}

@Composable
private fun PermissionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onAllow: () -> Unit,
    onSettings: () -> Unit,
) {
    SettingsItem(
        icon = icon,
        title = title,
        subtitle = subtitle.ifBlank { null },
        onClick = if (granted) onSettings else onAllow,
        trailingContent = {
            if (granted) Icon(Icons.Filled.CheckCircle, stringResource(R.string.onb_perm_granted), tint = MaterialTheme.colorScheme.primary)
            else Button(onClick = onAllow) { Text(stringResource(R.string.onb_perm_allow)) }
        },
    )
}
