package app.iris.ui

import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.util.Locale
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowTextToSpeech

/** A speech engine that says one text after the other like a real one, each as long as the test wants. */
@Implements(TextToSpeech::class)
class FakeVoice : ShadowTextToSpeech() {
    private class Text(val id: String, val words: String)
    private var sounding: Text? = null
    private val queue = ArrayDeque<Text>()

    /** What was to be heard, at least in its beginning, in order. */
    val heard = mutableListOf<String>()
    /** What is being said now. */
    val now: String? get() = sounding?.words
    /** What was given to the engine and has not begun. */
    val next: List<String> get() = queue.map { it.words }

    /** The engine is loaded, or is not there at all. */
    fun loads(works: Boolean = true) { onInitListener.onInit(if (works) TextToSpeech.SUCCESS else TextToSpeech.ERROR) }

    /** What is being said comes to its end. */
    fun finishes() { val done = sounding ?: error("silent"); sounding = null; utteranceProgressListener.onDone(done.id); begin() }

    private fun begin() {
        if (sounding != null) return
        val text = queue.removeFirstOrNull() ?: return
        sounding = text; heard += text.words
        utteranceProgressListener.onStart(text.id)
    }

    @Implementation override fun setLanguage(loc: Locale): Int = TextToSpeech.LANG_AVAILABLE

    @Implementation override fun speak(text: CharSequence, queueMode: Int, params: Bundle?, utteranceId: String): Int {
        if (queueMode == TextToSpeech.QUEUE_FLUSH) stop()
        queue += Text(utteranceId, text.toString()); begin()
        return TextToSpeech.SUCCESS
    }

    @Implementation override fun stop(): Int {
        val gone = listOfNotNull(sounding) + queue
        sounding = null; queue.clear()
        gone.forEach { utteranceProgressListener?.onStop(it.id, true) }
        return TextToSpeech.SUCCESS
    }

    companion object {
        val last: FakeVoice? get() = ShadowTextToSpeech.getLastTextToSpeechInstance()?.let { Shadow.extract(it) }
    }
}
