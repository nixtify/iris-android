package app.iris.ui.chat

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.iris.agent.AgentText
import app.iris.agent.host.LineEnd
import app.iris.assistant.Assistant
import app.iris.assistant.Clarifier
import app.iris.assistant.LiveReading
import app.iris.assistant.Reply
import app.iris.assistant.VoiceOutput
import app.iris.history.KeptHistory
import app.iris.log.IrisLog
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uniffi.iris_ffi.Interjection

/**
 * What the user says in one window and what Iris makes of it. While she works, words of the user's belong to that work; only where nobody
 * can take them in any more do they become a request of their own, and none gets lost. Everything here happens on the main thread.
 */
internal class Answers(
    private val scope: CoroutineScope, private val assistant: Assistant, private val voice: VoiceOutput,
    /** Tells the assistant which of its windows this is. */
    private val window: Any,
    /** A line was written into the kept conversation; with the line of the chat it stands in, where it has one. */
    private val onKept: (KeptHistory.Kept, Line?) -> Unit,
    private val offersClouds: () -> Boolean,
) {
    /** An answer that is being made. */
    private class Answer(val lines: TurnLines, val written: AgentText, val aloud: LiveReading, /** The user talks and does not type. */ var talks: Boolean) {
        /** The user said this into it, and the model took it in. */
        val taken = mutableListOf<String>()
        /** Words on their way to the model. */
        val offers = mutableListOf<Job>()
        /** The last thing the user did with Iris that this is about. */
        var doing = 0
        /** The reply is there, but not on screen yet. */
        var replied = false
        /** The user stopped it, and with it everything said before. */
        var stopped = false
        /** It takes long enough that the user may want to stop it: a button that comes and goes at once would only flicker. */
        var stoppable by mutableStateOf(false)
    }

    /** Hears when Iris begins and ends being at something, and what she answers. */
    interface Watch { fun busy(now: Boolean); fun answered(reply: Reply, stopped: Boolean) }
    var watch: Watch? = null
    /** Nobody sees the chat: nothing is read aloud. */
    private var unseen = false

    val lines = mutableStateListOf<Line>()
    private var nextId = 0L
    /** For a line that comes from elsewhere. Every line has a higher one than the lines made before it. */
    fun newId() = nextId++

    /** The answers Iris is at, the one to the last request before the ones to questions that were ticked. */
    private val underway = mutableStateListOf<Answer>()
    val working: Boolean get() = underway.isNotEmpty()
    val stoppable: Boolean get() = underway.any { it.stoppable }

    /** Answers the last request, and then what was said too late for that. It lasts until the last sentence is read. */
    private var main: Job? = null
    /** Which of [underway] that is at. */
    private var mine: Answer? = null
    /** Why [main] ends, if it does. */
    private var end: LineEnd? = null
    /** What the user said and nobody took in, oldest first, each with whether it was spoken. */
    private class Said(val words: String, val talks: Boolean)
    private val later = ArrayDeque<Said>()
    /** Counts the times everything said so far was given up. */
    private var forgotten = 0
    /** Words reach Iris in the order in which they were said. */
    private val oneByOne = Mutex()

    /** Counts what the user does with Iris. An answer that begins later than something newer is not read aloud any more. */
    private var doings = 0
    fun newDoing() { doings++ }

    /** Readings of the last sentence Iris was not sure about. */
    var suggestions by mutableStateOf<List<Clarifier.Offer>>(emptyList())

    fun add(speaker: Speaker, text: String, fresh: Boolean = true, card: app.iris.assistant.ChatCard? = null) = Line(newId(), speaker, text, fresh, card).also { lines += it }

    /** The user says [text]: into the work when Iris is at some, and otherwise as a request. The job lasts until all of it is answered and read. */
    fun say(text: String, talks: Boolean = false): Job {
        val words = text.trim()
        if (words.isEmpty()) return Job().also { it.complete() }
        doings++
        lines.forEach { it.unanswered = null }
        val line = add(Speaker.USER, words)
        if (!working) return ask(words, talks = talks)
        silence()
        suggestions = emptyList()
        // what waits for an answer of its own stays below what Iris is at, and so do these words
        if (later.isEmpty()) underway.first().takeUnless { it.stopped }?.let { it.lines.interrupted(it.written, line) }
        val since = forgotten
        // undispatched: the words are with the model before anything else happens, as long as nobody is before them
        return scope.launch(start = CoroutineStart.UNDISPATCHED) { offer(words, line, talks, since)?.join() }
    }

    /** Gives [words] to whoever works, and returns what to wait for. */
    private suspend fun offer(words: String, line: Line, talks: Boolean, since: Int): Job? = oneByOne.withLock {
        for (answer in underway.toList()) {
            // the user stopped the work while these words waited for their turn
            if (since != forgotten) return@withLock null
            // what is stopped takes nothing more in
            if (answer.stopped) {
                if (answer !== mine) continue
                later += Said(words, talks)
                return@withLock main
            }
            if (later.isEmpty()) answer.lines.interrupted(answer.written, line)
            var said: Interjection? = null
            val offer = scope.launch(start = CoroutineStart.UNDISPATCHED) { said = assistant.interject(answer.written, words) { stopOthers(answer) } }
            answer.offers += offer
            offer.join()
            answer.offers -= offer
            // the user stopped the work meanwhile, and these words with it
            if (offer.isCancelled || since != forgotten) return@withLock null
            if (said == Interjection.TAKEN || said == Interjection.STOPS) {
                if (said == Interjection.TAKEN) answer.taken += words
                answer.talks = talks; answer.doing = doings
                answer.aloud.goOn()
                return@withLock answer.job
            }
            answer.lines.notTaken(line)
            if (answer !== mine) continue
            // what the phone alone looks up has no use any more; everything else is finished first
            if (said == null && !answer.replied && answer.taken.isEmpty()) break
            later += Said(words, talks)
            return@withLock main
        }
        ask(words, talks = talks)
    }

    private val Answer.job: Job? get() = if (this === mine) main else ticks[this]
    private val ticks = mutableMapOf<Answer, Job>()

    /** The [words] are a request, whatever Iris is at. With a [token] they are one of the [suggestions]. */
    fun ask(words: String, token: String? = null, talks: Boolean = false): Job {
        if (token == null) later += Said(words, talks)
        return answerNext(token?.let { it to Said(words, talks) })
    }

    /** Answers what waits, or first the reading the user [picked], and then what is said too late for that. */
    private fun answerNext(picked: Pair<String, Said>? = null): Job {
        doings++
        voice.stop()
        end()
        lines.forEach { it.unanswered = null }
        suggestions = emptyList()
        val first = begin(picked?.second?.talks ?: later.first().talks)
        val why = LineEnd().also { end = it }
        return scope.launch(why) {
            var answer = first; var reading = picked
            while (true) {
                val tapped = reading
                if (tapped != null) respond(answer, tapped.second.words, tapped.first) else respond(answer, later.removeFirst().words, null)
                reading = null
                if (later.isEmpty()) break
                answer = begin(later.first().talks)
            }
        }.also { main = it }
    }

    private fun begin(talks: Boolean): Answer {
        val written = AgentText()
        return Answer(TurnLines(lines, ::newId), written, voice.follow(written), talks).also { if (unseen) it.aloud.hush(); it.lines.begin(); underway.add(0, it); mine = it; watch?.busy(true) }
    }

    /** The work on the last request ends without an answer. [covered]: only because the chat went out of sight. */
    fun end(covered: Boolean = false) {
        end?.run { if (covered) covered() else byUser() }
        main?.cancel()
        mine?.let { leave(it) }
    }

    /** Nothing that was said waits for an answer any more. */
    fun forget() { forgotten++; later.clear(); underway.forEach { answer -> answer.offers.toList().forEach { it.cancel() } } }

    private fun leave(answer: Answer) { answer.stoppable = false; underway -= answer; if (mine === answer) mine = null; if (!working && later.isEmpty()) watch?.busy(false) }

    /** The chat is out of sight. What the model is at goes on in silence; what only the phone looks up ends. */
    fun goOnUnseen() {
        unseen = true
        if (mine?.let { assistant.isWithModel(it.written) } == false) { forget(); end(covered = true) }
        silence()
    }

    /** The chat is seen again. What was silenced stays silent: it can be read now. */
    fun backInSight() { unseen = false }

    /**
     * The user stops the work. What runs and changes something is finished, and Iris says how far she got. A second time ends that too.
     * The phone's own lookups just end.
     */
    fun stop() {
        doings++
        forget()
        silence()
        speakAgain()
        underway.toList().forEach(::stop)
    }

    private fun stop(answer: Answer) {
        answer.doing = doings
        answer.stopped = true
        scope.launch(start = CoroutineStart.UNDISPATCHED) { if (!assistant.stop(answer.written) && answer === mine && !answer.replied) end() }
    }

    /** A spoken or typed "stop" that [taker] understood means all the work, like the button: a tick that waits is not carried out either. */
    private fun stopOthers(taker: Answer) {
        later.clear()
        taker.stopped = true
        underway.toList().filter { it !== taker }.forEach(::stop)
    }

    /** Iris falls silent; the work goes on. */
    fun silence() { underway.forEach { it.aloud.hush() }; voice.stop() }

    /** What Iris says from now on, after a [silence], is read again. */
    fun speakAgain() { underway.firstOrNull()?.aloud?.goOn() }

    private suspend fun respond(answer: Answer, words: String, token: String?) = coroutineScope {
        val lines = answer.lines; val aloud = answer.aloud; val written = answer.written
        val askedAt = SystemClock.elapsedRealtime()
        // the line these words stand in; a tapped offer, and several sentences sent again as one, have none of their own
        val spoken = if (token == null) this@Answers.lines.lastOrNull { it.speaker == Speaker.USER && it.text == words } else null
        // Something that is about to cover the conversation (an opened app) shows its card before the answer exists. Iris goes on behind it.
        val watcher = launch { assistant.progress.collect { lines.current.card = it } }
        val steps = launch { assistant.status.collect { lines.current.status = it } }
        val reading = launch { aloud.run() }
        // The model may write faster than the screen draws: one state per frame, always the newest.
        // A cancelled answer goes at once; the core may still finish an action before the turn itself returns.
        val turn = coroutineContext.job
        val writer = launch {
            try { aloud.shown.collect { if (it.now.begun) grow(answer, it) } } finally { if (turn.isCancelled) lines.giveUp(aloud.heardSoFar()) }
        }
        val announcer = launch { assistant.announce.collect(aloud::announce) }
        val button = launch { delay(MIN_THINKING_MS); answer.stoppable = true }
        try {
            val reply = try {
                if (token == null) assistant.respond(words, window, written) { onKept(it, spoken) }
                else assistant.chooseSuggestion(token, window, written) { onKept(it, null) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { failed(e) }
            answer.replied = true
            watcher.cancel(); announcer.cancel(); steps.cancel(); writer.cancel(); button.cancel()
            try {
                // An instant local answer still shows the ring for a moment, so it reads like a conversation.
                if (!reply.quiet && !written.begun) delay((MIN_THINKING_MS - (SystemClock.elapsedRealtime() - askedAt)).coerceAtLeast(0L))
                // the model is done, so whether it heard the last words is known in a moment
                answer.offers.toList().joinAll()
            } catch (e: CancellationException) { assistant.unseen(reply); throw e }
            settle(answer, reply, sendAgain = (listOf(words) + answer.taken).joinToString("\n").takeIf { reply.retry && token == null })
        } catch (e: CancellationException) {
            lines.giveUp(aloud.heardSoFar()); throw e
        } finally { button.cancel(); leave(answer) }
        // The turn lasts until the last sentence is said: only then the microphone opens again. Newer words do not wait for that.
        if (later.isEmpty()) reading.join() else reading.cancel()
    }

    /** The lines show what the model has written so far, one state per frame. */
    private suspend fun grow(answer: Answer, shown: LiveReading.Shown) {
        if (answer.lines.grow(shown)) assistant.dropClosed()
        awaitFrame()
    }

    /** The [reply] stands in the chat. */
    private fun settle(answer: Answer, reply: Reply, sendAgain: String?) {
        // What is read goes on from what was already said of the answer.
        val said = answer.aloud.end(reply.aloud(answer.talks), Line.shownOf(reply), reply.spokenLanguage)
        answer.lines.finish(reply, said, answer.written.state.value.takeIf { it.begun }, sendAgain)
        suggestions = if (offersClouds()) reply.suggestions else emptyList()
        watch?.answered(reply, answer.stopped)
        // sent again with a tap, all of it goes together; after a stop there is nothing left to send
        if (sendAgain != null || answer.stopped || reply.unheard.isEmpty()) return
        // said before Iris asked, so it must not count as the answer to that: the user sends it again, or not
        if (reply.asks != null) answer.lines.missed(reply.unheard.joinToString("\n"))
        else later.addAll(0, reply.unheard.map { Said(it, answer.talks) })
    }

    /** Never the loading dots as an answer: they would stay in the conversation for good. */
    private fun failed(e: Exception): Reply {
        IrisLog.w("Assistant", "respond failed: ${e.javaClass.simpleName}")
        return Reply(if (Locale.getDefault().language == "de") "Das hat gerade nicht geklappt." else "That did not work just now.", ok = false)
    }

    /**
     * The user ticked the question [id]. It counts at once, and what Iris is still answering goes on: her answer to the tick stands below
     * that one, above whatever the user asks next. Neither ends it, because the action is carried out in any case and the user has to learn
     * what came of it. It is read when nothing newer is there and [mayRead]; then comes [afterwards]. [ticked] runs before any of that
     * begins, and not at all where there was nothing to tick.
     */
    fun confirm(id: String, talks: Boolean, mayRead: () -> Boolean, ticked: () -> Unit, afterwards: () -> Unit) {
        val written = AgentText()
        val tick = assistant.confirm(id, written) ?: return
        ticked()
        val before = main
        lateinit var answer: Answer
        val aloud = voice.followLater(written) { before?.join(); doings == answer.doing && mayRead() }
        answer = Answer(TurnLines(lines, ::newId), written, aloud, talks).also { it.doing = doings }
        val shown = answer.lines
        fun appear() = shown.appear(mine?.lines?.current)
        underway += answer
        watch?.busy(true)
        ticks[answer] = scope.launch {
            // seen as soon as it is there, but heard only after what is being read, and not over something newer
            val reading = launch { aloud.run() }
            // until the action is carried out, the panel says that it will be
            val ring = launch { tick.done.await(); appear(); answer.stoppable = true; assistant.status.collect { shown.current.status = it.takeIf { doings == answer.doing } } }
            val writer = launch { aloud.shown.collect { if (it.now.begun) { appear(); grow(answer, it) } } }
            try {
                val reply = try { assistant.respond(tick, window) { onKept(it, null) } } catch (e: CancellationException) { throw e } catch (e: Exception) { failed(e) }
                answer.replied = true
                ring.cancel(); writer.cancel()
                answer.offers.toList().joinAll()
                if (reply == null) { shown.remove(); reading.cancel(); return@launch }
                appear()
                settle(answer, reply, sendAgain = null)
            } finally { leave(answer); ticks -= answer }
            // the last request may still be read out, and then nothing else takes these words up
            if (later.isNotEmpty() && mine == null) { reading.cancel(); answerNext().join(); return@launch }
            reading.join()
            if (doings == answer.doing) afterwards()
        }
    }

    private companion object { const val MIN_THINKING_MS = 700L }
}
