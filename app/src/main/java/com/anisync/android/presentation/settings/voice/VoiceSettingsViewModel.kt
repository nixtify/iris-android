package com.anisync.android.presentation.settings.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.iris.voice.VoiceProfiles
import app.marmalade.tts.audio.SpeechPlayer
import app.marmalade.tts.data.Expressiveness
import app.marmalade.tts.data.SentencePause
import app.marmalade.tts.data.SettingsRepository
import app.marmalade.tts.data.db.Effect
import app.marmalade.tts.data.db.VoiceAlias
import app.marmalade.tts.data.db.VoiceMeta
import app.marmalade.tts.data.db.VoiceMetaDao
import app.marmalade.tts.install.EngineCatalog
import app.marmalade.tts.install.EngineInstaller
import app.marmalade.tts.install.InstallState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VoiceSettingsUiState(
    val profiles: List<VoiceAlias> = emptyList(),
    val active: VoiceAlias? = null,
    /** Voices of installed engines, English and German. */
    val voices: List<VoiceMeta> = emptyList(),
    val effects: List<Effect> = emptyList(),
    val keepLoaded: Boolean = false,
    val previewing: Boolean = false,
    /** Which sound is being tried ("" = the active profile as it is). */
    val previewKey: String? = null,
    val nameError: Boolean = false,
) {
    val activeVoice: VoiceMeta? get() = voices.firstOrNull { it.id == active?.voiceId }
    val activeEffect: Effect? get() = effects.firstOrNull { it.id == active?.effectId }
    /** Tone (expressiveness) only exists for engines that can act on it. */
    val toneApplies: Boolean get() = active?.engine?.let { Expressiveness.appliesTo(it) } == true
}

/**
 * Backs every Voice output screen. The unit it edits is the active profile (a Marmalade voice alias): which voice, how
 * fast, how expressive, how long the pause between sentences, which sound effect. Changes are saved as they are made
 * and the next spoken answer uses them.
 */
@HiltViewModel
class VoiceSettingsViewModel @Inject constructor(
    private val profiles: VoiceProfiles,
    private val voiceDao: VoiceMetaDao,
    private val installer: EngineInstaller,
    private val settings: SettingsRepository,
    private val player: SpeechPlayer,
) : ViewModel() {

    private val previewing = MutableStateFlow<String?>(null)
    private val nameError = MutableStateFlow(false)
    private var previewJob: Job? = null

    private val installedEngines = combine(
        EngineCatalog.visibleTo(false).map { e -> installer.state(e.name) }
    ) { states -> EngineCatalog.visibleTo(false).filterIndexed { i, _ -> states[i] is InstallState.Installed }.map { it.name }.toSet() }

    private data class Core(
        val list: List<VoiceAlias>, val active: VoiceAlias?, val voices: List<VoiceMeta>, val effects: List<Effect>, val installed: Set<String>,
    )

    private val core = combine(profiles.all, profiles.active, voiceDao.getAll(), profiles.effectsList, installedEngines) { list, active, voices, effects, installed ->
        Core(list, active, voices, effects, installed)
    }

    val state: StateFlow<VoiceSettingsUiState> = combine(
        core, settings.keepEngineLoaded, previewing, nameError,
    ) { c, keep, prev, err ->
        VoiceSettingsUiState(
            profiles = c.list,
            active = c.active,
            voices = c.voices.filter { it.engine in c.installed && (it.languageCode.startsWith("en", true) || it.languageCode.startsWith("de", true)) },
            effects = c.effects,
            keepLoaded = keep,
            previewing = prev != null, previewKey = prev,
            nameError = err,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VoiceSettingsUiState())

    init {
        // As soon as a voice exists there is a profile to edit: "Iris", on the chosen (or first) voice.
        viewModelScope.launch {
            state.collect { st ->
                if (st.active == null && st.voices.isNotEmpty()) {
                    val chosen = settings.defaultVoiceId.first()
                    profiles.ensureActive(st.voices.firstOrNull { it.id == chosen } ?: st.voices.first())
                }
            }
        }
    }

    private fun edit(change: (VoiceAlias) -> VoiceAlias) = viewModelScope.launch {
        val current = profiles.active.first() ?: return@launch
        profiles.save(change(current))
    }

    fun selectVoice(voice: VoiceMeta) = viewModelScope.launch {
        // The first voice picked also creates the first profile.
        val profile = profiles.ensureActive(voice)
        profiles.save(profile.copy(engine = voice.engine, voiceId = voice.id, phonemizationLanguage = null))
        settings.setDefaultVoiceId(voice.id)
    }

    fun setSpeed(speed: Float) = edit { it.copy(speed = speed.coerceIn(VoiceAlias.MIN_SPEED, VoiceAlias.MAX_SPEED)) }
    fun setTone(value: Float) = edit { it.copy(expressiveness = value.coerceIn(Expressiveness.MIN, Expressiveness.MAX)) }
    fun setPause(pause: SentencePause) = edit { it.copy(sentencePauseMs = pause.sentenceMs) }
    fun setEffect(id: String?) = edit { it.copy(effectId = id) }
    fun createSound(name: String, from: List<Effect>) = viewModelScope.launch {
        val fx = profiles.createSound(name, from)
        nameError.value = fx == null
    }
    fun deleteSound(id: String) = viewModelScope.launch { profiles.deleteSound(id) }

    fun setKeepLoaded(on: Boolean) = viewModelScope.launch { settings.setKeepEngineLoaded(on) }

    fun activate(id: String) = viewModelScope.launch { profiles.activate(id) }
    fun delete(id: String) = viewModelScope.launch { profiles.delete(id) }

    /** A new profile that starts as a copy of the active one. */
    fun createProfile(name: String) = viewModelScope.launch {
        if (!profiles.nameFree(name)) { nameError.value = true; return@launch }
        nameError.value = false
        val created = profiles.create(name, profiles.active.first(), voiceDao.getAll().first().firstOrNull()) ?: return@launch
        profiles.activate(created.id)
    }

    fun rename(id: String, name: String) = viewModelScope.launch {
        val p = state.value.profiles.firstOrNull { it.id == id } ?: return@launch
        if (!profiles.nameFree(name, exceptId = id)) { nameError.value = true; return@launch }
        nameError.value = false
        profiles.save(p.copy(name = name.trim()))
    }

    fun clearNameError() { nameError.value = false }

    /** Plays [sample] with the active profile (or, for a sound preview, with [effectId]). */
    fun preview(sample: String, effectId: String? = state.value.active?.effectId) {
        val key = effectId ?: ""
        if (previewing.value != null) {
            val same = previewing.value == key
            player.cancel(); previewJob?.cancel(); previewing.value = null
            if (same) return
        }
        val profile = state.value.active ?: return
        previewing.value = key
        previewJob = viewModelScope.launch {
            val style = profiles.styleOf(profile.copy(effectId = effectId))
            player.speak(sample, style.voiceId, style.speed, style.effectBlocks, style.phonemizationLanguage, style.expressiveness, style.sentencePauseMs)
            if (previewing.value == key) previewing.value = null
        }
    }

    override fun onCleared() { player.cancel() }
}
