package com.anisync.android.presentation.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import app.iris.agent.host.LineEnd
import app.iris.voice.SpeechInput
import app.iris.voice.SttEvent
import androidx.lifecycle.viewModelScope
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** One line of the conversation. [fresh] is true only until its entrance animation has played. */
class Line(
    val id: Long, val speaker: Speaker, text: String, var fresh: Boolean = false,
    /** A result card shown under the bubble (song, shows, weather, opened app). */
    card: app.iris.assistant.ChatCard? = null,
    /** Not an answer but why the next line comes from the phone: small, without a bubble. */
    val notice: Boolean = false,
    /** When it was said; for an answer, when it was asked for. Only a screen reader names it. */
    val at: java.time.Instant = java.time.Instant.now(),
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
    /** The answer has been growing in [text] since the model began to write it: it does not type itself in once more. */
    var streamed by mutableStateOf(false)
        private set
    /** While [working] with some [text] there: something is being done again (an action, the next request), shown below the text. */
    var busy by mutableStateOf(true)
        private set

    /** Earlier texts of this answer, as far as they were read aloud: what was heard stays, each in a bubble of its own above [text]. */
    var said by mutableStateOf<List<String>>(emptyList())
        private set

    /** Shows what the model has written up to now, below what was [said] of its earlier texts. */
    fun grow(written: app.iris.agent.AgentText.State, said: List<String>) {
        streamed = true
        this.said = said
        text = app.iris.agent.PlainText.soFar(written.text)
        busy = written.working
    }

    /** The line becomes the answer, below what was [said] of texts it replaces. [sendAgain]: the user's words, when they got none. */
    fun finish(reply: app.iris.assistant.Reply, said: List<String>, sendAgain: String?) {
        status = null; working = false
        this.said = said
        text = shownOf(reply)
        card = reply.card; moreCards = reply.moreCards
        remedy = reply.remedy; unanswered = sendAgain
    }

    /** There will be no answer; only what was heard of it is left, and a card already on screen. */
    fun breakOff(said: List<String>) { status = null; working = false; text = ""; remedy = null; unanswered = null; this.said = said }

    companion object {
        /** What the bubble shows of [reply]. */
        fun shownOf(reply: app.iris.assistant.Reply): String =
            if (reply.quiet) "" else listOf(reply.before, reply.text).filter { it.isNotBlank() }.joinToString("\n\n")
    }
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
    /** Why the answer of [answerJob] ends, if it does. */
    private var answerEnd: LineEnd? = null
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
        endAnswer()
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
        speech.stop(); voice.stop(); endAnswer(); listenJob?.cancel()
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

    /** [covered]: the chat went out of sight. Otherwise the user did something that ends the answer. */
    fun pauseInteraction(covered: Boolean = false) {
        dismissSuggestions()
        listenJob?.cancel()
        endAnswer(covered)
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
        // what was heard before it failed stays
        if (line.said.isEmpty()) lines.remove(line) else line.breakOff(line.said)
        val typed = draft
        answer(text, repeated = true)
        draft = typed
    }

    private fun endAnswer(covered: Boolean = false) {
        answerEnd?.run { if (covered) covered() else byUser() }
        answerJob?.cancel()
    }

    private fun answer(text: String, selectedToken: String? = null, fromVoice: Boolean = false, repeated: Boolean = false): Job {
        lastInputWasVoice = fromVoice
        val clean = text.trim()
        if (clean.isEmpty()) return Job().also { it.complete() }
        voice.stop()
        endAnswer()
        lines.forEach { it.unanswered = null }
        if (selectedToken == null && !repeated) add(Speaker.USER, clean, fresh = true)
        val thinking = Line(nextId++, Speaker.IRIS, "", fresh = true).also { it.working = true }
        lines += thinking
        val askedAt = android.os.SystemClock.elapsedRealtime()
        draft = ""
        suggestions = emptyList()
        val end = LineEnd().also { answerEnd = it }
        answerJob = viewModelScope.launch(end) {
            // Something that is about to cover the conversation (an opened app) shows its card before the answer exists.
            val watcher = launch { assistant.progress.collect { c -> thinking.card = c; thinking.working = c == null } }
            val steps = launch { assistant.status.collect { thinking.status = it } }
            val written = app.iris.agent.AgentText()
            val aloud = voice.follow(written)
            val reading = launch { aloud.run() }
            // The model may write faster than the screen draws: one state per frame, always the newest.
            // A cancelled answer goes at once; the core may still finish an action before the turn itself returns.
            val turn = coroutineContext.job
            val writer = launch {
                try { aloud.shown.collect { if (it.now.part > 0) { thinking.grow(it.now, it.said); awaitFrame() } } } finally { if (turn.isCancelled) giveUp(thinking, aloud.heardSoFar()) }
            }
            val announcer = launch { assistant.announce.collect(aloud::announce) }
            val reply = try {
                if (selectedToken == null) assistant.respond(clean, window, written) else assistant.chooseSuggestion(selectedToken, window, written)
            } catch (e: CancellationException) {
                giveUp(thinking, aloud.heardSoFar()); throw e
            } catch (e: Exception) {
                app.iris.log.IrisLog.w("Assistant", "respond failed: ${e.javaClass.simpleName}")
                // Never the loading dots as an answer: they would stay in the conversation for good.
                app.iris.assistant.Reply(if (java.util.Locale.getDefault().language == "de") "Das hat gerade nicht geklappt." else "That did not work just now.", ok = false)
            }
            watcher.cancel(); announcer.cancel(); steps.cancel(); writer.cancel()
            // An instant local answer still shows the ring for a moment, so it reads like a conversation.
            if (!reply.quiet && !written.begun) try {
                kotlinx.coroutines.delay((MIN_THINKING_MS - (android.os.SystemClock.elapsedRealtime() - askedAt)).coerceAtLeast(0L))
            } catch (e: CancellationException) { assistant.unseen(reply); giveUp(thinking, aloud.heardSoFar()); throw e }
            // What is read goes on from what was already said of the answer.
            val said = aloud.end(reply.spoken ?: reply.text, Line.shownOf(reply), reply.spokenLanguage)
            // Why the phone answers stands above its answer, below what was heard of the model's.
            val heard = said.takeIf { reply.notice != null && it.isNotEmpty() }?.let { above -> Line(nextId++, Speaker.IRIS, "").also { it.breakOff(above) } }
            val notice = reply.notice?.let { Line(nextId++, Speaker.IRIS, it, fresh = true, notice = true) }
            lines.addAll(lines.indexOf(thinking).coerceAtLeast(0), listOfNotNull(heard, notice))
            val kept = if (heard == null) said else emptyList()
            // The working line itself becomes the reply: nothing is removed and added, so nothing can be left behind.
            if (reply.text.isNotBlank() || reply.card != null) {
                if (written.begun) thinking.grow(written.state.value, kept)
                thinking.finish(reply, kept, sendAgain = clean.takeIf { reply.retry && selectedToken == null })
            } else if (kept.isEmpty()) lines.remove(thinking) else thinking.breakOff(kept)
            suggestions = if (settings.clarificationClouds.value) reply.suggestions else emptyList()
            // The turn lasts until the last sentence is said: only then the microphone opens again.
            reading.join()
        }
        return answerJob!!
    }

    /**
     * The answer will not come any more, and what was written of it goes: the model does not know it either. The sentences the user has
     * [heard] stay, and so does a card already on screen, which says what was done (the app that was opened).
     */
    private fun giveUp(thinking: Line, heard: List<String>) {
        if (thinking.card == null && heard.isEmpty()) lines.remove(thinking) else thinking.breakOff(heard)
    }

    private companion object { const val MIN_THINKING_MS = 700L }

    fun add(speaker: Speaker, text: String, fresh: Boolean = true, card: app.iris.assistant.ChatCard? = null) {
        lines += Line(nextId++, speaker, text, fresh, card)
    }
}
