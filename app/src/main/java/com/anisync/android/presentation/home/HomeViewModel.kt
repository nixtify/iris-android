package com.anisync.android.presentation.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import app.iris.voice.SpeechInput
import app.iris.voice.SttEvent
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
    /** Not an answer but why the next line comes from the phone: small, without a bubble. */
    val notice: Boolean = false,
) {
    var text by mutableStateOf(text)
    var card by mutableStateOf(card)
    /** Further cards of an answer about several things. */
    var moreCards by mutableStateOf<List<app.iris.assistant.ChatCard>>(emptyList())
    /** True while the answer is being made; the line then shows what is happening and becomes the reply itself. */
    var working by mutableStateOf(false)
    var status by mutableStateOf<String?>(null)
    /** Where the user can fix what kept the model from answering. */
    var remedy by mutableStateOf<app.iris.assistant.Remedy?>(null)
    /** The user's words that got no answer, to be sent again with a tap; only the newest line offers it. */
    var unanswered by mutableStateOf<String?>(null)
}

/**
 * Holds the conversation and the unsent draft, so opening Settings and coming back no longer
 * throws them away (the Home composable leaves composition while Settings is on top).
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val speech: SpeechInput,
    private val assistant: app.iris.assistant.Assistant,
    private val voice: app.iris.assistant.VoiceOutput,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val settings: com.anisync.android.data.AppSettings,
) : ViewModel() {
    private val focus = app.iris.voice.ListenFocus(appContext)
    /** Tells the assistant, which the chat and the assistant window share, which of them speaks. */
    private val window = Any()
    private var answerJob: Job? = null
    private val _listening = MutableStateFlow(false)
    /** True for the whole voice conversation: listening, thinking, speaking. The input bar is locked meanwhile. */
    private val _voiceSession = MutableStateFlow(false)
    val voiceSession: StateFlow<Boolean> = _voiceSession
    val listening: StateFlow<Boolean> = _listening
    private var listenJob: Job? = null
    private var lastInputWasVoice = false
    private var voiceErrorHandler: ((ListenProblem) -> Unit)? = null

    /** Why a listen attempt did not produce text; the screen words it. */
    sealed interface ListenProblem {
        /** No speech recognition service on the phone. */
        data object NoRecognizer : ListenProblem
        data object NoSpeech : ListenProblem
        data class Failed(val message: String) : ListenProblem
    }

    /** Opens an app or website from a card. */
    fun launch(pkg: String?, url: String?): Boolean = assistant.launch(pkg, url)

    /** Opens the dialer with a chosen contact's number. */
    fun dial(number: String): Boolean = assistant.contacts.dial(number)

    /** What the recogniser has understood so far in voice mode; shown in the input bar, not editable. */
    private val _heard = MutableStateFlow("")
    val heard: StateFlow<String> = _heard

    /**
     * Tap on the microphone = voice mode, separate from typing. Iris listens, shows what she understands in the
     * bar, sends it by herself when you stop talking, answers out loud, and, if she asked something back, listens
     * again for the answer. Tapping again ends it. Typing and sending by hand stay untouched.
     */
    fun toggleListening(onProblem: (ListenProblem) -> Unit) {
        voiceErrorHandler = onProblem
        dismissSuggestions()
        if (_listening.value) {
            // Tapping while she listens ends the voice conversation.
            stopVoice()
            return
        }
        if (!speech.isReady()) {
            onProblem(ListenProblem.NoRecognizer)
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

    /** The words captured when "send now" was pressed; read once when the recogniser has stopped, so late callbacks cannot send twice. */
    @Volatile private var sendNowText: String? = null

    /**
     * Ends the current listening turn now and sends what has been understood so far, for noisy places where the pause
     * detection never fires. The recogniser is asked to finish (its final text wins); if it only had partial words, those are
     * sent. Nothing is sent when nothing was understood, and pressing again while the send is pending does nothing.
     */
    fun sendNow() {
        if (!_listening.value || sendNowText != null) return
        val words = _heard.value.trim()
        if (words.isEmpty()) return
        sendNowText = words
        speech.stop()
    }

    private fun stopVoice() {
        speech.stop(); voice.stop(); answerJob?.cancel(); listenJob?.cancel()
        // Ending the voice conversation while Iris waited for an answer dismisses that question (timers and entries stay).
        assistant.cancelOpenQuestion(window)
        _voiceSession.value = false
    }

    private suspend fun runVoice(onProblem: (ListenProblem) -> Unit) {
        try {
            var again = true
            while (again) {
                again = false
                _voiceSession.value = true
                app.iris.log.IrisLog.d("Speech", "listen start")
                var finalText: String? = null
                var partials = 0 // for the log only: tells a missing preview (no partials) from a lost one
                sendNowText = null
                try {
                    // Other audio pauses while Iris listens; the bar shows a dot until the first words arrive.
                    focus.take(); _heard.value = ""
                    speech.listen(pauseSeconds = app.iris.voice.ListenEnvironment.pauseSeconds(appContext)).collect { event ->
                        when (event) {
                            SttEvent.Listening -> _listening.value = true
                            is SttEvent.Partial -> { partials++; _heard.value = event.text }
                            is SttEvent.Final -> {
                                if (event.text.isNotBlank()) { finalText = event.text; _heard.value = event.text } // shown even when the engine sent no partials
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
                    focus.give()
                    // "Send now": the final text if the engine delivered one, else the words that were on screen.
                    if (finalText == null) finalText = sendNowText
                    sendNowText = null
                    _listening.value = false
                    _heard.value = ""
                    _voiceSession.value = false // the bar is free again while she thinks and speaks
                    app.iris.log.IrisLog.d("Speech", "listen end partials=$partials final=${finalText != null}")
                }
                finalText?.let { text ->
                    // Send by itself and wait for the whole answer (and its spoken form) before deciding what next.
                    answer(text, fromVoice = true).join()
                    again = assistant.awaitingAnswer && suggestions.isEmpty()
                }
            }
        } finally {
            _voiceSession.value = false
        }
    }

    fun pauseInteraction() {
        dismissSuggestions()
        listenJob?.cancel()
        answerJob?.cancel()
        speech.stop()
        voice.stop()
        _listening.value = false
        _voiceSession.value = false
    }

    /** The conversation leaves the screen for good: a question nobody can see any more must not be answered by the next "ok". */
    override fun onCleared() { pauseInteraction(); assistant.cancelOpenQuestion(window) }

    private val _glance = MutableStateFlow<app.iris.skills.Glance?>(null)
    /** Today at a glance, shown as the big card above the conversation. */
    val glance: StateFlow<app.iris.skills.Glance?> = _glance
    fun refreshGlance() { viewModelScope.launch { _glance.value = runCatching { assistant.glance() }.getOrNull() } }

    // A new forecast from Breezy Weather refreshes the visible overview without leaving and re-entering the app.
    init { viewModelScope.launch { org.stypox.dicio.iris.weather.WeatherStore.changes(appContext).collect { refreshGlance() } } }

    init { viewModelScope.launch { runCatching { voice.warmUp() } }; assistant.warmUpNlu(); refreshGlance() }

    /** Readings of the last sentence Iris was not sure about; shown as one thought cloud until one is tapped or the next line is sent. */
    var suggestions by mutableStateOf<List<app.iris.assistant.Clarifier.Offer>>(emptyList())
        private set
    fun dismissSuggestions() { suggestions = emptyList(); assistant.dismissSuggestions() }
    fun chooseSuggestion(offer: app.iris.assistant.Clarifier.Offer) {
        val resumeVoice = lastInputWasVoice
        listenJob?.cancel()
        val picked = answer(offer.text, offer.token, resumeVoice)
        if (resumeVoice) listenJob = viewModelScope.launch {
            picked.join()
            if (assistant.awaitingAnswer && suggestions.isEmpty()) voiceErrorHandler?.let { runVoice(it) }
        }
    }
    init { viewModelScope.launch { settings.clarificationClouds.collect { if (!it) dismissSuggestions() } } }

    /** A place in the app that was asked for: a library tab, the settings of the online AI, or just the conversation. */
    data class AppLink(val kind: app.iris.local.EntryKind?, val aiSettings: Boolean = false)

    /**
     * Set by a shortcut, a library button or a card. Home navigates there; the assistant window opens the app there
     * and closes itself, so nothing is stacked on top of another app.
     */
    var appLink by mutableStateOf<AppLink?>(null)

    fun openLibrary(kind: app.iris.local.EntryKind) { appLink = AppLink(kind) }

    fun openRemedy(remedy: app.iris.assistant.Remedy) {
        pauseInteraction()
        appLink = when (remedy) { app.iris.assistant.Remedy.AI_SETTINGS -> AppLink(null, aiSettings = true) }
    }

    fun openShortcut(target: MicShortcut) {
        pauseInteraction()
        appLink = AppLink(when (target) {
            MicShortcut.TIMER -> app.iris.local.EntryKind.TIMER
            MicShortcut.REMINDER -> app.iris.local.EntryKind.REMINDER
            MicShortcut.LIST -> app.iris.local.EntryKind.LIST_ITEM
            MicShortcut.NOTE -> app.iris.local.EntryKind.NOTE
            MicShortcut.CHAT, MicShortcut.APP -> null
        })
    }
    val awaitingAnswer: Boolean get() = assistant.awaitingAnswer
    fun replanLocalEntries() { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { app.iris.local.ReminderScheduler(appContext).replan() } }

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

    /** Sends the words of [line], which got no answer, once more. They already stand in the conversation. */
    fun sendAgain(line: Line) {
        val text = line.unanswered ?: return
        listenJob?.cancel()
        lines.remove(line)
        val typed = draft
        answer(text, repeated = true)
        draft = typed
    }

    private fun answer(text: String, selectedToken: String? = null, fromVoice: Boolean = false, repeated: Boolean = false): Job {
        lastInputWasVoice = fromVoice
        val clean = text.trim()
        if (clean.isEmpty()) return Job().also { it.complete() }
        voice.stop()
        answerJob?.cancel()
        lines.forEach { it.unanswered = null }
        if (selectedToken == null && !repeated) add(Speaker.USER, clean, fresh = true)
        val thinking = Line(nextId++, Speaker.IRIS, "", fresh = true).also { it.working = true }
        lines += thinking
        val askedAt = android.os.SystemClock.elapsedRealtime()
        draft = ""
        suggestions = emptyList()
        answerJob = viewModelScope.launch {
            // Something that is about to cover the conversation (an opened app) shows its card before the answer exists.
            val watcher = launch { assistant.progress.collect { c -> thinking.card = c; thinking.working = c == null } }
            val steps = launch { assistant.status.collect { thinking.status = it } }
            val announcer = launch { assistant.announce.collect { line -> voice.speak(line, null) } }
            val reply = try {
                if (selectedToken == null) assistant.respond(clean, window) else assistant.chooseSuggestion(selectedToken, window)
            } catch (e: CancellationException) {
                giveUp(thinking); throw e
            } catch (e: Exception) {
                app.iris.log.IrisLog.w("Assistant", "respond failed: ${e.javaClass.simpleName}")
                // Never the loading dots as an answer: they would stay in the conversation for good.
                app.iris.assistant.Reply(if (java.util.Locale.getDefault().language == "de") "Das hat gerade nicht geklappt." else "That did not work just now.", ok = false)
            }
            watcher.cancel(); announcer.cancel(); steps.cancel()
            // An instant local answer still shows the working bubble for a moment, so it reads like a conversation.
            if (!reply.quiet) try {
                kotlinx.coroutines.delay((MIN_THINKING_MS - (android.os.SystemClock.elapsedRealtime() - askedAt)).coerceAtLeast(0L))
            } catch (e: CancellationException) { giveUp(thinking); throw e }
            reply.notice?.let { lines.add(lines.indexOf(thinking).coerceAtLeast(0), Line(nextId++, Speaker.IRIS, it, fresh = true, notice = true)) }
            // The working bubble itself becomes the reply: nothing is removed and added, so nothing can be left behind.
            if (reply.text.isNotBlank() || reply.card != null) {
                thinking.status = null; thinking.working = false
                thinking.text = if (reply.quiet) "" else reply.text
                thinking.card = reply.card; thinking.moreCards = reply.moreCards
                thinking.remedy = reply.remedy; thinking.unanswered = clean.takeIf { reply.retry && selectedToken == null }
            } else lines.remove(thinking)
            suggestions = if (settings.clarificationClouds.value) reply.suggestions else emptyList()
            (reply.spoken ?: reply.text).takeIf { it.isNotBlank() }?.let { voice.speak(it, reply.spokenLanguage) }
        }
        return answerJob!!
    }

    /** The answer will not come any more. A card already on screen says what was done and stays (the app that was opened); an empty bubble goes. */
    private fun giveUp(thinking: Line) {
        if (thinking.card == null) lines.remove(thinking) else { thinking.working = false; thinking.status = null }
    }

    private companion object { const val MIN_THINKING_MS = 700L }

    fun add(speaker: Speaker, text: String, fresh: Boolean = true, card: app.iris.assistant.ChatCard? = null) {
        lines += Line(nextId++, speaker, text, fresh, card)
    }
}
