package com.anisync.android.presentation.onboarding

import android.content.Context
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The steps of first-run setup, in order. Every step but the first and last can be skipped. */
enum class OnboardingStep {
    WELCOME, LISTEN, SPEAK, PERMISSIONS, AI, DONE;

    val previous: OnboardingStep? get() = entries.getOrNull(ordinal - 1)?.takeIf { it != WELCOME }
    val next: OnboardingStep? get() = entries.getOrNull(ordinal + 1)
}


data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    /** The chosen external speech recogniser / voice engine (null = the phone's default), and whether any exists on the phone. */
    val listenName: String = "",
    val listenAvailable: Boolean = false,
    val speakName: String = "",
    val speakAvailable: Boolean = false,
    val micGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
)

/**
 * First-run setup. Iris has no speech engine of its own: it uses a recogniser and a voice engine installed on the phone. This only shows what is
 * chosen and offers to open the pages where it is changed.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appSettings: AppSettings,
) : ViewModel() {

    private val step = MutableStateFlow(OnboardingStep.WELCOME)
    private val perms = MutableStateFlow(false to false)
    private val tick = MutableStateFlow(0)

    val state: StateFlow<OnboardingUiState> = combine(step, perms, tick) { s, p, _ ->
        OnboardingUiState(
            step = s,
            listenName = app.iris.voice.SpeechChoice.recognizerName(context),
            listenAvailable = app.iris.voice.SpeechChoice.recognizers(context).isNotEmpty(),
            speakName = app.iris.voice.SpeechChoice.engineName(context),
            speakAvailable = app.iris.voice.SpeechChoice.engines(context).isNotEmpty(),
            micGranted = p.first,
            notificationsGranted = p.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnboardingUiState())

    fun next() = step.update { it.next ?: it }
    fun back() = step.update { it.previous ?: it }
    fun refreshPermissions(mic: Boolean, notifications: Boolean) { perms.value = mic to notifications }
    /** Reads the chosen speech services again (after coming back from the page where they are chosen). */
    fun refresh() = tick.update { it + 1 }
    fun finish() = appSettings.setOnboardingDone(true)
}
