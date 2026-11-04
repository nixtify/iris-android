package com.anisync.android.presentation.settings.services

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import app.iris.skills.WeatherService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ServicesUiState(
    val calendarRead: Boolean = false,
    val calendarWrite: Boolean = false,
    val micGranted: Boolean = false,
    val weatherEnabled: Boolean = false,
    val weatherPlaces: List<String> = emptyList(),
    val weatherReceivedAt: Long? = null,
    val defaultCity: String = "",
)

/** Backs Settings, Services: each service the assistant can use, with the permission it needs and its state. */
@HiltViewModel
class ServicesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val weather = WeatherService(context)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<ServicesUiState> = _state

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    private fun read(): ServicesUiState {
        val w = weather.status()
        return ServicesUiState(
            calendarRead = granted(Manifest.permission.READ_CALENDAR),
            calendarWrite = granted(Manifest.permission.WRITE_CALENDAR),
            micGranted = granted(Manifest.permission.RECORD_AUDIO),
            weatherEnabled = w.enabled,
            weatherPlaces = w.places,
            weatherReceivedAt = w.receivedAtMillis,
            defaultCity = weather.defaultCity(),
        )
    }

    /** Call when the screen comes back to the foreground: permissions change on system screens. */
    fun refresh() { _state.value = read() }

    fun setWeatherEnabled(on: Boolean) { weather.setEnabled(on); refresh() }
    fun setDefaultCity(city: String) { weather.setDefaultCity(city); refresh() }
}
