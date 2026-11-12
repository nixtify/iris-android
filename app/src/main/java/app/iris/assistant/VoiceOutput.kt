package app.iris.assistant

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.iris.log.IrisLog
import app.iris.voice.SpeechChoice
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Speaks Iris's replies through the text-to-speech engine chosen in Settings, Voice output (an engine installed separately, or the phone's default).
 * Iris has no voice of its own. If no engine works it says so by returning false: the reply stays text, and nothing pretends to be spoken.
 */
@Singleton
class VoiceOutput @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) {
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var enginePackage: String? = null

    private suspend fun engine(): TextToSpeech? {
        val wanted = SpeechChoice.engine(context)
        tts?.let { if (enginePackage == wanted) return it else { runCatching { it.shutdown() }; tts = null } }
        return suspendCancellableCoroutine { cont ->
            var created: TextToSpeech? = null
            created = TextToSpeech(context, { status ->
                val t = created
                if (status == TextToSpeech.SUCCESS && t != null && cont.isActive) { tts = t; enginePackage = wanted; cont.resume(t) }
                else { runCatching { t?.shutdown() }; if (cont.isActive) cont.resume(null) }
            }, wanted)
            cont.invokeOnCancellation { runCatching { created?.shutdown() } }
        }
    }

    /** Loads the engine before the first reply, so the first answer is not spoken late. */
    suspend fun warmUp() { engine()?.let { runCatching { it.setLanguage(java.util.Locale.getDefault()) } } }

    suspend fun speak(text: String, language: String? = null): Boolean {
        if (text.isBlank()) return false
        val t0 = android.os.SystemClock.elapsedRealtime()
        IrisLog.d("Voice", "speak requested chars=${text.length}")
        val t = engine() ?: return false
        t.setSpeechRate(SpeechChoice.rate(context))
        val languageStatus = runCatching { t.setLanguage(if (language != null) java.util.Locale.forLanguageTag(language) else java.util.Locale.getDefault()) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (languageStatus < 0) return false
        // The screen keeps the written form; the voice gets rooms, dates, times and abbreviations spelled out.
        val spoken = SpokenText.prepare(text, language).ifBlank { text }
        val id = "iris-${System.nanoTime()}"
        val ok = suspendCancellableCoroutine { cont ->
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { IrisLog.d("Voice", "first audio started after ${android.os.SystemClock.elapsedRealtime() - t0} ms") }
                override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(true) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(false) }
                override fun onError(utteranceId: String?, errorCode: Int) { IrisLog.w("Voice", "speech error code=$errorCode"); if (utteranceId == id && cont.isActive) cont.resume(false) }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { if (utteranceId == id && cont.isActive) cont.resume(false) }
            })
            if (t.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) cont.resume(false)
            cont.invokeOnCancellation { runCatching { t.stop() } }
        }
        IrisLog.d("Voice", "speak finished ok=$ok after ${android.os.SystemClock.elapsedRealtime() - t0} ms")
        return ok
    }

    fun stop() { runCatching { tts?.stop() } }
}
