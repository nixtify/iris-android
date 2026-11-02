package org.stypox.dicio.iris.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.marmalade.stt.install.ModelInstaller
import app.marmalade.stt.speech.SpeechEngineManager
import app.marmalade.tts.data.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import org.stypox.dicio.di.*
import org.stypox.dicio.eval.*
import org.stypox.dicio.iris.IrisAssistant

@HiltViewModel
class IrisViewModel @Inject constructor(
    val context: SkillContextInternal,
    val evaluator: SkillEvaluator,
    val input: SttInputDeviceWrapper,
    val speech: SpeechOutputDeviceWrapper,
    val iris: IrisAssistant,
    val engines: SpeechEngineManager,
    val installer: ModelInstaller,
    val tts: SettingsRepository,
    val sttSetup: app.marmalade.stt.data.OnboardingSettings,
) : ViewModel() {
    val ttsReady = tts.onboarded.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
}
