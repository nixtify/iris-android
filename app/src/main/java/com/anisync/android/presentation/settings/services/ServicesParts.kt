package com.anisync.android.presentation.settings.services

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineService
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

/** One switch per online lookup service, each naming its service (lyrics, translation). Used by the Services page and by setup. */
@Composable
fun OnlineLookupsItem() {
    OnlineServiceSwitch(OnlineService.LYRICS, Icons.Outlined.MusicNote, R.string.services_lookup_lyrics, R.string.services_lookup_lyrics_desc)
    OnlineServiceSwitch(OnlineService.TRANSLATION, Icons.Outlined.Translate, R.string.services_lookup_translation, R.string.services_lookup_translation_desc)
}

@Composable
private fun OnlineServiceSwitch(service: OnlineService, icon: ImageVector, title: Int, subtitle: Int) {
    val context = LocalContext.current
    var allowed by rememberSaveable { mutableStateOf(OnlineConsent.allowed(context, service)) }
    SwitchSettingsItem(
        icon = icon,
        title = stringResource(title),
        subtitle = stringResource(subtitle, service.host, service.passesTo.orEmpty()),
        checked = allowed,
        onCheckedChange = { allowed = it; OnlineConsent.set(context, service, it) },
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
