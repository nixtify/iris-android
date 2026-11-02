package org.stypox.dicio.io.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import org.dicio.skill.context.SpeechOutputDevice
import org.stypox.dicio.R
import org.stypox.dicio.iris.speech.SpeechPhase
import org.stypox.dicio.iris.speech.SpeechSession
import java.util.Locale

/** Iris: retain the Android/Marmalade TTS path; queue cold-start replies and cancel stale callbacks. */
class AndroidTtsSpeechDevice(
    private val context: Context,
    locale: Locale,
    preferredVoiceId: String? = null,
    phaseChanged: (SpeechPhase) -> Unit = {},
) : SpeechOutputDevice {
    private var textToSpeech: TextToSpeech? = null
    private var closed = false
    private val main = Handler(Looper.getMainLooper())
    private val session = SpeechSession(
        enqueue = { text, id -> runCatching {
            textToSpeech?.speak(text, TextToSpeech.QUEUE_ADD, null, id) == TextToSpeech.SUCCESS
        }.getOrDefault(false) },
        failure = { text -> Toast.makeText(context, context.getString(R.string.android_tts_error) + "\n" + text, Toast.LENGTH_LONG).show() },
        phaseChanged = phaseChanged,
    )

    init {
        textToSpeech = TextToSpeech(context, { status ->
            // Always dispatch: the constructor assignment and later cleanup must precede this callback.
            main.post {
                if (closed) return@post
                if (status != TextToSpeech.SUCCESS) {
                    handleInitializationError(R.string.android_tts_error)
                    return@post
                }
                textToSpeech?.run {
                    val code = setLanguage(locale)
                    if (code < 0) {
                        Log.e(TAG, "Unsupported language: $code")
                        handleInitializationError(R.string.android_tts_unsupported_language)
                        return@run
                    }
                    // Use the selected Marmalade voice when it supports the assistant language.
                    voices?.firstOrNull { it.name == preferredVoiceId && it.locale.language == locale.language }
                        ?.let { setVoice(it) }
                    setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String) { main.post { session.onStart(id) } }
                        override fun onDone(id: String) { main.post { session.onDone(id) } }
                        @Suppress("OVERRIDE_DEPRECATION")
                        @Deprecated("")
                        override fun onError(id: String) { main.post { session.onError(id) } }
                        override fun onStop(id: String, interrupted: Boolean) { main.post { session.onCancelled(id) } }
                    })
                    session.onReady()
                }
            }
        }, context.packageName)
    }
    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == main.looper) block() else main.post { block() }
    }
    override fun speak(speechOutput: String) = onMain { session.speak(speechOutput) }
    override fun stopSpeaking() = onMain { session.stop(); textToSpeech?.stop() }
    override val isSpeaking: Boolean get() = session.phase != SpeechPhase.IDLE
    override fun runWhenFinishedSpeaking(runnable: Runnable) = onMain { session.whenFinished { runnable.run() } }
    override fun cleanup() = onMain {
        closed = true
        session.close()
        textToSpeech?.shutdown()
        textToSpeech = null
    }
    private fun handleInitializationError(@StringRes errorString: Int) {
        Toast.makeText(context,errorString,Toast.LENGTH_SHORT).show()
        cleanup()
    }
    companion object { val TAG: String = AndroidTtsSpeechDevice::class.simpleName!! }
}
