package app.iris.assistant

import app.iris.log.IrisLog
import app.marmalade.tts.audio.SpeechPlayer
import app.marmalade.tts.data.SettingsRepository
import app.marmalade.tts.data.db.VoiceMetaDao
import app.marmalade.tts.install.EngineInstaller
import app.marmalade.tts.install.InstallState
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
) {
    suspend fun speak(text: String): Boolean {
        if (text.isBlank()) return false
        val id = settings.defaultVoiceId.first()
        val voice = voices.findById(id) ?: return false
        if (installer.verify(voice.engine) !is InstallState.Installed) {
            IrisLog.d("Voice", "no installed voice for $id")
            return false
        }
        val result = player.speak(text, id)
        result.exceptionOrNull()?.let { IrisLog.w("Voice", "speak failed: ${it.message}") }
        return result.isSuccess
    }

    fun stop() = player.cancel()
}
