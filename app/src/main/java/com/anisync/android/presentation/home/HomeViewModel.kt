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
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** One line of the conversation. [fresh] is true only until its entrance animation has played. */
class Line(
    val id: Long, val speaker: Speaker, text: String, var fresh: Boolean = false,
    /** A result card shown under the bubble (song, shows, weather, opened app). */
    card: app.iris.assistant.ChatCard? = null,
) {
    var text by mutableStateOf(text)
    var card by mutableStateOf(card)
}

/**
 * Holds the conversation and the unsent draft, so opening Settings and coming back no longer
 * throws them away (the Home composable leaves composition while Settings is on top).
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val speech: SpeechEngineManager,
    private val assistant: app.iris.assistant.Assistant,
    private val voice: app.iris.assistant.VoiceOutput,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
) : ViewModel() {
    private val focus = app.iris.voice.ListenFocus(appContext)
    private var answerJob: Job? = null
    private val _listening = MutableStateFlow(false)
    /** True for the whole voice conversation: listening, thinking, speaking. The input bar is locked meanwhile. */
    private val _voiceSession = MutableStateFlow(false)
    val voiceSession: StateFlow<Boolean> = _voiceSession
    val listening: StateFlow<Boolean> = _listening
    private var listenJob: Job? = null
    private var activeVoiceTurn: app.iris.voice.VoiceTurnCapture? = null
    private val _forceSending=MutableStateFlow(false)
    val forceSending:StateFlow<Boolean> = _forceSending

    /** Finish the current utterance without waiting for VAD. Do NOT cancel the flow: stop() flushes its final decode. */
    fun forceSend() {
        val turn=activeVoiceTurn ?: return
        if(!_voiceSession.value || !_listening.value || !turn.requestForceSend()) return
        _forceSending.value=true
        speech.stop()
    }

    /** Why a listen attempt did not produce text; the screen words it. */
    sealed interface ListenProblem {
        data object NoModel : ListenProblem
        data object NoSpeech : ListenProblem
        data class Failed(val message: String) : ListenProblem
    }

    /** Opens an app or website from a card. */
    fun launch(pkg: String?, url: String?): Boolean = assistant.launch(pkg, url)

    /** Shows the lyrics the provider sent with a recognised song, as a card. */
    fun showLyrics(track: org.stypox.dicio.iris.music.RecognizedTrack) {
        val text = track.lyrics ?: return
        add(Speaker.IRIS, "", fresh = true, card = app.iris.assistant.ChatCard.Lyrics(track.title, track.artist.orEmpty(), track.cover, text))
    }

    /** Opens the dialer with a chosen contact's number. */
    fun dial(number: String): Boolean = assistant.contacts.dial(number)

    /** Opens a music app's search for a recognised track. */
    fun openTrack(track: org.stypox.dicio.iris.music.RecognizedTrack, destination: org.stypox.dicio.iris.music.MusicDestination): Boolean =
        assistant.songs.openIn(track, destination)

    /** What the recogniser has understood so far in voice mode; shown in the input bar, not editable. */
    private val _heard = MutableStateFlow("")
    val heard: StateFlow<String> = _heard

    /**
     * Tap on the microphone = voice mode, separate from typing. Iris listens, shows what she understands in the
     * bar, sends it by herself when you stop talking, answers out loud, and, if she asked something back, listens
     * again for the answer. Tapping again ends it. Typing and sending by hand stay untouched.
     */
    fun toggleListening(onProblem: (ListenProblem) -> Unit) {
        if (_listening.value) {
            // Tapping while she listens ends the voice conversation.
            stopVoice()
            return
        }
        if (!speech.isReady()) {
            onProblem(ListenProblem.NoModel)
            return
        }
        // Tapping while she thinks or speaks: cut the answer off and listen right away (no second tap needed).
        val previous = listenJob
        answerJob?.cancel()
        voice.stop()
        // Voice mode has priority over typing: whatever was typed is dropped.
        draft = ""
        listenJob = viewModelScope.launch {
            previous?.cancelAndJoin()
            runVoice(onProblem)
        }
    }

    private fun stopVoice() {
        activeVoiceTurn?.cancel()
        speech.stop(); voice.stop(); answerJob?.cancel(); listenJob?.cancel()
        _voiceSession.value = false
    }

    private suspend fun runVoice(onProblem: (ListenProblem) -> Unit) {
        try {
            var again = true
            while (again) {
                again = false
                _voiceSession.value = true
                app.iris.log.IrisLog.d("Speech", "listen start")
                val turn=app.iris.voice.VoiceTurnCapture()
                activeVoiceTurn=turn
                _forceSending.value=false
                try {
                    // Other audio pauses while Iris listens; the bar shows a dot until the first words arrive (the first start loads the model).
                    focus.take(); _heard.value = "…"
                    speech.listen(ListenSurface.APPS, language = null, pauseSeconds = app.iris.voice.ListenEnvironment.pauseSeconds(appContext), shortCommand = true).collect { event ->
                        when (event) {
                            SttEvent.Listening -> _listening.value = true
                            is SttEvent.Partial -> { turn.recordPartial(event.text); if(!_forceSending.value) _heard.value = event.text }
                            is SttEvent.Final -> {
                                turn.recordFinal(event.text)
                                speech.stop()
                            }
                            SttEvent.NoSpeech -> if(!turn.hasForcedFallback()) onProblem(ListenProblem.NoSpeech)
                            is SttEvent.Error -> if(!turn.hasForcedFallback()) onProblem(ListenProblem.Failed(event.message))
                            else -> Unit
                        }
                    }
                } catch (e: CancellationException) {
                    turn.cancel(); throw e
                } catch (e: Exception) {
                    if(!turn.hasForcedFallback()) onProblem(ListenProblem.Failed(e.message ?: e.javaClass.simpleName))
                } finally {
                    speech.stop()
                    if(activeVoiceTurn===turn) activeVoiceTurn=null
                    _forceSending.value=false
                    focus.give()
                    _listening.value = false
                    _heard.value = ""
                    _voiceSession.value = false // the bar is free again while she thinks and speaks
                    app.iris.log.IrisLog.d("Speech", "listen end")
                }
                turn.finish()?.let { text ->
                    // Send by itself and wait for the whole answer (and its spoken form) before deciding what next.
                    answer(text).join()
                    again = assistant.awaitingAnswer
                }
            }
        } finally {
            _voiceSession.value = false
        }
    }

    fun pauseInteraction() {
        activeVoiceTurn?.cancel()
        _forceSending.value=false
        listenJob?.cancel()
        answerJob?.cancel()
        speech.stop()
        voice.stop()
        _listening.value = false
        _voiceSession.value = false
    }

    override fun onCleared() { pauseInteraction() }

    private val _glance = MutableStateFlow<app.iris.skills.Glance?>(null)
    /** Today at a glance, shown as the big card above the conversation. */
    val glance: StateFlow<app.iris.skills.Glance?> = _glance
    fun refreshGlance() { viewModelScope.launch { _glance.value = runCatching { assistant.glance() }.getOrNull() } }

    init { viewModelScope.launch { runCatching { voice.warmUp() } }; viewModelScope.launch { runCatching { speech.warmUp() } }; assistant.warmUpNlu(); refreshGlance() }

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
        // Sending by hand takes over from a running voice conversation (she stops talking, no re-listen).
        listenJob?.cancel()
        answer(text)
    }

    private fun answer(text: String): Job {
        val clean = text.trim()
        if (clean.isEmpty()) return Job().also { it.complete() }
        voice.stop()
        answerJob?.cancel()
        add(Speaker.USER, clean, fresh = true)
        val thinking = Line(nextId++, Speaker.IRIS, "…", fresh = true)
        lines += thinking
        val askedAt = android.os.SystemClock.elapsedRealtime()
        draft = ""
        answerJob = viewModelScope.launch {
            // A long task (listening to a song) shows its own card while the answer is being made.
            val watcher = launch { assistant.progress.collect { c -> thinking.card = c; thinking.text = if (c == null) "…" else "" } }
            val announcer = launch { assistant.announce.collect { line -> voice.speak(line, null) } }
            val reply = try {
                assistant.respond(clean)
            } catch (e: CancellationException) {
                lines.remove(thinking); throw e
            } catch (e: Exception) {
                app.iris.log.IrisLog.w("Assistant", "respond failed: ${e.javaClass.simpleName}")
                app.iris.assistant.Reply("…", ok = false)
            }
            watcher.cancel(); announcer.cancel()
            // An instant local answer still shows the loading bubble for a moment, so it reads like a conversation.
            if (!reply.quiet) kotlinx.coroutines.delay((MIN_THINKING_MS - (android.os.SystemClock.elapsedRealtime() - askedAt)).coerceAtLeast(0L))
            lines.remove(thinking)
            add(Speaker.IRIS, if (reply.quiet) "" else reply.text, fresh = true, card = reply.card)
            (reply.spoken ?: reply.text).takeIf { it.isNotBlank() }?.let { voice.speak(it, reply.spokenLanguage) }
        }
        return answerJob!!
    }

    private companion object { const val MIN_THINKING_MS = 700L }

    fun add(speaker: Speaker, text: String, fresh: Boolean = true, card: app.iris.assistant.ChatCard? = null) {
        lines += Line(nextId++, speaker, text, fresh, card)
    }
}
