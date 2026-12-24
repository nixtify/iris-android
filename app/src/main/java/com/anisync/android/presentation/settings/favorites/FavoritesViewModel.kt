package com.anisync.android.presentation.settings.favorites

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.iris.skills.FavoritesService
import app.iris.undo.Deleted
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

data class FavoritesUiState(
    val actions: List<UserAction> = emptyList(),
    val apps: List<Pair<String, String>> = emptyList(),
    val saveFailed: Boolean = false,
    /** What was deleted last, while it can still be taken back. */
    val deleted: Deleted<UserAction>? = null,
)

/** Backs Favorites: your own phrases that open an app or website. Data only; nothing here can run code. */
@HiltViewModel
class FavoritesViewModel @Inject constructor(
    @ApplicationContext context: Context,
) : ViewModel() {
    private val service = FavoritesService(context)
    private val _state = MutableStateFlow(FavoritesUiState(actions = service.all()))
    val state: StateFlow<FavoritesUiState> = _state

    init { viewModelScope.launch {
        val loaded = withContext(Dispatchers.IO) { service.launchableApps() }
        _state.value = _state.value.copy(apps = loaded)
    } }

    fun addApp(name: String, phrase: String, packageName: String, confirm: Boolean) =
        add(UserAction(UUID.randomUUID().toString(), name.trim(), listOf(phrase.trim()), UserActionType.OPEN_APP, packageName, confirm = confirm))

    fun addUrl(name: String, phrase: String, url: String, confirm: Boolean) =
        add(UserAction(UUID.randomUUID().toString(), name.trim(), listOf(phrase.trim()), UserActionType.OPEN_URL, url.trim(), confirm = confirm))

    private fun add(action: UserAction): Boolean {
        val ok = service.save(action)
        _state.value = _state.value.copy(actions = service.all(), saveFailed = !ok)
        return ok
    }

    fun remove(id: String) {
        val deleted = service.remove(id).takeIf { it.gone.isNotEmpty() }
        _state.value = _state.value.copy(actions = service.all(), deleted = deleted)
    }
    /** Brings back what was deleted last and answers how many favorites found no place any more. */
    fun undo(): Int = (_state.value.deleted?.let(service::putBack) ?: 0).also { _state.value = _state.value.copy(actions = service.all()) }
    fun undoIsOver() { _state.value = _state.value.copy(deleted = null) }
    fun clearError() { _state.value = _state.value.copy(saveFailed = false) }
}
