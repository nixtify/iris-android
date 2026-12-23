package app.iris.agent.host

import android.content.Context
import app.iris.agent.AgentResult
import app.iris.agent.AgentText
import app.iris.assistant.ChatCard
import app.iris.skills.localized
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

/** What the user sees while the phone works on a turn. Called from any thread. */
interface TurnView {
    /** What is happening right now ("Untis wird abgefragt …"), or null when the last lookup is done. */
    fun status(text: String?)
    /** [card] belongs to something that takes the screen now (another app, the dialer): it must be visible before the answer is. */
    fun leaving(card: ChatCard)

    companion object {
        val NONE = object : TurnView {
            override fun status(text: String?) = Unit
            override fun leaving(card: ChatCard) = Unit
        }
    }
}

/**
 * One turn as the phone sees it: the language the user spoke, the cards to show, the status line, the answer the model is writing.
 * The model's lookups can run at the same time, so everything here may be used from several threads.
 */
class HostTurn(context: Context, val lang: String, private val view: TurnView = TurnView.NONE, val text: AgentText = AgentText()) {
    val german: Boolean = lang == "de"
    val locale: Locale = if (german) Locale.GERMAN else Locale.ENGLISH
    private val strings = context.localized(locale)
    private val shown = ConcurrentLinkedQueue<ChatCard>()
    /** One action the phone carries out, and the cards it shows. */
    private class Call(val id: String, val args: String) { val cards = ConcurrentLinkedQueue<ChatCard>() }
    private val calls = ConcurrentLinkedQueue<Call>()
    private val current = ThreadLocal<Call?>()
    private val statusLine = Any()
    private var working = 0
    private val job = SupervisorJob()

    /** Something was done or looked up on the phone in this turn: its request must not be carried out from the beginning again. */
    @Volatile var acted = false
    /** At least one of these things worked. While only [acted] is set, nobody knows whether anything came of it. */
    @Volatile var succeeded = false

    /** The text resource in the language of the turn, which need not be the phone's. */
    fun string(id: Int, vararg args: Any): String = strings.getString(id, *args)

    /** Shows [card] with the answer; null shows nothing. */
    fun show(card: ChatCard?) { card?.let { shown += it; current.get()?.cards?.add(it) } }

    /** Shows [card] at once, because the app it belongs to is about to cover the conversation. After [stop] the next line is already there. */
    fun showLeaving(card: ChatCard) { left = true; show(card); if (!stopped) view.leaving(card) }

    /** Another app took the screen for this turn. */
    @Volatile private var left = false
    /** Why the line of this turn ended, once it did. */
    @Volatile internal var end: LineEnd? = null

    /** The turn is over only because an app it opened covers the chat. The user did not end it. */
    internal val coveredByItsApp: Boolean get() = left && end?.onlyCovered == true

    /** The cards of the turn so far, in the order they were shown. */
    fun cards(): List<ChatCard> = shown.toList()

    /** The cards [action] showed, or null when the phone did not carry it out in this turn. */
    internal fun cardsOf(action: AgentResult.Action): List<ChatCard>? =
        calls.filter { it.id == action.id && it.args == action.args.toString() }.takeIf { it.isNotEmpty() }?.flatMap { it.cards }

    fun status(id: Int) = synchronized(statusLine) { view.status(string(id)) }

    /** The user ended the turn: nothing begins any more. */
    val stopped: Boolean get() = !job.isActive

    /** The model's text so far. After [stop] nobody waits for it any more. */
    fun write(text: String) { if (!stopped) this.text.write(text) }

    /** The user ended the turn: what runs in [stoppable] is cancelled, everything else is finished. */
    fun stop() = job.cancel()

    /**
     * Cancels [work] when the user ends the turn, and begins nothing after that. What [work] still finishes counts: its result is
     * returned although the turn is over.
     */
    internal suspend fun <T : Any> stoppable(work: suspend () -> T): T {
        var result: T? = null
        try { withContext(job) { result = work() } } catch (e: CancellationException) { if (result == null) throw e }
        return result!!
    }

    /** For a long lookup of an action without a capability: it fails with a CancellationException as soon as the user ends the turn. */
    internal suspend fun <T> untilStopped(lookup: suspend () -> T): T = CoroutineScope(job + Dispatchers.IO).async { lookup() }.await()

    /** Runs the action [id]; the status line goes when the last one running at the same time is done. */
    internal suspend fun <T> during(id: String, args: String, action: suspend () -> T): T {
        val call = Call(id, args).also { calls += it }
        synchronized(statusLine) { working++ }
        text.working()
        try { return withContext(current.asContextElement(call)) { action() } } finally { synchronized(statusLine) { if (--working == 0) view.status(null) } }
    }
}
