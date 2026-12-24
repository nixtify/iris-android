package app.iris.ui.persona

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.iris.agent.AgentSettings
import app.iris.agent.NoModel
import app.iris.log.IrisLog
import app.iris.persona.Address
import app.iris.persona.Persona
import app.iris.persona.PersonaChoice
import app.iris.persona.PersonaDial
import app.iris.persona.PersonaLoss
import app.iris.persona.PersonaSetting
import app.iris.persona.Personas
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

sealed interface PersonaPage {
    data object Loading : PersonaPage
    /** The core cannot be loaded on this device. */
    data object Unavailable : PersonaPage
}

/** What the page shows: the character that speaks and where everything stands. */
data class PersonaUiState(
    val personas: Personas,
    val persona: Persona,
    val setting: PersonaSetting,
    val lost: List<PersonaLoss>,
    /** What keeps a character from being heard; null when the model reads it. */
    val noModel: NoModel?,
    val provider: CloudProviderId,
) : PersonaPage {
    val address: Address get() = setting.address ?: persona.address
    fun step(dial: PersonaDial): Int = setting.dials[dial.id]?.step ?: dial.default
    /** The dials that do not stand on their default, in the character's order. */
    val turned: List<PersonaDial> get() = persona.dials.filter { step(it) != it.default }
    val addressChanged: Boolean get() = address != persona.address
}

sealed interface PersonaAction {
    data class Choose(val persona: Persona) : PersonaAction
    data class Turn(val dial: PersonaDial, val step: Int) : PersonaAction
    data class Speak(val address: Address) : PersonaAction
    data object Reset : PersonaAction
    /** Puts back what [Reset] took away. */
    data class Restore(val setting: PersonaSetting) : PersonaAction
    data object LossSeen : PersonaAction
    data object Refresh : PersonaAction
}

/** Backs the personality page and the page with the character's text. */
@HiltViewModel
class PersonaViewModel internal constructor(private val context: Context, private val load: () -> Personas) : ViewModel() {
    @Inject constructor(@ApplicationContext context: Context) : this(context, { Personas.load(Locale.getDefault().language) })

    private val _state = MutableStateFlow<PersonaPage>(PersonaPage.Loading)
    val state: StateFlow<PersonaPage> = _state

    init {
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) {
                try {
                    load().let { PersonaChoice.settle(context, it); read(it) }
                } catch (e: LinkageError) {
                    // a missing native library never takes the app down (CoreBridge); the page says so instead
                    IrisLog.w("Persona", "rust core unavailable: ${e.javaClass.simpleName}")
                    PersonaPage.Unavailable
                }
            }
        }
    }

    fun onAction(action: PersonaAction) {
        val now = _state.value as? PersonaUiState ?: return
        when (action) {
            is PersonaAction.Choose -> { PersonaChoice.choose(context, action.persona); PersonaChoice.settle(context, now.personas) }
            is PersonaAction.Turn -> keep(now) { it.copy(dials = it.dials + (action.dial.id to PersonaSetting.Position(action.step, action.dial.label))) }
            is PersonaAction.Speak -> keep(now) { it.copy(address = action.address) }
            PersonaAction.Reset -> keep(now) { PersonaSetting() }
            is PersonaAction.Restore -> keep(now) { action.setting }
            PersonaAction.LossSeen -> PersonaChoice.lossSeen(context)
            PersonaAction.Refresh -> {}
        }
        _state.value = read(now.personas)
    }

    private fun keep(now: PersonaUiState, change: (PersonaSetting) -> PersonaSetting) = PersonaChoice.set(context, now.persona, change(now.setting))

    private fun read(personas: Personas): PersonaUiState {
        val persona = PersonaChoice.speaker(context, personas)
        return PersonaUiState(personas, persona, PersonaChoice.setting(context, persona.id), PersonaChoice.lost(context), AgentSettings.noModel(context), IrisCloudPreferences.provider(context))
    }
}
