package app.iris.ui.integrations

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.iris.integrations.Kept
import app.iris.integrations.KnownApp
import app.iris.integrations.Listed
import app.iris.integrations.McpLink
import app.iris.integrations.Use
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class IntegrationsUiState(
    /** Null until they were read. */
    val servers: List<Listed>? = null,
    /** The servers that are being asked right now. */
    val checking: Set<String> = emptySet(),
    /** Actions that are on but find no room in a request, by server. */
    val noRoom: Map<String, Set<String>> = emptyMap(),
    /** What came of the last [IntegrationsAction.Add] or [IntegrationsAction.Edit]; null while nothing was sent off. */
    val kept: Kept? = null,
) {
    /** The one that was set up as [app], or else what the user added by hand where the app is on [port]. */
    fun known(app: KnownApp, port: Int): Listed? = servers?.run { firstOrNull { it.integration.app == app.id } ?: firstOrNull { it.integration.url == app.address(port) } }
    /** It was set up, or added by hand where it usually is, and has answered. */
    fun connected(app: KnownApp): Boolean = servers.orEmpty().any { (it.integration.app == app.id || it.integration.url == app.address(app.port)) && it.integration.tools.isNotEmpty() }
    fun server(id: String): Listed? = servers?.firstOrNull { it.integration.id == id }
}

sealed interface IntegrationsAction {
    /** Adds a server with the typed token, and asks it for its actions. */
    data class Add(val name: String, val address: String, val app: KnownApp? = null) : IntegrationsAction
    data class Edit(val id: String, val name: String, val address: String, val app: KnownApp? = null) : IntegrationsAction
    /** The form was closed, or something in it was changed: what was said about it no longer counts. */
    data object FormTouched : IntegrationsAction
    data class Check(val id: String) : IntegrationsAction
    data class Switch(val id: String, val on: Boolean) : IntegrationsAction
    data class Decide(val id: String, val use: Use, val names: Set<String>) : IntegrationsAction
    data class Remove(val id: String) : IntegrationsAction
}

/** Backs the integrations page, the page of one integration, and the guided setup of an app. */
class IntegrationsViewModel(private val link: McpLink) : ViewModel() {
    private val book = link.book
    private val checking = MutableStateFlow<Set<String>>(emptySet())
    private val kept = MutableStateFlow<Kept?>(null)

    val state: StateFlow<IntegrationsUiState> =
        combine(book.all, checking, link.noRoom, kept, ::IntegrationsUiState).stateIn(viewModelScope, SharingStarted.Eagerly, IntegrationsUiState())

    /** The token being typed. It lives here and not in the page, so that Android does not write it into what it saves about the page. The page empties it when it is done. */
    var token by mutableStateOf("")

    init { work { book.load() } }

    fun onAction(action: IntegrationsAction) {
        when (action) {
            is IntegrationsAction.Add -> keep { book.add(action.name, action.address, it, action.app) }
            is IntegrationsAction.Edit -> keep { book.edit(action.id, action.name, action.address, it, action.app) }
            IntegrationsAction.FormTouched -> kept.value = null
            is IntegrationsAction.Check -> check(action.id)
            is IntegrationsAction.Switch -> work { book.switch(action.id, action.on); link.offer() }
            is IntegrationsAction.Decide -> work { book.use(action.id, action.use, action.names); link.offer() }
            is IntegrationsAction.Remove -> work { book.remove(action.id); link.offer() }
        }
    }

    private fun keep(how: (token: String) -> Kept) {
        val typed = token
        viewModelScope.launch {
            val answer = withContext(Dispatchers.IO) { how(typed).also { if (it is Kept.Done) link.offer() } }
            // the check first: whoever waits for it must not take an older result for the new one
            if (answer is Kept.Done) check(answer.id, anew = true)
            kept.value = answer
        }
    }

    /** The latest check of each server. Only the main thread touches it. */
    private val rounds = mutableMapOf<String, Int>()

    /** One check at a time is enough, unless the server was entered [anew]: then the running one asks with what no longer counts. */
    private fun check(id: String, anew: Boolean = false) {
        if (id in checking.value && !anew) return
        val round = (rounds[id] ?: 0) + 1
        rounds[id] = round
        checking.update { it + id }
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { link.check(id) } } finally { if (rounds[id] == round) checking.update { it - id } }
        }
    }

    private fun work(step: () -> Unit) { viewModelScope.launch { withContext(Dispatchers.IO) { step() } } }
}
