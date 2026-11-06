package com.anisync.android.presentation.settings.services

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.iris.skills.CalDavTasks
import app.iris.skills.TaskFailure
import app.iris.skills.TrackerService
import app.iris.skills.TaskResult
import app.iris.skills.UntisService
import app.iris.skills.WeatherService
import kotlinx.coroutines.launch
import org.stypox.dicio.iris.music.MusicPrefs
import org.stypox.dicio.iris.music.SongProvider
import org.stypox.dicio.iris.untis.UntisFailure
import org.stypox.dicio.iris.untis.UntisSchool
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ServicesUiState(
    val calendarRead: Boolean = false,
    val calendarWrite: Boolean = false,
    val micGranted: Boolean = false,
    val contactsGranted: Boolean = false,
    val callGranted: Boolean = false,
    val notificationAccess: Boolean = false,
    val weatherEnabled: Boolean = false,
    val weatherPlaces: List<String> = emptyList(),
    val weatherReceivedAt: Long? = null,
    val defaultCity: String = "",
    val songProvider: SongProvider = SongProvider.OFF,
    val auddTokenSet: Boolean = false,
    val auddTokenInvalid: Boolean = false,
    val trackerApp: String? = null,
    val trackerPermission: String? = null,
    val trackerPermitted: Boolean = false,
    val tasksConfigured: Boolean = false,
    val tasksOrgInstalled: Boolean = false,
    val tasksOrgPermitted: Boolean = false,
    val tasksSummary: String = "",
    val tasksBusy: Boolean = false,
    /** null = nothing yet; Ok(true) worked; otherwise the failure. */
    val tasksResult: TaskFailure? = null,
    val tasksOk: Boolean = false,
    val untisConfigured: Boolean = false,
    val untisSummary: String = "",
    val untisSchools: List<UntisSchool> = emptyList(),
    val untisBusy: Boolean = false,
    /** Result of the last test or save: null = nothing yet, [UntisResult.Ok] or the failure. */
    val untisResult: UntisResult? = null,
)

sealed interface UntisResult {
    data object Ok : UntisResult
    data object InvalidInput : UntisResult
    data class Failed(val failure: UntisFailure) : UntisResult
}

/** Backs Settings, Services: each service the assistant can use, with the permission it needs and its state. */
@HiltViewModel
class ServicesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val weather = WeatherService(context)
    private val untis = UntisService(context)
    private val tasks = CalDavTasks(context)
    private val tracker = TrackerService(context)
    // Not initialised with read(): read() looks at the previous state (search results, last test result), which does not
    // exist yet while this field is being created.
    private val _state = MutableStateFlow(ServicesUiState())
    val state: StateFlow<ServicesUiState> = _state

    init { _state.value = read() }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    private fun read(): ServicesUiState {
        val w = weather.status()
        return ServicesUiState(
            calendarRead = granted(Manifest.permission.READ_CALENDAR),
            calendarWrite = granted(Manifest.permission.WRITE_CALENDAR),
            micGranted = granted(Manifest.permission.RECORD_AUDIO),
            contactsGranted = granted(Manifest.permission.READ_CONTACTS),
            callGranted = granted(Manifest.permission.CALL_PHONE),
            notificationAccess = androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName),
            weatherEnabled = w.enabled,
            weatherPlaces = w.places,
            weatherReceivedAt = w.receivedAtMillis,
            defaultCity = weather.defaultCity(),
            songProvider = MusicPrefs.provider(context),
            auddTokenSet = MusicPrefs.auddToken(context) != null,
            trackerApp = tracker.appLabel(),
            trackerPermission = tracker.permission(),
            trackerPermitted = tracker.permitted,
            tasksConfigured = tasks.configured,
            tasksOrgInstalled = app.iris.skills.TasksOrg(context).installed,
            tasksOrgPermitted = app.iris.skills.TasksOrg(context).permitted,
            tasksSummary = if (tasks.configured) "${tasks.user} · ${tasks.url}" else "",
            tasksResult = _state.value.tasksResult,
            tasksOk = _state.value.tasksOk,
            untisConfigured = untis.configured,
            untisSummary = if (untis.configured) "${untis.user} · ${untis.school} · ${untis.server}" else "",
            untisSchools = _state.value.untisSchools,
            untisResult = _state.value.untisResult,
        )
    }

    /** Call when the screen comes back to the foreground: permissions change on system screens. */
    fun refresh() { _state.value = read() }

    fun saveTasks(url: String, user: String, password: String) {
        _state.value = _state.value.copy(tasksBusy = true, tasksResult = null, tasksOk = false)
        viewModelScope.launch {
            try { tasks.save(url, user, password) } catch (_: IllegalArgumentException) {
                _state.value = _state.value.copy(tasksBusy = false, tasksResult = TaskFailure.SETUP); return@launch
            }
            // Only kept after the server really answered as CalDAV and accepted the login.
            val r = tasks.check()
            if (r is TaskResult.Failed) tasks.clear()
            _state.value = read().copy(tasksBusy = false, tasksOk = r is TaskResult.Ok, tasksResult = (r as? TaskResult.Failed)?.failure)
        }
    }

    fun testTasks() {
        _state.value = _state.value.copy(tasksBusy = true, tasksResult = null, tasksOk = false)
        viewModelScope.launch {
            val r = tasks.check()
            _state.value = _state.value.copy(tasksBusy = false, tasksOk = r is TaskResult.Ok, tasksResult = (r as? TaskResult.Failed)?.failure)
        }
    }

    fun clearTasks() { tasks.clear(); _state.value = read().copy(tasksResult = null, tasksOk = false) }

    fun searchSchools(query: String) {
        if (query.isBlank()) return
        _state.value = _state.value.copy(untisBusy = true)
        viewModelScope.launch {
            val found = untis.searchSchools(query.trim())
            _state.value = _state.value.copy(untisSchools = found, untisBusy = false)
        }
    }

    fun saveUntis(server: String, school: String, user: String, password: String) {
        _state.value = _state.value.copy(untisBusy = true, untisResult = null)
        viewModelScope.launch {
            try {
                untis.save(server, school, user, password)
            } catch (_: IllegalArgumentException) {
                _state.value = _state.value.copy(untisBusy = false, untisResult = UntisResult.InvalidInput)
                return@launch
            }
            // Save only counts once a real login worked; otherwise the stored data is removed again.
            val failure = untis.check()
            if (failure != null) untis.clear()
            _state.value = read().copy(untisBusy = false, untisResult = failure?.let { UntisResult.Failed(it) } ?: UntisResult.Ok, untisSchools = emptyList())
        }
    }

    fun testUntis() {
        _state.value = _state.value.copy(untisBusy = true, untisResult = null)
        viewModelScope.launch {
            val failure = untis.check()
            _state.value = _state.value.copy(untisBusy = false, untisResult = failure?.let { UntisResult.Failed(it) } ?: UntisResult.Ok)
        }
    }

    fun clearUntis() { untis.clear(); _state.value = read().copy(untisResult = null, untisSchools = emptyList()) }

    fun setSongProvider(p: SongProvider) { MusicPrefs.setProvider(context, p); refresh() }

    fun saveAuddToken(token: String) {
        try { MusicPrefs.setAuddToken(context, token); refresh() }
        catch (_: IllegalArgumentException) { _state.value = _state.value.copy(auddTokenInvalid = true) }
    }

    fun clearAuddToken() { MusicPrefs.clearAuddToken(context); refresh() }

    fun setWeatherEnabled(on: Boolean) { weather.setEnabled(on); refresh() }
    fun setDefaultCity(city: String) { weather.setDefaultCity(city); refresh() }
}
