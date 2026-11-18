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

/** Persisted choice of built-in Marmalade or an Android recognizer, and the external TTS engine. */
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

    /** Stored instead of a component when the recogniser built into Iris (Marmalade STT) is chosen. */
    const val INTERNAL = "iris:internal"
    fun useInternal(c: Context): Boolean = prefs(c).getString("recognizer", null) == INTERNAL

    /**
     * Switches between the recogniser built into Iris and the external one. The external choice is kept while the built-in
     * one is in use, so switching back returns to the same service.
     */
    fun setUseInternal(c: Context, internal: Boolean) {
        if (internal == useInternal(c)) return
        val p = prefs(c)
        if (internal) p.edit().putString("recognizer_external", p.getString("recognizer", null).orEmpty()).putString("recognizer", INTERNAL).apply()
        else p.edit().putString("recognizer", p.getString("recognizer_external", null).orEmpty()).apply()
    }

    /** The chosen external recogniser's component, or null for the phone's default (also null when the built-in one is chosen). */
    fun recognizer(c: Context): String? = prefs(c).getString("recognizer", null)?.takeIf { it.isNotBlank() && it != INTERNAL }
    fun setRecognizer(c: Context, id: String?) { prefs(c).edit().putString("recognizer", id.orEmpty()).apply() }
    fun engine(c: Context): String? = prefs(c).getString("engine", null)?.takeIf { it.isNotBlank() }
    fun setEngine(c: Context, id: String?) { prefs(c).edit().putString("engine", id.orEmpty()).apply() }
    /** Speaking speed, 0.5 to 2.0. */
    fun rate(c: Context): Float = prefs(c).getFloat("rate", 1.0f)
    fun setRate(c: Context, v: Float) { prefs(c).edit().putFloat("rate", v.coerceIn(0.5f, 2.0f)).apply() }
    /** Ask the recogniser to work offline when it can (nothing leaves the phone then). */
    fun preferOffline(c: Context): Boolean = prefs(c).getBoolean("offline", true)
    fun setPreferOffline(c: Context, v: Boolean) { prefs(c).edit().putBoolean("offline", v).apply() }

    fun recognizerName(c: Context): String = if (useInternal(c)) c.getString(com.anisync.android.R.string.speech_builtin) else recognizers(c).firstOrNull { it.id == recognizer(c) }?.label ?: c.getString(com.anisync.android.R.string.speech_services_default)
    fun engineName(c: Context): String = engines(c).firstOrNull { it.id == engine(c) }?.label ?: c.getString(com.anisync.android.R.string.speech_services_default)
}

/** Speech input through built-in Marmalade or the chosen Android SpeechRecognizer service. */
@Singleton
class SpeechInput @Inject constructor(
    @ApplicationContext private val context: Context,
    private val builtIn: app.marmalade.stt.speech.SpeechEngineManager,
) {
    @Volatile private var current: SpeechRecognizer? = null

    /** True when some recogniser exists on the phone. */
    fun isReady(): Boolean = if (SpeechChoice.useInternal(context)) builtIn.isReady() else SpeechChoice.recognizers(context).isNotEmpty()

    /** The built-in recogniser loads its model ahead of the first sentence; an external one belongs to another app. */
    suspend fun warmUp() { if (SpeechChoice.useInternal(context)) builtIn.warmUp() }

    /** The built-in recogniser loaded and warm before a session starts, so even the first sentence after a pause shows its live text. */
    suspend fun warmUpNow() { if (SpeechChoice.useInternal(context)) builtIn.warmUpNow() }

    fun stop() { if (SpeechChoice.useInternal(context)) builtIn.stop(); val r = current; if (r != null) android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { r.stopListening() } } }

    fun listen(pauseSeconds: Float? = null): Flow<SttEvent> =
        if (SpeechChoice.useInternal(context)) listenBuiltIn(pauseSeconds) else listenExternal(pauseSeconds)

    /** The recogniser built into Iris, mapped to the same events as an external one. */
    private fun listenBuiltIn(pauseSeconds: Float?): Flow<SttEvent> = kotlinx.coroutines.flow.flow {
        val t0 = android.os.SystemClock.elapsedRealtime()
        builtIn.listen(app.marmalade.stt.speech.ListenSurface.APPS, language = null, pauseSeconds = pauseSeconds, shortCommand = true).collect { e ->
            when (e) {
                app.marmalade.stt.speech.SttEvent.Listening -> emit(SttEvent.Listening)
                app.marmalade.stt.speech.SttEvent.Ready -> IrisLog.d("Speech", "built-in ready after ${android.os.SystemClock.elapsedRealtime() - t0} ms")
                is app.marmalade.stt.speech.SttEvent.Partial -> emit(SttEvent.Partial(e.text))
                is app.marmalade.stt.speech.SttEvent.Final -> emit(SttEvent.Final(e.text))
                app.marmalade.stt.speech.SttEvent.NoSpeech -> emit(SttEvent.NoSpeech)
                is app.marmalade.stt.speech.SttEvent.Error -> emit(SttEvent.Error(e.message))
                else -> Unit
            }
        }
    }

    private fun listenExternal(pauseSeconds: Float?): Flow<SttEvent> = callbackFlow {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        var rec: SpeechRecognizer? = null
        var attempts = 0
        var finished = false
        val t0 = android.os.SystemClock.elapsedRealtime()
        fun ms() = android.os.SystemClock.elapsedRealtime() - t0
        fun release() { runCatching { rec?.cancel() }; runCatching { rec?.destroy() }; if (current === rec) current = null; rec = null }
        fun end(event: SttEvent) { if (finished) return; finished = true; trySend(event); close() }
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
                    override fun onPartialResults(partial: Bundle?) { partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { trySend(SttEvent.Partial(it)) } }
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
        awaitClose { main.post { finished = true; release() } }
    }.flowOn(Dispatchers.Main)
}
