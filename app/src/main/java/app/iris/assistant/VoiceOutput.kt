package app.iris.assistant

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.iris.agent.AgentText
import app.iris.log.IrisLog
import app.iris.voice.SpeechChoice
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

    private val loading = Mutex()

    /** One at a time: a first answer that comes while the engine still loads waits for that one instead of loading a second. */
    private suspend fun engine(): TextToSpeech? = loading.withLock {
        val wanted = SpeechChoice.engine(context)
        tts?.let { if (enginePackage == wanted) return@withLock it else { runCatching { it.shutdown() }; tts = null } }
        suspendCancellableCoroutine<TextToSpeech?> { cont ->
            var created: TextToSpeech? = null
            created = TextToSpeech(context, { status ->
                val t = created
                if (status == TextToSpeech.SUCCESS && t != null && cont.isActive) { t.setOnUtteranceProgressListener(progress); tts = t; enginePackage = wanted; cont.resume(t) }
                else { runCatching { t?.shutdown() }; if (cont.isActive) cont.resume(null) }
            }, wanted)
            cont.invokeOnCancellation { runCatching { created?.shutdown() } }
        }
    }

    /** Loads the engine before the first reply, so the first answer is not spoken late. */
    suspend fun warmUp() { abbreviations.size; engine()?.let { runCatching { it.setLanguage(Locale.getDefault()) } } }

    /** A text that was given to the engine. */
    class Utterance internal constructor() {
        /** The first sound of it was heard. */
        @Volatile var started = false
            internal set
        internal val over = CompletableDeferred<Boolean>()
        /** It was spoken, broke off or was stopped. */
        val ended: Boolean get() = over.isCompleted
    }

    /** What is read out for one turn, one text after the other. Another turn or [stop] ends it for good. */
    inner class Reading internal constructor() {
        private var engine: TextToSpeech? = null
        private var language: String? = null
        private var languageSet = false
        val current: Boolean get() = reading === this

        /** Waits for the engine; false when there is none that works. */
        suspend fun ready(): Boolean {
            engine = engine() ?: return false
            return true
        }

        /** Puts [text] behind what is already being said. Null when it cannot be spoken. [changed] runs, on any thread, when it starts and ends. */
        fun say(text: String, language: String? = null, listed: Boolean = false, changed: (Utterance) -> Unit = {}): Utterance? {
            val t = engine?.takeIf { current } ?: return null
            if (!languageSet || language != this.language) {
                val status = runCatching { t.setLanguage(if (language != null) Locale.forLanguageTag(language) else Locale.getDefault()) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                if (status < 0) return null
                t.setSpeechRate(SpeechChoice.rate(context))
                this.language = language; languageSet = true
            }
            // The screen keeps the written form; the voice gets rooms, dates, times and abbreviations spelled out.
            val spoken = SpokenText.prepare(text, language, listed).ifBlank { text }
            val utterance = Utterance()
            val id = "iris-${ids.incrementAndGet()}"
            utterance.over.invokeOnCompletion { underway.remove(id); changed(utterance) }
            underway[id] = utterance to changed
            if (runCatching { t.speak(spoken, TextToSpeech.QUEUE_ADD, null, id) }.getOrNull() == TextToSpeech.SUCCESS) return utterance
            utterance.over.complete(false)
            return null
        }

        /** Falls silent, unless another turn has the voice by now. */
        fun stop() { if (current) this@VoiceOutput.stop() }
    }

    @Volatile private var reading: Reading? = null
    private val ids = AtomicLong()
    private val underway = ConcurrentHashMap<String, Pair<Utterance, (Utterance) -> Unit>>()

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) { underway[utteranceId]?.let { (utterance, changed) -> utterance.started = true; changed(utterance) } }
        override fun onDone(utteranceId: String?) = end(utteranceId, true)
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = end(utteranceId, false)
        override fun onError(utteranceId: String?, errorCode: Int) { IrisLog.w("Voice", "speech error code=$errorCode"); end(utteranceId, false) }
        override fun onStop(utteranceId: String?, interrupted: Boolean) = end(utteranceId, false)
        private fun end(id: String?, spoken: Boolean) { underway[id]?.first?.over?.complete(spoken) }
    }

    /** A new turn has the voice: what is still being said stops, and nothing of an older turn is said any more. */
    fun begin(): Reading { stop(); return Reading().also { reading = it } }

    private val abbreviations by lazy { Sentences.abbreviations { context.assets.open(it) } }

    /** A new turn whose answer is read while it grows in [written]. */
    fun follow(written: AgentText): LiveReading { val mine = begin(); return LiveReading({ mine }, ::begin, written, abbreviations) }

    /** The same for an answer that comes beside another one: the voice goes on with that until [mayRead] says yes or, for one that is only shown, no. */
    fun followLater(written: AgentText, mayRead: suspend () -> Boolean) = LiveReading({ if (mayRead()) begin() else null }, ::begin, written, abbreviations)

    /** Says [text] in place of anything else and waits until it is said; false when it was not. */
    suspend fun speak(text: String, language: String? = null): Boolean {
        if (text.isBlank()) return false
        val mine = begin()
        try {
            if (!mine.ready()) return false
            return mine.say(text, language)?.over?.await() ?: false
        } catch (e: CancellationException) { mine.stop(); throw e }
    }

    fun stop() {
        reading = null
        runCatching { tts?.stop() }
        underway.values.forEach { (utterance, _) -> utterance.over.complete(false) }
    }
}
