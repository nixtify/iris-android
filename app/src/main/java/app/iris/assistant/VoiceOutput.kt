package app.iris.assistant

import app.iris.log.IrisLog
import app.marmalade.tts.audio.SpeechPlayer
import app.marmalade.tts.data.SettingsRepository
import app.marmalade.tts.data.db.VoiceMetaDao
import app.marmalade.tts.install.EngineInstaller
import app.marmalade.tts.install.InstallState
import app.iris.voice.VoiceProfiles
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Speaks Iris's replies with the voice chosen in Settings, Voice output. If no voice is installed it does
 * nothing and says so by returning false: the reply stays text, and nothing pretends to be spoken.
 */
@Singleton
class VoiceOutput @Inject constructor(
    private val player: SpeechPlayer,
    private val settings: SettingsRepository,
    private val voices: VoiceMetaDao,
    private val installer: EngineInstaller,
    private val profiles: VoiceProfiles,
) {
    suspend fun speak(text: String): Boolean {
        if (text.isBlank()) return false
        val style = profiles.style() ?: return false
        val voice = voices.findById(style.voiceId) ?: return false
        if (installer.verify(voice.engine) !is InstallState.Installed) {
            IrisLog.d("Voice", "no installed voice for ${style.voiceId}")
            return false
        }
        val result = player.speak(
            text, style.voiceId, style.speed, style.effectBlocks, style.phonemizationLanguage, style.expressiveness, style.sentencePauseMs,
        )
        result.exceptionOrNull()?.let { IrisLog.w("Voice", "speak failed: ${it.message}") }
        return result.isSuccess
    }

    fun stop() = player.cancel()
}
