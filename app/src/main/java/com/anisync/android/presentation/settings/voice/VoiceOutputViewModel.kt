package com.anisync.android.presentation.settings.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.marmalade.tts.audio.SpeechPlayer
import app.marmalade.tts.data.SettingsRepository
import app.marmalade.tts.data.db.VoiceMeta
import app.marmalade.tts.data.db.VoiceMetaDao
import app.marmalade.tts.install.EngineCatalog
import app.marmalade.tts.install.EngineDescriptor
import app.marmalade.tts.install.EngineInstaller
import app.marmalade.tts.install.InstallState
import com.anisync.android.data.VoiceDownloads
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VoiceEngineRow(
    val engine: EngineDescriptor,
    val install: InstallState,
    val downloading: Boolean,
)

data class VoiceOutputUiState(
    val engines: List<VoiceEngineRow> = emptyList(),
    /** Voices of installed engines, in English and German, grouped as the user reads them. */
    val voices: List<VoiceMeta> = emptyList(),
    val selectedVoiceId: String? = null,
    val previewingVoiceId: String? = null,
)

/**
 * Backs the Voice output screen: the single place to install voice engines, pick the voice Iris speaks
 * with and hear it. Engines, voices and playback are Marmalade TTS's ([app.marmalade.tts]).
 */
@HiltViewModel
class VoiceOutputViewModel @Inject constructor(
    private val installer: EngineInstaller,
    private val downloads: VoiceDownloads,
    private val settings: SettingsRepository,
    private val voiceDao: VoiceMetaDao,
    private val player: SpeechPlayer,
) : ViewModel() {

    private val catalog: List<EngineDescriptor> =
        EngineCatalog.visibleTo(showDeveloper = false).filter { it.coversEnglishOrGerman() }

    private val previewing = MutableStateFlow<String?>(null)
    private var previewJob: Job? = null

    val state: StateFlow<VoiceOutputUiState> = combine(
        combine(catalog.map { installer.state(it.name) }) { it.toList() },
        downloads.running,
        voiceDao.getAll(),
        settings.defaultVoiceId,
        previewing,
    ) { states, running, voices, selected, previewingId ->
        val rows = catalog.mapIndexed { i, e ->
            VoiceEngineRow(e, states[i], e.name in running)
        }.sortedWith(
            compareByDescending<VoiceEngineRow> { it.install is InstallState.Installed }
                .thenByDescending { it.engine.isRecommended },
        )
        val installedEngines = rows.filter { it.install is InstallState.Installed }.map { it.engine.name }.toSet()
        VoiceOutputUiState(
            engines = rows,
            voices = voices.filter { it.engine in installedEngines && it.isEnglishOrGerman() },
            selectedVoiceId = selected,
            previewingVoiceId = previewingId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VoiceOutputUiState())

    fun download(name: String) = downloads.start(name)
    fun cancelDownload(name: String) = downloads.cancel(name)
    fun remove(name: String) = viewModelScope.launch { installer.uninstall(name) }
    fun discard(name: String) = viewModelScope.launch { installer.discardDownload(name) }
    fun select(voiceId: String) = viewModelScope.launch { settings.setDefaultVoiceId(voiceId) }

    /** Plays a short sample in [voice], or stops the sample that is playing. */
    fun preview(voice: VoiceMeta, sample: String) {
        if (previewing.value == voice.id) {
            player.cancel(); previewJob?.cancel(); previewing.value = null
            return
        }
        player.cancel()
        previewJob?.cancel()
        previewing.value = voice.id
        previewJob = viewModelScope.launch {
            app.iris.log.IrisLog.d("Voice", "preview ${voice.id}")
            val result = player.speak(sample, voice.id)
            result.exceptionOrNull()?.let { app.iris.log.IrisLog.w("Voice", "preview failed: ${it.message}") }
            if (previewing.value == voice.id) previewing.value = null
        }
    }

    override fun onCleared() {
        player.cancel()
    }

    private fun EngineDescriptor.coversEnglishOrGerman(): Boolean =
        (languageCodes + partialLanguageCodes).any { it.startsWith("en", true) || it.startsWith("de", true) }

    private fun VoiceMeta.isEnglishOrGerman(): Boolean =
        languageCode.startsWith("en", true) || languageCode.startsWith("de", true)
}
