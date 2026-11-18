package com.anisync.android.presentation.onboarding

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.data.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import app.iris.voice.SpeechChoice
import app.iris.voice.SpeechService
import app.iris.voice.SpeechInput
import app.iris.voice.SttEvent
import app.iris.assistant.VoiceOutput
import app.marmalade.stt.speech.SpeechEngineManager
import app.marmalade.stt.install.ModelInstaller
import app.marmalade.stt.install.InstallState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The steps of first-run setup, in order. Every step but the first and last can be skipped. */
enum class SetupCheck { IDLE, RUNNING, SUCCESS, FAILED }

enum class OnboardingStep {
    WELCOME, LISTEN, SPEAK, PERMISSIONS, SERVICES, AI, DONE;

    val previous: OnboardingStep? get() = entries.getOrNull(ordinal - 1)
    val next: OnboardingStep? get() = entries.getOrNull(ordinal + 1)
}


data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val builtIn: Boolean = false,
    val recognizerId: String? = null,
    val engineId: String? = null,
    val recognizers: List<SpeechService> = emptyList(),
    val engines: List<SpeechService> = emptyList(),
    val listenCheck: SetupCheck = SetupCheck.IDLE,
    val speakCheck: SetupCheck = SetupCheck.IDLE,
    val sample: String = "",
    /** The chosen external speech recogniser / voice engine (null = the phone's default), and whether any exists on the phone. */
    val listenName: String = "",
    val listenAvailable: Boolean = false,
    val speakName: String = "",
    val speakAvailable: Boolean = false,
    val micGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
)

/**
 * First-run setup using the same persisted speech choices, model installer and real speech APIs as the assistant.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appSettings: AppSettings,
    private val manager: SpeechEngineManager,
    private val installer: ModelInstaller,
    private val input: SpeechInput,
    private val voice: VoiceOutput,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val step = MutableStateFlow(runCatching { OnboardingStep.valueOf(savedState.get<String>("step").orEmpty()) }.getOrDefault(OnboardingStep.WELCOME))
    private val perms = MutableStateFlow(false to false)
    private val tick = MutableStateFlow(0)

    private val checks = MutableStateFlow(Triple(SetupCheck.IDLE, SetupCheck.IDLE, ""))
    private var listenJob: Job? = null
    private var speakJob: Job? = null
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val installed = manager.activeEngine.flatMapLatest { installer.state(it.id) }

    val state: StateFlow<OnboardingUiState> = combine(step, perms, tick, installed, checks) { s, p, _, model, check ->
        val recognizers = SpeechChoice.recognizers(context)
        val engines = SpeechChoice.engines(context)
        val internal = SpeechChoice.useInternal(context)
        val selected = SpeechChoice.recognizer(context)
        val engine = SpeechChoice.engine(context)
        OnboardingUiState(
            step = s, builtIn = internal, recognizerId = selected, engineId = engine,
            recognizers = recognizers, engines = engines, listenCheck = check.first, speakCheck = check.second, sample = check.third,
            listenName = app.iris.voice.SpeechChoice.recognizerName(context),
            listenAvailable = recognizerAvailable(internal, model is InstallState.Installed, selected, recognizers.map { it.id }.toSet()),
            speakName = app.iris.voice.SpeechChoice.engineName(context),
            speakAvailable = if (engine == null) engines.isNotEmpty() else engines.any { it.id == engine },
            micGranted = p.first,
            notificationsGranted = p.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnboardingUiState())

    fun next() { stopChecks(); step.update { it.next ?: it }; savedState["step"] = step.value.name }
    fun chooseRecognizer(id: String?) { stopChecks(); SpeechChoice.setRecognizer(context, id); checks.update { it.copy(first = SetupCheck.IDLE, third = "") }; refresh() }
    fun chooseEngine(id: String?) { stopChecks(); SpeechChoice.setEngine(context, id); checks.update { it.copy(second = SetupCheck.IDLE) }; refresh() }
    fun testInput() {
        if (!state.value.listenAvailable || !state.value.micGranted) return
        listenJob?.cancel()
        listenJob = viewModelScope.launch {
            checks.update { it.copy(first = SetupCheck.RUNNING, third = "") }
            val result = runCatching { withTimeoutOrNull(15000) { input.listen().first { it is SttEvent.Final || it is SttEvent.Error || it is SttEvent.NoSpeech } } }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else null }
            checks.update { it.copy(first = if (result is SttEvent.Final && result.text.isNotBlank()) SetupCheck.SUCCESS else SetupCheck.FAILED,
                third = (result as? SttEvent.Final)?.text.orEmpty()) }
        }
    }
    fun testOutput(text: String) {
        speakJob?.cancel()
        speakJob = viewModelScope.launch {
            checks.update { it.copy(second = SetupCheck.RUNNING) }
            val ok = runCatching { withTimeoutOrNull(15000) { voice.speak(text) } }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else null } == true
            checks.update { it.copy(second = if (ok) SetupCheck.SUCCESS else SetupCheck.FAILED) }
        }
    }
    fun resetInputCheck() { stopChecks(); checks.update { it.copy(first = SetupCheck.IDLE, third = "") } }
    fun resetOutputCheck() { stopChecks(); checks.update { it.copy(second = SetupCheck.IDLE) } }
    fun stopChecks() {
        val active = checks.value
        listenJob?.cancel(); speakJob?.cancel()
        if (active.first == SetupCheck.RUNNING) input.stop()
        if (active.second == SetupCheck.RUNNING) voice.stop()
        checks.update { it.copy(first = if (it.first == SetupCheck.RUNNING) SetupCheck.IDLE else it.first,
            second = if (it.second == SetupCheck.RUNNING) SetupCheck.IDLE else it.second) }
    }
    override fun onCleared() { stopChecks(); super.onCleared() }
    fun back() { stopChecks(); step.update { it.previous ?: it }; savedState["step"] = step.value.name }
    fun refreshPermissions(mic: Boolean, notifications: Boolean) { perms.value = mic to notifications }
    /** Reads the chosen speech services again (after coming back from the page where they are chosen). */
    fun refresh() = tick.update { it + 1 }
    fun finish() { stopChecks(); appSettings.setOnboardingDone(true) }
}


/** Readiness belongs to the selected path, never to an unrelated installed provider. */
internal fun recognizerAvailable(builtIn: Boolean, modelInstalled: Boolean, selected: String?, services: Set<String>): Boolean =
    if (builtIn) modelInstalled else if (selected == null) services.isNotEmpty() else selected in services
