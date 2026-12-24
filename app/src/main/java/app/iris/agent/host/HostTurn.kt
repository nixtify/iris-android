package app.iris.agent.host

import android.content.Context
import app.iris.agent.AgentResult
import app.iris.agent.AgentText
import app.iris.assistant.ChatCard
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.skills.localized
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** What the user sees while the phone works on a turn. Called from any thread. */
interface TurnView {
    /** The step begun last in a word ("Homework"), or null when it has none. */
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
 * One turn as the phone sees it: the language the user spoke, the cards to show, the step it is at, the answer the model is writing.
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
    private val lookedAt = ConcurrentLinkedQueue<AgentResult.Action>()
    private val job = SupervisorJob()

    /** Something was done or looked up on the phone in this turn: its request must not be carried out from the beginning again. */
    @Volatile var acted = false
    /** At least one of these things worked. While only [acted] is set, nobody knows whether anything came of it. */
    @Volatile var succeeded = false

    /** The core read the user's entries or notifications in this turn: the answer may name what is in them. */
    @Volatile var sawOwnData = false

    private val rings = ConcurrentHashMap<String, EntryKind>()

    /** [entry] was planned in this turn and will be noticed. A paused timer has no time to ring at. */
    internal fun planned(entry: LocalEntry) { if (entry.paused) rings.remove(entry.id) else rings[entry.id] = entry.kind }
    internal fun dropped(id: String) { rings.remove(id) }

    /** What rings because of this turn. */
    internal fun rings(): Set<EntryKind> = rings.values.toSet()

    /** The text resource in the language of the turn, which need not be the phone's. */
    fun string(id: Int, vararg args: Any): String = strings.getString(id, *args)

    /** Shows [card] with the answer; null shows nothing. */
    fun show(card: ChatCard?) { card?.let { shown += it; current.get()?.cards?.add(it) } }

    /** Another app is about to cover the conversation, so [cards] are shown at once. After [stop] the next line is already there. */
    fun leave(cards: List<ChatCard>) { left = true; for (card in cards) { show(card); if (!stopped) view.leaving(card) } }
    fun showLeaving(card: ChatCard) = leave(listOf(card))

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

    /** The phone looked up what the action [id] is about; whether it is carried out is still open. */
    internal fun preparing(id: String, args: JSONObject) { lookedAt += AgentResult.Action(id, args) }
    internal fun prepared(): List<AgentResult.Action> = lookedAt.toList()

    /** The user ended the turn: nothing begins any more. */
    val stopped: Boolean get() = !job.isActive

    /** The model's text so far. After [stop] nobody waits for it any more. With a new text the last step is over, and its word goes. */
    fun write(text: String) {
        if (stopped) return
        val part = this.text.state.value.part
        this.text.write(text)
        if (this.text.state.value.part != part) view.status(null)
    }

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

    /** Runs the action [id]. Its [word] (a text resource) stays while the model reads the result, until the next step or the next text. */
    internal suspend fun <T> during(id: String, args: String, word: Int?, action: suspend () -> T): T {
        val call = Call(id, args).also { calls += it }
        view.status(word?.let { string(it) })
        text.working()
        return withContext(current.asContextElement(call)) { action() }
    }
}
