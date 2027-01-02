package com.anisync.android.presentation.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import app.iris.ui.chat.Answers
import app.iris.ui.preview.PanelQuestion
import app.iris.voice.SpeechInput
import app.iris.voice.SttEvent
import app.iris.voice.conversation.Conversation
import androidx.lifecycle.viewModelScope
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    history: app.iris.history.ChatHistory = app.iris.history.NoHistory,
    private val topics: app.iris.history.Topics = app.iris.history.NoTopics,
) : ViewModel() {
    private val focus = app.iris.voice.ListenFocus(appContext, lost = ::giveWay, interrupted = ::hold, back = ::release)
    /** A conversation without hands: started once, Iris listens again after every answer. */
    val conversation = Conversation({ appContext.resources.getStringArray(com.anisync.android.R.array.conversation_farewells).toList() }, android.os.SystemClock::elapsedRealtime)
    /** Tells the assistant, which the chat and the assistant window share, which of them speaks. */
    private val window = Any()
    private val answers = Answers(viewModelScope, assistant, voice, window) { settings.clarificationClouds.value }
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
     * again for the answer. Tapping again ends it. Typing and sending by hand stay untouched. While Iris works, the tap only ends her
     * reading: the work goes on, and what is said belongs to it.
     */
    fun toggleListening(onProblem: (ListenProblem) -> Unit) {
        voiceErrorHandler = onProblem
        answers.newDoing()
        dismissSuggestions()
        // In a conversation the microphone button mutes and unmutes; only its own button (or a goodbye) ends it.
        if (conversation.isOn && (_listening.value || _voiceSession.value)) {
            mute()
            return
        }
        if (_listening.value) {
            // Tapping while she listens ends the voice conversation.
            stopVoice()
            return
        }
        if (!speech.isReady()) {
            endTalk()
            onProblem(ListenProblem.NoRecognizer)
            return
        }
        // Tapping while she thinks or speaks: she falls silent and listens right away (no second tap needed).
        val previous = listenJob
        if (!answers.working) answers.end()
        answers.silence()
        conversation.unmute()
        // a tap while something else speaks: the user wants to speak anyway, with the focus asked for anew
        if (conversation.isHeld) { conversation.release(); focus.give() }
        // Voice mode has priority over typing: whatever was typed is dropped.
        draft = ""
        listenJob = viewModelScope.launch {
            previous?.cancelAndJoin()
            runVoice(onProblem)
        }
    }

    /** The button beside the empty text field: from now on Iris listens again after every answer. */
    fun startConversation(onProblem: (ListenProblem) -> Unit) {
        conversation.start()
        toggleListening(onProblem)
    }

    /** ✕: she is silent from here on, also about what she is still at. What changes something is finished; the stop button ends that. */
    fun endConversation() { answers.newDoing(); stopVoice(); answers.silence() }

    /** What was half said is dropped; the conversation and a question she asked stay. */
    private fun mute() {
        conversation.mute()
        closeMicrophone()
        answers.speakAgain()
        focus.give()
        _heard.value = ""
    }

    private fun endTalk() {
        conversation.end()
        focus.give()
    }

    /** Listens for what comes next, unless that is already under way or has to wait. */
    private fun listenAgain() {
        val problem = voiceErrorHandler ?: return
        if (conversation.isTicking || conversation.isMuted || conversation.isHeld || listenJob?.isActive == true) return
        val previous = listenJob
        // a listening that was just cancelled clears its state first, or it would clear that of the new one
        listenJob = viewModelScope.launch { previous?.join(); runVoice(problem) }
    }

    /** A call, an alarm or navigation speaks: nothing of it may arrive as a request. */
    private fun hold() {
        if (!conversation.isOn) return
        conversation.hold()
        if (_listening.value || _voiceSession.value) closeMicrophone()
    }

    private fun release() {
        if (!conversation.isHeld) return
        conversation.release()
        listenAgain()
    }

    /** Stops listening without ending the conversation or closing a question. */
    private fun closeMicrophone() {
        listenJob?.cancel(); speech.stop(); _listening.value = false; _voiceSession.value = false
    }

    /** Something else took the speaker: the conversation ends after the answer, or at once when Iris only listens. */
    private fun giveWay() {
        if (!conversation.isOn) return
        app.iris.log.IrisLog.d("Speech", "another app took the speaker, the conversation ends")
        conversation.closeAfterAnswer()
        if (_listening.value || _voiceSession.value) { closeMicrophone(); endTalk() }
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
        // a question that came while the microphone was already open has neither been read out nor waited for
        val unheard = _listening.value && listensWithoutQuestion
        speech.stop(); listenJob?.cancel()
        endTalk()
        _listening.value = false; _voiceSession.value = false
        if (answers.working) { answers.speakAgain(); return }
        voice.stop(); answers.end()
        // Ending the voice conversation while Iris waited for an answer dismisses that question (timers and entries stay).
        if (!unheard) assistant.cancelOpenQuestion(window)
    }

    /** Whether no question of Iris's was open yet when the microphone was opened. */
    private var listensWithoutQuestion = false

    private suspend fun runVoice(onProblem: (ListenProblem) -> Unit) {
        try {
            var again = true
            while (again) {
                again = false
                _voiceSession.value = true
                listensWithoutQuestion = !assistant.awaitingAnswer
                app.iris.log.IrisLog.d("Speech", "listen start")
                var finalText: String? = null
                var failure: ListenProblem? = null
                val began = android.os.SystemClock.elapsedRealtime()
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
                            // in a conversation a pause is nothing to report: she goes on listening
                            SttEvent.NoSpeech -> if (!conversation.isOn) onProblem(ListenProblem.NoSpeech)
                            is SttEvent.Error -> failure = ListenProblem.Failed(event.message)
                            else -> Unit
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure = ListenProblem.Failed(e.message ?: e.javaClass.simpleName)
                } finally {
                    if (!conversation.isOn) focus.give()
                    // "Send now": the final text if the engine delivered one, else the words that were on screen.
                    if (finalText == null) finalText = sendNowText
                    sendNowText = null
                    _listening.value = false
                    _heard.value = ""
                    _voiceSession.value = false // the bar is free again while she thinks and speaks
                    app.iris.log.IrisLog.d("Speech", "listen end partials=$partials final=${finalText != null}")
                }
                val text = finalText
                if (!conversation.isOn && text == null) failure?.let(onProblem)
                if (text != null) {
                    if (conversation.isOn) conversation.heard(text)
                    // Send by itself and wait for the whole answer (and its spoken form) before deciding what next.
                    lastInputWasVoice = true; draft = ""
                    answers.say(text, talks = true).join()
                    again = listensAfterAnswer()
                } else {
                    val working = answers.working
                    answers.speakAgain()
                    if (conversation.isOn) {
                        again = if (failure != null) conversation.failed() else conversation.silence(android.os.SystemClock.elapsedRealtime() - began)
                        if (again && working) {
                            // the microphone stays closed while she reads what she is at
                            answers.finished()
                            again = conversation.answered()
                        } else if (again && failure == null) {
                            // after silence the bar and the button stay as they are, or they would blink every few seconds
                            _listening.value = true; _voiceSession.value = true
                        }
                        if (again) delay(Conversation.RESTART_MS) else failure?.let(onProblem)
                    }
                }
            }
            if (!conversation.isMuted && !conversation.isHeld) endTalk()
        } finally {
            _listening.value = false
            _voiceSession.value = false
        }
    }

    private fun listensAfterAnswer(): Boolean = if (conversation.isOn) conversation.answered() else assistant.listensOn && suggestions.isEmpty()

    /** [covered]: the chat went out of sight. Otherwise the user did something that ends the answer. */
    fun pauseInteraction(covered: Boolean = false) {
        answers.newDoing()
        dismissSuggestions()
        listenJob?.cancel()
        endTalk()
        answers.forget()
        answers.end(covered)
        speech.stop()
        voice.stop()
        _listening.value = false
        _voiceSession.value = false
    }

    /** The conversation leaves the screen for good: a question nobody can see any more must not be answered by the next "ok". */
    override fun onCleared() { start.unwatch(); pauseInteraction(); assistant.cancelOpenQuestion(window) }

    init { viewModelScope.launch { runCatching { voice.warmUp() } }; assistant.warmUpNlu() }

    /** Readings of the last sentence Iris was not sure about; shown as one thought cloud until one is tapped or the next line is sent. */
    val suggestions: List<app.iris.assistant.Clarifier.Offer> get() = answers.suggestions
    fun dismissSuggestions() { answers.suggestions = emptyList(); assistant.dismissSuggestions() }
    fun chooseSuggestion(offer: app.iris.assistant.Clarifier.Offer) {
        val resumeVoice = lastInputWasVoice
        listenJob?.cancel()
        draft = ""
        val picked = answers.ask(offer.text.trim(), offer.token, resumeVoice)
        if (resumeVoice) listenJob = viewModelScope.launch {
            picked.join()
            if (listensAfterAnswer()) voiceErrorHandler?.let { runVoice(it) }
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

    val lines get() = answers.lines
    var draft by mutableStateOf("")

    /** What was said before [lines], as far as the user asked for it. */
    val earlier = app.iris.history.EarlierChat(history, viewModelScope)
    /** After a pause the chat is empty again. Only a question that is still open stays, and the unsent draft. */
    val start = app.iris.history.ChatStart(earlier) { lines.clear(); dismissSuggestions(); preview.value?.question?.id }

    /** Whether there is anything to show on the page of the topics. */
    val keepsTopics: Boolean get() = topics.keeps
    /** A topic was taken up, or could not be, or could not be given back. */
    private val taking = app.iris.history.TopicTaking(topics, viewModelScope, lines) { answers.newId() }
    val topicFailed: kotlinx.coroutines.flow.Flow<Unit> get() = taking.failed
    /** The user wants to see that a topic goes on, wherever in the chat they are. */
    val topicAsked: kotlinx.coroutines.flow.Flow<Unit> get() = taking.asked
    init { viewModelScope.launch { topics.changes.collect { earlier.refresh() } } }
    fun goOnWith(topic: String) = taking.goOn(topic)

    /** Whether Iris is at something the user can stop. */
    val stoppable: Boolean get() = answers.stoppable

    /** The user pressed send: show the line, let the assistant answer, then speak the answer if a voice is set up. While Iris works, it belongs to that work. */
    fun send(text: String) {
        // Sending by hand takes over from a running voice conversation (she stops talking, no re-listen).
        listenJob?.cancel()
        endTalk()
        lastInputWasVoice = false; draft = ""
        answers.say(text)
    }

    /** The user stops what Iris is at. She says what is done already. */
    fun stop() {
        closeMicrophone()
        answers.stop()
        // a conversation goes on once she has said how far she got
        if (conversation.isOn) listenJob = viewModelScope.launch {
            answers.finished()
            if (conversation.answered()) voiceErrorHandler?.let { runVoice(it) }
        }
    }

    /** Whether Iris is at something, also before it can be stopped. */
    val working: Boolean get() = answers.working

    /** Sends the words of [line], which got no answer, once more. They already stand in the conversation. */
    fun sendAgain(line: Line) {
        val text = line.unanswered ?: return
        listenJob?.cancel()
        endTalk()
        // what was heard before it failed stays
        if (line.said.isEmpty()) lines.remove(line) else line.breakOff(line.said)
        lastInputWasVoice = false
        answers.ask(text)
    }

    /** The question of the model that this window shows in the preview panel: one that waits for the user before one that is decided. */
    internal val preview: StateFlow<PanelQuestion?> = assistant.openQuestions.map { all ->
        val mine = all.filter { it.window === window }
        (mine.lastOrNull { !it.question.confirmed && !it.expired } ?: mine.lastOrNull { !it.expired } ?: mine.lastOrNull())?.let { PanelQuestion(it.question, it.expired) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The app is back on screen: what lapsed meanwhile goes. */
    fun lookAgain() = assistant.lookAgain()

    /** The ✕ of the panel. Whatever Iris is still answering goes on; only listening for this answer ends, and reading the question out. */
    fun cancelQuestion(id: String) {
        val asked = assistant.awaitingAnswer
        assistant.cancel(id)
        if (asked && !assistant.awaitingAnswer) answeredByHand()
        if (conversation.isOn) listenAgain()
    }

    /** The ✓ of the panel. It counts at once, and what Iris is still answering goes on. */
    fun confirmQuestion(id: String) {
        val asked = assistant.awaitingAnswer
        val inTalk = conversation.isOn
        val talks = inTalk || asked && lastInputWasVoice && listenJob?.isActive == true
        var answeredTick: () -> Unit = {}
        var then = 0
        val tick = answers.confirm(id, talks, mayRead = { !_voiceSession.value }, ticked = {
            // until her answer to the tick is said the microphone stays closed, or she would hear herself
            answeredTick = conversation.tick()
            if (inTalk) { closeMicrophone(); answers.speakAgain() }
            if (asked) answeredByHand()
            then = answers.doing
        }) {
            if (!inTalk && talks && assistant.listensOn) listenAgain()
        }
        tick?.invokeOnCompletion { failed ->
            answeredTick()
            // in a conversation its own rules decide, a goodbye or music started meanwhile end it here too
            if (failed == null && inTalk && answers.doing == then) { if (conversation.answered()) listenAgain() else if (!conversation.isOn) focus.give() }
        }
    }

    /** The question Iris is reading out or listening for an answer to has one. */
    private fun answeredByHand() {
        // what Iris is still at was silenced for the microphone, and is read from here on
        if (_voiceSession.value) { listenJob?.cancel(); speech.stop(); _listening.value = false; _voiceSession.value = false; answers.speakAgain() }
        // not under an answer that is still being written: its line shows text already, and it goes on to be read
        if (!answers.working) voice.stop()
    }

    fun add(speaker: Speaker, text: String, fresh: Boolean = true, card: app.iris.assistant.ChatCard? = null) { answers.add(speaker, text, fresh, card) }
}
