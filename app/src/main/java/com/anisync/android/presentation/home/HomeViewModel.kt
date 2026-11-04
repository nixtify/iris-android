package com.anisync.android.presentation.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import app.marmalade.stt.speech.ListenSurface
import app.marmalade.stt.speech.SpeechEngineManager
import app.marmalade.stt.speech.SttEvent
import androidx.lifecycle.viewModelScope
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** One line of the conversation. [fresh] is true only until its entrance animation has played. */
class Line(
    val id: Long, val speaker: Speaker, val text: String, var fresh: Boolean = false,
    /** A recognised song, shown as a result card under the bubble. */
    val track: org.stypox.dicio.iris.music.RecognizedTrack? = null,
    val trackSource: String? = null,
)

/**
 * Holds the conversation and the unsent draft, so opening Settings and coming back no longer
 * throws them away (the Home composable leaves composition while Settings is on top).
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val speech: SpeechEngineManager,
    private val assistant: app.iris.assistant.Assistant,
    private val voice: app.iris.assistant.VoiceOutput,
) : ViewModel() {
    private var answerJob: Job? = null
    private val _listening = MutableStateFlow(false)
    val listening: StateFlow<Boolean> = _listening
    private var listenJob: Job? = null

    /** Why a listen attempt did not produce text; the screen words it. */
    sealed interface ListenProblem {
        data object NoModel : ListenProblem
        data object NoSpeech : ListenProblem
        data class Failed(val message: String) : ListenProblem
    }

    /**
     * Tap on the microphone. Starts listening, or stops if it already is. What is heard goes into the
     * input bar ([draft]) as it arrives; nothing is sent until the user presses send.
     */
    /** Opens a music app's search for a recognised track. */
    fun openTrack(track: org.stypox.dicio.iris.music.RecognizedTrack, destination: org.stypox.dicio.iris.music.MusicDestination): Boolean =
        assistant.songs.openIn(track, destination)

    fun toggleListening(onProblem: (ListenProblem) -> Unit) {
        if (listenJob?.isActive == true) {
            speech.stop()
            return
        }
        if (!speech.isReady()) {
            onProblem(ListenProblem.NoModel)
            return
        }
        val before = draft.trim()
        fun merged(heard: String) = if (before.isEmpty()) heard else "$before $heard"
        listenJob = viewModelScope.launch {
            app.iris.log.IrisLog.d("Speech", "listen start")
            try {
                speech.listen(ListenSurface.APPS, language = null, shortCommand = true).collect { event ->
                    when (event) {
                        SttEvent.Listening -> _listening.value = true
                        is SttEvent.Partial -> draft = merged(event.text)
                        is SttEvent.Final -> {
                            if (event.text.isNotBlank()) draft = merged(event.text)
                            speech.stop()
                        }
                        SttEvent.NoSpeech -> onProblem(ListenProblem.NoSpeech)
                        is SttEvent.Error -> onProblem(ListenProblem.Failed(event.message))
                        else -> Unit
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onProblem(ListenProblem.Failed(e.message ?: e.javaClass.simpleName))
            } finally {
                _listening.value = false
                app.iris.log.IrisLog.d("Speech", "listen end")
            }
        }
    }

    override fun onCleared() {
        speech.stop()
    }

    val lines = mutableStateListOf<Line>()
    var draft by mutableStateOf("")
    private var nextId = 0L
    private var welcomed = false

    fun ensureWelcome(text: String) {
        if (welcomed) return
        welcomed = true
        lines += Line(nextId++, Speaker.SYSTEM, text, fresh = true)
    }

    /** The user pressed send: show the line, let the assistant answer, then speak the answer if a voice is set up. */
    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        voice.stop()
        answerJob?.cancel()
        add(Speaker.USER, clean, fresh = true)
        val thinking = Line(nextId++, Speaker.IRIS, "…")
        lines += thinking
        draft = ""
        answerJob = viewModelScope.launch {
            val reply = try {
                assistant.respond(clean)
            } catch (e: CancellationException) {
                lines.remove(thinking); throw e
            } catch (e: Exception) {
                app.iris.log.IrisLog.w("Assistant", "respond failed: ${e.javaClass.simpleName}")
                app.iris.assistant.Reply("…", ok = false)
            }
            lines.remove(thinking)
            add(Speaker.IRIS, reply.text, fresh = true, track = reply.track, trackSource = reply.trackSource)
            voice.speak(reply.text)
        }
    }

    fun add(speaker: Speaker, text: String, fresh: Boolean = true, track: org.stypox.dicio.iris.music.RecognizedTrack? = null, trackSource: String? = null) {
        lines += Line(nextId++, speaker, text, fresh, track, trackSource)
    }
}
