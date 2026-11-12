package com.anisync.android.presentation.settings.speech

import android.app.ActivityManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.marmalade.stt.data.SpeechSettings
import app.marmalade.stt.install.EngineLanguages
import app.marmalade.stt.install.EngineQuality
import app.marmalade.stt.install.EngineRecommender
import app.marmalade.stt.install.InstallState
import app.marmalade.stt.install.ModelDownloads
import app.marmalade.stt.install.ModelInstaller
import app.marmalade.stt.install.SttEngineCatalog
import app.marmalade.stt.install.SttEngineDescriptor
import app.marmalade.stt.speech.EndOfDictation
import app.marmalade.stt.speech.SpeechEngineManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One engine in the list: its catalog entry plus everything the row and the sheet show. */
data class SttEngineRow(
    val engine: SttEngineDescriptor,
    val install: InstallState,
    val downloading: Boolean,
    val selected: Boolean,
    val recommended: Boolean,
    /** 1..5 quality in the chosen language, or null when this engine was not measured. */
    val stars: Int?,
    /** How fast this model runs on this phone (null = not measured yet). */
    val speedTier: app.marmalade.stt.install.SpeedTier?,
)

data class SpeechRecognitionUiState(
    /** Recognition language code, or [SpeechRecognitionViewModel.AUTO]. */
    val language: String = SpeechRecognitionViewModel.AUTO,
    val languageChoices: List<String> = emptyList(),
    val engines: List<SttEngineRow> = emptyList(),
    /** The language the quality ratings are for (the chosen one, or the phone's). */
    val ratingLanguage: String = "en",
    val keepModelLoaded: Boolean = false,
    val endOfSpeech: EndOfDictation = EndOfDictation.SMART_TURN,
)

/**
 * Backs the Speech recognition screen. This is the single place where a speech model is chosen,
 * downloaded, paused or removed; the engine, its catalog and the installer are Marmalade's
 * ([app.marmalade.stt]), the screen on top is Iris's.
 */
@HiltViewModel
class SpeechRecognitionViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SpeechSettings,
    private val installer: ModelInstaller,
    private val downloads: ModelDownloads,
    private val manager: SpeechEngineManager,
) : ViewModel() {

    private val catalog = SttEngineCatalog.visibleTo(showDeveloper = false)

    private val installStates = combine(catalog.map { installer.state(it.id) }) { it.toList() }

    val state: StateFlow<SpeechRecognitionUiState> = combine(
        settings.prefs,
        installStates,
        downloads.running,
        manager.activeEngine,
    ) { prefs, states, running, active ->
        val phoneLanguage = Locale.getDefault().language
        val language = prefs.recognitionLanguage
        val effective = if (language == AUTO) phoneLanguage else language
        val recommended = runCatching {
            EngineRecommender.recommend(
                language = effective,
                totalMemBytes = prefs.deviceTotalMemBytes ?: totalMemBytes(),
                budget = prefs.speedBudget,
                tooSlow = prefs.tooSlowEngineIds,
            ).engine.id
        }.getOrNull()
        SpeechRecognitionUiState(
            language = language,
            languageChoices = EngineLanguages.userChoices().filter { it != "mul" },
            engines = catalog.mapIndexed { i, e ->
                SttEngineRow(
                    engine = e,
                    install = states[i],
                    downloading = e.id in running,
                    selected = e.id == active.id,
                    recommended = e.id == recommended,
                    stars = EngineQuality.rating(e, effective)?.stars,
                    speedTier = prefs.speedTier(e),
                )
            }.sortedWith(
                compareByDescending<SttEngineRow> { it.selected }
                    .thenByDescending { it.install is InstallState.Installed }
                    .thenByDescending { it.recommended },
            ),
            ratingLanguage = effective,
            keepModelLoaded = prefs.keepModelLoaded,
            endOfSpeech = prefs.appsEnd,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpeechRecognitionUiState())

    private fun totalMemBytes(): Long {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info)
        return info.totalMem
    }

    fun setLanguage(code: String) = viewModelScope.launch { settings.setRecognitionLanguage(code) }
    fun select(engineId: String) = viewModelScope.launch { settings.setSelectedEngine(engineId) }
    fun download(engineId: String) = downloads.start(engineId)
    fun cancelDownload(engineId: String) = downloads.cancel(engineId)
    fun remove(engineId: String) = viewModelScope.launch { installer.uninstall(engineId) }
    fun discard(engineId: String) = viewModelScope.launch { installer.discardDownload(engineId) }
    fun setKeepModelLoaded(on: Boolean) = viewModelScope.launch { settings.setKeepModelLoaded(on) }
    fun setEndOfSpeech(mode: EndOfDictation) = viewModelScope.launch { settings.setAppsEnd(mode) }

    companion object {
        /** Same value the engine uses for "follow the phone's language". */
        const val AUTO = ""
    }
}
