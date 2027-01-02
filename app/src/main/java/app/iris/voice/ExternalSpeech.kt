package app.iris.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import app.iris.log.IrisLog
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** What the speech recogniser reported. */
sealed interface SttEvent {
    data object Listening : SttEvent
    data class Partial(val text: String) : SttEvent
    data class Final(val text: String) : SttEvent
    data object NoSpeech : SttEvent
    data class Error(val message: String) : SttEvent
}

/** A speech service installed on the phone: recogniser or text-to-speech engine. [id] is the component (recogniser) or the package (engine). */
data class SpeechService(val id: String, val label: String, val packageName: String)

/** Persisted choice of the speech services installed on the phone: the recogniser and the text-to-speech engine. Iris brings none of its own. */
object SpeechChoice {
    private const val PREFS = "iris-speech"
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recognizers(c: Context): List<SpeechService> {
        val pm = c.packageManager
        return pm.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0).mapNotNull { r ->
            val s = r.serviceInfo ?: return@mapNotNull null
            if (s.packageName == c.packageName) return@mapNotNull null   // Iris's own stub (needed for the assistant role) is not a recogniser
            SpeechService(ComponentName(s.packageName, s.name).flattenToString(), r.loadLabel(pm).toString() + " (" + s.packageName + ")", s.packageName)
        }.sortedBy { it.label.lowercase() }
    }

    fun engines(c: Context): List<SpeechService> {
        val pm = c.packageManager
        return pm.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0).mapNotNull { r ->
            val s = r.serviceInfo ?: return@mapNotNull null
            SpeechService(s.packageName, r.loadLabel(pm).toString() + " (" + s.packageName + ")", s.packageName)
        }.distinctBy { it.id }.sortedBy { it.label.lowercase() }
    }

    /** What versions with a built-in recogniser stored when it was chosen, and where they kept the service used before it. */
    private const val FORMER_BUILT_IN = "iris:internal"
    private const val BEFORE_BUILT_IN = "recognizer_external"

    /**
     * Whoever used the built-in recogniser gets back the service chosen before it when that is still on the phone, otherwise the
     * phone's default. Written in one step, so an app that ends in between does it at its next start; a later choice is never touched.
     */
    fun leaveBuiltIn(c: Context) {
        val p = prefs(c)
        val before = p.getString(BEFORE_BUILT_IN, null)
        val builtIn = p.getString("recognizer", null) == FORMER_BUILT_IN
        if (before == null && !builtIn) return
        p.edit().apply {
            if (builtIn) putString("recognizer", recognizers(c).firstOrNull { it.id == before }?.id.orEmpty())
            remove(BEFORE_BUILT_IN)
        }.apply()
    }

    /** The chosen recogniser's component, or null for the phone's default. */
    fun recognizer(c: Context): String? = prefs(c).getString("recognizer", null)?.takeIf { it.isNotBlank() && it != FORMER_BUILT_IN }
    fun setRecognizer(c: Context, id: String?) { prefs(c).edit().putString("recognizer", id.orEmpty()).apply() }
    fun engine(c: Context): String? = prefs(c).getString("engine", null)?.takeIf { it.isNotBlank() }
    fun setEngine(c: Context, id: String?) { prefs(c).edit().putString("engine", id.orEmpty()).apply() }
    /** Speaking speed, 0.5 to 2.0. */
    fun rate(c: Context): Float = prefs(c).getFloat("rate", 1.0f)
    fun setRate(c: Context, v: Float) { prefs(c).edit().putFloat("rate", v.coerceIn(0.5f, 2.0f)).apply() }
    /** Ask the recogniser to work offline when it can (nothing leaves the phone then). */
    fun preferOffline(c: Context): Boolean = prefs(c).getBoolean("offline", true)
    fun setPreferOffline(c: Context, v: Boolean) { prefs(c).edit().putBoolean("offline", v).apply() }

    fun recognizerName(c: Context): String = recognizers(c).firstOrNull { it.id == recognizer(c) }?.label ?: c.getString(com.anisync.android.R.string.speech_services_default)
    fun engineName(c: Context): String = engines(c).firstOrNull { it.id == engine(c) }?.label ?: c.getString(com.anisync.android.R.string.speech_services_default)
}

/**
 * Speech input through the recognition service of the phone or of another app (Android's SpeechRecognizer API, the same
 * services RecognizerIntent reaches). The audio goes to that service, never through Iris's own code.
 */
@Singleton
class SpeechInput @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    @Volatile private var current: SpeechRecognizer? = null
    /** Told when the running session was asked to stop, so that it does not wait for ever for the answer. */
    @Volatile private var stopped: (() -> Unit)? = null

    /** True when some recogniser exists on the phone. */
    fun isReady(): Boolean = SpeechChoice.recognizers(context).isNotEmpty()

    /**
     * Asks the recogniser to finish. One that says nothing for [STOP_GRACE_MS], or goes on for [STOP_MAX_MS], is not waited for: the words
     * heard so far are the result.
     */
    fun stop() {
        val r = current ?: return
        val session = stopped
        android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { r.stopListening() }; session?.invoke() }
    }

    fun listen(pauseSeconds: Float? = null): Flow<SttEvent> = callbackFlow {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        var rec: SpeechRecognizer? = null
        var attempts = 0
        var finished = false
        var soFar = ""
        val t0 = android.os.SystemClock.elapsedRealtime()
        fun ms() = android.os.SystemClock.elapsedRealtime() - t0
        fun release() { runCatching { rec?.cancel() }; runCatching { rec?.destroy() }; if (current === rec) current = null; rec = null }
        fun end(event: SttEvent) { if (finished) return; finished = true; trySend(event); close() }
        var stopAt = 0L
        val overdue = Runnable {
            if (!finished) IrisLog.d("Speech", "no result after the stop, taking what was heard")
            end(if (soFar.isBlank()) SttEvent.NoSpeech else SttEvent.Final(soFar))
        }
        fun await() {
            main.removeCallbacks(overdue)
            main.postDelayed(overdue, minOf(STOP_GRACE_MS, stopAt + STOP_MAX_MS - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0))
        }
        stopped = { if (stopAt == 0L) stopAt = android.os.SystemClock.elapsedRealtime(); await() }
        lateinit var begin: () -> Unit
        begin = {
            release()
            val chosen = SpeechChoice.recognizer(context)?.let { ComponentName.unflattenFromString(it) }
            IrisLog.d("Speech", "recognisers=${SpeechChoice.recognizers(context).joinToString(",") { it.packageName }} chosen=${chosen?.packageName ?: "default"} attempt=${attempts + 1}")
            rec = try { if (chosen != null) SpeechRecognizer.createSpeechRecognizer(context, chosen) else SpeechRecognizer.createSpeechRecognizer(context) } catch (e: Exception) { null }
            val r = rec
            if (r == null) { end(SttEvent.Error("No speech recogniser could be started. Install one and choose it under Speech recognition.")) }
            else {
                current = r
                r.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { IrisLog.d("Speech", "recogniser ready after ${ms()} ms (from the start of listening, incl. the other app starting and loading its model)"); trySend(SttEvent.Listening) }
                    override fun onBeginningOfSpeech() { IrisLog.d("Speech", "speech began at ${ms()} ms") }
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() { IrisLog.d("Speech", "speech ended at ${ms()} ms") }
                    override fun onPartialResults(partial: Bundle?) { partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { soFar = it; trySend(SttEvent.Partial(it)); if (stopAt != 0L) await() } }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                    override fun onResults(results: Bundle?) {
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        IrisLog.d("Speech", "result chars=${text.length} at ${ms()} ms")
                        end(if (text.isBlank()) SttEvent.NoSpeech else SttEvent.Final(text))
                    }
                    override fun onError(error: Int) {
                        IrisLog.d("Speech", "recogniser error $error at ${ms()} ms")
                        // 8 = the service is still busy with the session before: give it a moment and try again, a few times.
                        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && attempts < 3 && !finished) {
                            attempts++; release(); main.postDelayed({ if (!finished) begin() }, 700L * attempts)
                        } else end(
                            when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SttEvent.NoSpeech
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SttEvent.Error("The microphone is not allowed for Iris. Allow it in the Android app settings.")
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> SttEvent.Error("The speech recogniser is busy. Try again in a moment, or choose another one under Speech recognition.")
                                SpeechRecognizer.ERROR_CLIENT -> SttEvent.Error("The speech recogniser stopped. Try again.")
                                else -> SttEvent.Error("Speech recogniser error $error")
                            },
                        )
                    }
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, SpeechChoice.preferOffline(context))
                pauseSeconds?.let { intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, (it * 1000).toLong()) }
                r.startListening(intent)
            }
        }
        main.post { begin() }
        awaitClose { main.post { finished = true; main.removeCallbacks(overdue); release() } }
    }.flowOn(Dispatchers.Main)

    private companion object {
        const val STOP_GRACE_MS = 3_000L
        const val STOP_MAX_MS = 8_000L
    }
}
