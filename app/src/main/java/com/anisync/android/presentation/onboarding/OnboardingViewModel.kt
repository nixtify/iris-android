package com.anisync.android.presentation.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.iris.assistant.VoiceOutput
import app.iris.voice.SpeechChoice
import app.iris.voice.SpeechInput
import app.iris.voice.SpeechService
import app.iris.voice.SttEvent
import com.anisync.android.data.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class SetupCheck { IDLE, RUNNING, SUCCESS, FAILED }

/** The pages of setup, in order. None of them has to be filled in to go on. */
enum class OnboardingStep {
    WELCOME, AI, SPEECH, RING, DONE;

    val previous: OnboardingStep? get() = entries.getOrNull(ordinal - 1)
    val next: OnboardingStep? get() = entries.getOrNull(ordinal + 1)
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    /** Setup was done before and is only looked through again. */
    val again: Boolean = false,
    /** The chosen speech recogniser and voice engine; null: the phone's default. */
    val recognizerId: String? = null,
    val engineId: String? = null,
    val recognizers: List<SpeechService> = emptyList(),
    val engines: List<SpeechService> = emptyList(),
    val listenCheck: SetupCheck = SetupCheck.IDLE,
    val speakCheck: SetupCheck = SetupCheck.IDLE,
    /** What the recogniser understood in the test. */
    val sample: String = "",
    val listenAvailable: Boolean = false,
    val speakAvailable: Boolean = false,
)

/**
 * Setup, with the same stored choices and the same speech services as the assistant. What is chosen on a page holds at once, so an end of
 * the app loses nothing; the page itself is kept as well.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appSettings: AppSettings,
    private val input: SpeechInput,
    private val voice: VoiceOutput,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val again = appSettings.onboardingDone.value

    // the saved state survives a rotation and Android ending the app; the stored page also the user closing it
    private val step = MutableStateFlow(page(savedState[PAGE]) ?: page(appSettings.setupPage).takeUnless { again } ?: OnboardingStep.WELCOME)
    private val tick = MutableStateFlow(0)
    private val checks = MutableStateFlow(Triple(SetupCheck.IDLE, SetupCheck.IDLE, ""))
    private var listenJob: Job? = null
    private var speakJob: Job? = null

    val state: StateFlow<OnboardingUiState> = combine(step, tick, checks) { s, _, check -> read(s, check) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), read(step.value, checks.value))

    private fun read(step: OnboardingStep, check: Triple<SetupCheck, SetupCheck, String>): OnboardingUiState {
        val recognizers = SpeechChoice.recognizers(context)
        val engines = SpeechChoice.engines(context)
        val recognizer = SpeechChoice.recognizer(context)
        val engine = SpeechChoice.engine(context)
        return OnboardingUiState(
            step = step, again = again, recognizerId = recognizer, engineId = engine, recognizers = recognizers, engines = engines,
            listenCheck = check.first, speakCheck = check.second, sample = check.third,
            listenAvailable = recognizerAvailable(recognizer, recognizers.map { it.id }.toSet()),
            speakAvailable = recognizerAvailable(engine, engines.map { it.id }.toSet()),
        )
    }

    private fun page(name: String?): OnboardingStep? = OnboardingStep.entries.firstOrNull { it.name == name }

    fun next() = go(step.value.next)
    fun back() = go(step.value.previous)

    fun go(to: OnboardingStep?) {
        stopChecks()
        step.value = to ?: return
        savedState[PAGE] = to.name
        if (!again) appSettings.setupPage = to.name
    }

    fun chooseRecognizer(id: String?) {
        stopChecks(); SpeechChoice.setRecognizer(context, id)
        checks.update { it.copy(first = SetupCheck.IDLE, third = "") }; refresh()
    }

    fun chooseEngine(id: String?) {
        stopChecks(); SpeechChoice.setEngine(context, id)
        resetOutputCheck(); refresh()
    }

    fun testInput() {
        if (!state.value.listenAvailable || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        stopChecks()
        listenJob = viewModelScope.launch {
            checks.update { it.copy(first = SetupCheck.RUNNING, third = "") }
            val heard = attempt { input.listen().first { it is SttEvent.Final || it is SttEvent.Error || it is SttEvent.NoSpeech } } as? SttEvent.Final
            checks.update { it.copy(first = if (heard?.text.isNullOrBlank()) SetupCheck.FAILED else SetupCheck.SUCCESS, third = heard?.text.orEmpty()) }
        }
    }

    fun testOutput(text: String) {
        stopChecks()
        speakJob = viewModelScope.launch {
            checks.update { it.copy(second = SetupCheck.RUNNING) }
            val spoken = attempt { voice.speak(text) } == true
            checks.update { it.copy(second = if (spoken) SetupCheck.SUCCESS else SetupCheck.FAILED) }
        }
    }

    /** Null when it took too long or the speech service failed. */
    private suspend fun <T : Any> attempt(work: suspend () -> T): T? =
        try { withTimeoutOrNull(15_000) { work() } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }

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

    /** Reads the speech services again, after coming back from another app or from the settings. */
    fun refresh() = tick.update { it + 1 }

    fun finish() { stopChecks(); appSettings.setOnboardingDone(true) }

    private companion object { const val PAGE = "step" }
}

/** Readiness belongs to the selected path, never to an unrelated installed provider. */
internal fun recognizerAvailable(selected: String?, services: Set<String>): Boolean =
    if (selected == null) services.isNotEmpty() else selected in services
