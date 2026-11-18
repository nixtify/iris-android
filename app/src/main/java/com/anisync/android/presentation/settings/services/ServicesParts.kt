package com.anisync.android.presentation.settings.services

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

/** Weather from Breezy Weather: the switch, what was received, and the default place. Used by the Services page and by setup. */
@Composable
fun WeatherSection(state: ServicesUiState, viewModel: ServicesViewModel) {
    var cityDialog by rememberSaveable { mutableStateOf(false) }
    var city by rememberSaveable(state.defaultCity) { mutableStateOf(state.defaultCity) }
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
}

/** The switch for online lookups (lyrics, translation, song links). Used by the Services page and by setup. */
@Composable
fun OnlineLookupsItem() {
    val context = LocalContext.current
    val online = context.getSharedPreferences("iris-online", android.content.Context.MODE_PRIVATE)
    var lookups by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(online.getBoolean("lookups", false)) }
    SwitchSettingsItem(
        icon = Icons.Outlined.Search,
        title = stringResource(R.string.services_online_lookups),
        subtitle = stringResource(R.string.services_online_lookups_desc),
        checked = lookups,
        onCheckedChange = { lookups = it; online.edit().putBoolean("lookups", it).apply() },
    )
}

/** The Services that setup offers: tasks, weather, school and song lookups, with the same rows as Settings, Services. */
@Composable
fun ServicesCompact(viewModel: ServicesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        TasksSection(state, viewModel)
        WeatherSection(state, viewModel)
        UntisSection(state, viewModel)
        SettingsSectionLabel(stringResource(R.string.services_section_songs))
        SettingsGroup { OnlineLookupsItem() }
    }
}
