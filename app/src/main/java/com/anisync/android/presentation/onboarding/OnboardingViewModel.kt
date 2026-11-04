package com.anisync.android.presentation.onboarding

import android.app.ActivityManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.marmalade.stt.data.SpeechSettings
import app.marmalade.stt.install.EngineRecommender
import app.marmalade.stt.install.InstallState as SttInstallState
import app.marmalade.stt.install.ModelDownloads
import app.marmalade.stt.install.ModelInstaller
import app.marmalade.stt.install.SttEngineCatalog
import app.marmalade.stt.install.SttEngineDescriptor
import app.marmalade.tts.data.SettingsRepository as TtsSettings
import app.marmalade.tts.data.db.VoiceMetaDao
import app.marmalade.tts.install.EngineCatalog
import app.marmalade.tts.install.EngineDescriptor
import app.marmalade.tts.install.EngineInstaller
import app.marmalade.tts.install.InstallState as TtsInstallState
import com.anisync.android.data.AppSettings
import com.anisync.android.data.VoiceDownloads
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
    val listenOffer: ListenOffer? = null,
    val speakOffer: SpeakOffer? = null,
    val micGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
)

data class ListenOffer(val engine: SttEngineDescriptor, val installed: Boolean, val downloading: Boolean, val progress: Float?, val failed: Boolean)
data class SpeakOffer(val engine: EngineDescriptor, val installed: Boolean, val downloading: Boolean, val progress: Float?, val failed: Boolean, val voiceName: String?)

/**
 * First-run setup. It offers exactly what the Settings pages offer (the recommended speech model and
 * voice engine), so nothing here is a second way to manage models: the same installers run, and the
 * same Settings pages show the result afterwards.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appSettings: AppSettings,
    private val sttSettings: SpeechSettings,
    private val sttInstaller: ModelInstaller,
    private val sttDownloads: ModelDownloads,
    private val ttsInstaller: EngineInstaller,
    private val ttsDownloads: VoiceDownloads,
    private val ttsSettings: TtsSettings,
    private val voices: VoiceMetaDao,
    private val profiles: app.iris.voice.VoiceProfiles,
) : ViewModel() {

    private val step = MutableStateFlow(OnboardingStep.WELCOME)
    private val perms = MutableStateFlow(false to false)

    private val phoneLanguage = Locale.getDefault().language.let { if (it == "de") "de" else "en" }

    private val sttEngine: SttEngineDescriptor = run {
        val mem = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }.totalMem
        runCatching {
            EngineRecommender.recommend(language = phoneLanguage, totalMemBytes = mem, budget = 1.0).engine
        }.getOrNull() ?: SttEngineCatalog.visibleTo(false).first()
    }

    private val ttsEngine: EngineDescriptor? = EngineCatalog.visibleTo(false)
        .filter { e -> (e.languageCodes + e.partialLanguageCodes).any { it.startsWith(phoneLanguage, true) } }
        .let { list -> list.firstOrNull { it.isRecommended } ?: list.firstOrNull() }

    val state: StateFlow<OnboardingUiState> = combine(
        step,
        sttInstaller.state(sttEngine.id),
        sttDownloads.running,
        ttsEngine?.let { ttsInstaller.state(it.name) } ?: MutableStateFlow(TtsInstallState.NotInstalled),
        combine(ttsDownloads.running, ttsSettings.defaultVoiceId, perms) { a, b, c -> Triple(a, b, c) },
    ) { s, sttState, sttRunning, ttsState, (ttsRunning, voiceId, p) ->
        OnboardingUiState(
            step = s,
            listenOffer = ListenOffer(
                engine = sttEngine,
                installed = sttState is SttInstallState.Installed,
                downloading = sttEngine.id in sttRunning,
                progress = (sttState as? SttInstallState.Downloading)?.takeIf { it.totalBytes > 0 }?.let { it.bytesDone.toFloat() / it.totalBytes },
                failed = sttState is SttInstallState.Failed,
            ),
            speakOffer = ttsEngine?.let { e ->
                SpeakOffer(
                    engine = e,
                    installed = ttsState is TtsInstallState.Installed,
                    downloading = e.name in ttsRunning,
                    progress = (ttsState as? TtsInstallState.Downloading)?.takeIf { it.totalBytes > 0 }?.let { it.bytesFetched.toFloat() / it.totalBytes },
                    failed = ttsState is TtsInstallState.Failed,
                    voiceName = if (ttsState is TtsInstallState.Installed) voiceId.substringAfterLast(':') else null,
                )
            },
            micGranted = p.first,
            notificationsGranted = p.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnboardingUiState())

    init {
        // When the offered voice engine finishes installing, pick one of its voices in the phone's language.
        viewModelScope.launch {
            ttsEngine ?: return@launch
            ttsInstaller.state(ttsEngine.name).collect { st ->
                if (st is TtsInstallState.Installed) {
                    val chosen = ttsSettings.defaultVoiceId.first()
                    val current = voices.findById(chosen)
                    if (current == null || current.engine != ttsEngine.name) {
                        voices.getByEngine(ttsEngine.name).first()
                            .firstOrNull { it.languageCode.startsWith(phoneLanguage, true) }
                            ?.let { v -> ttsSettings.setDefaultVoiceId(v.id); profiles.ensureActive(v) }
                    }
                }
            }
        }
    }

    fun next() = step.update { it.next ?: it }
    fun back() = step.update { it.previous ?: it }
    fun refreshPermissions(mic: Boolean, notifications: Boolean) { perms.value = mic to notifications }
    fun downloadListen() = sttDownloads.start(sttEngine.id)
    fun downloadSpeak() { ttsEngine?.let { ttsDownloads.start(it.name) } }
    fun finish() = appSettings.setOnboardingDone(true)
}
