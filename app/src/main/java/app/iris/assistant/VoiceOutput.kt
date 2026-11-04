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
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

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
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) {
    suspend fun speak(text: String, language: String? = null): Boolean {
        if (text.isBlank()) return false
        val t0 = android.os.SystemClock.elapsedRealtime()
        IrisLog.d("Voice", "speak requested chars=${text.length}")
        val style = profiles.style() ?: return false
        val voice = voices.findById(style.voiceId) ?: return false
        if (installer.verify(voice.engine) !is InstallState.Installed) {
            IrisLog.d("Voice", "no installed voice for ${style.voiceId}")
            return false
        }
        // Through the engine's TextToSpeech service (the primary profile is applied by the service itself).
        val ok = speakViaService(text, t0, language)
        IrisLog.d("Voice", "speak finished ok=$ok after ${android.os.SystemClock.elapsedRealtime() - t0} ms")
        if (ok != null) return ok
        val result = player.speak(
            text, style.voiceId, style.speed, style.effectBlocks, style.phonemizationLanguage, style.expressiveness, style.sentencePauseMs,
        )
        result.exceptionOrNull()?.let { IrisLog.w("Voice", "speak failed: ${it.message}") }
        return result.isSuccess
    }

    /**
     * Binds the speech service and loads the voice before the first reply, so the first answer is not spoken
     * seconds late. setLanguage makes the service warm its engine (its own load-language hook).
     */
    suspend fun warmUp() {
        val style = profiles.style() ?: return
        val voice = voices.findById(style.voiceId) ?: return
        if (installer.verify(voice.engine) !is InstallState.Installed) return
        engine()?.let { runCatching { it.setLanguage(java.util.Locale.getDefault()) } }
    }

    @Volatile private var tts: TextToSpeech? = null

    private suspend fun engine(): TextToSpeech? {
        tts?.let { return it }
        return suspendCancellableCoroutine { cont ->
            var created: TextToSpeech? = null
            created = TextToSpeech(context, { status ->
                val t = created
                if (status == TextToSpeech.SUCCESS && t != null) { tts = t; if (cont.isActive) cont.resume(t) }
                else { runCatching { t?.shutdown() }; if (cont.isActive) cont.resume(null) }
            }, context.packageName)
        }
    }

    /** True/false when the service handled it, null if the service is unavailable (then the player path is used). */
    private suspend fun speakViaService(text: String, t0: Long, language: String?): Boolean? {
        val wasReady = tts != null
        val t = engine() ?: return null
        IrisLog.d("Voice", "speech service ready (was warm=$wasReady) after ${android.os.SystemClock.elapsedRealtime() - t0} ms")
        language?.let { runCatching { t.setLanguage(java.util.Locale.forLanguageTag(it)) } }
        val id = "iris-${System.nanoTime()}"
        return suspendCancellableCoroutine { cont ->
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { IrisLog.d("Voice", "first audio started after ${android.os.SystemClock.elapsedRealtime() - t0} ms") }
                override fun onBeginSynthesis(utteranceId: String?, sampleRateInHz: Int, audioFormat: Int, channelCount: Int) { IrisLog.d("Voice", "synthesis began after ${android.os.SystemClock.elapsedRealtime() - t0} ms rate=$sampleRateInHz") }
                override fun onError(utteranceId: String?, errorCode: Int) { IrisLog.w("Voice", "speech error code=$errorCode after ${android.os.SystemClock.elapsedRealtime() - t0} ms"); if (utteranceId == id && cont.isActive) cont.resume(false) }
                override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(true) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(false) }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { if (utteranceId == id && cont.isActive) cont.resume(true) }
            })
            if (t.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
                IrisLog.w("Voice", "TextToSpeech.speak refused")
                cont.resume(null)
            }
            cont.invokeOnCancellation { runCatching { t.stop() } }
        }
    }

    fun stop() { runCatching { tts?.stop() }; player.cancel() }
}
