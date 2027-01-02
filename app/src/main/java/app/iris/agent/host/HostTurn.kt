package app.iris.agent.host

import android.content.Context
import app.iris.agent.AgentEvent
import app.iris.agent.AgentResult
import app.iris.agent.AgentText
import app.iris.assistant.ChatCard
import app.iris.core.CoreWorkspace
import app.iris.local.LocalEntry
import app.iris.skills.localized
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asContextElement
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
    /** The core names the turn so in everything it reports of it. */
    val id = "t${ids.incrementAndGet()}"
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

    /** The draft that an answer in this turn is about: the one that waited when it began, whatever is proposed in it after that. */
    @Volatile var draftStep: String? = null

    private val storedAt = CoreWorkspace.changes.value
    /** Something was written to the core's own store since the turn began. Notes and lists go there without a call to the phone. */
    val stored: Boolean get() = CoreWorkspace.changes.value != storedAt

    /** The core read the user's entries or notifications in this turn: the answer may name what is in them. */
    @Volatile var sawOwnData = false

    private val rings = ConcurrentHashMap<String, LocalEntry>()

    /** [entry] was planned in this turn and will be noticed. A paused timer has no time to ring at. */
    internal fun planned(entry: LocalEntry) { if (entry.paused) rings.remove(entry.id) else rings[entry.id] = entry }
    internal fun dropped(id: String) { rings.remove(id) }

    /** What rings because of this turn. */
    internal fun rings(): List<LocalEntry> = rings.values.toList()

    /** The text resource in the language of the turn, which need not be the phone's. */
    fun string(id: Int, vararg args: Any): String = strings.getString(id, *args)

    /** Shows [card] with the answer; null shows nothing. */
    fun show(card: ChatCard?) { card?.let { shown += it; current.get()?.cards?.add(it) } }

    /** Another app is about to cover the conversation, so [cards] are shown at once. After [stop] the next line is already there. */
    fun leave(cards: List<ChatCard>) { left = true; for (card in cards) { show(card); if (!over) view.leaving(card) } }

    /** Another app took the screen for this turn. */
    @Volatile private var left = false
    /** Why the line of this turn ended, once it did. */
    @Volatile internal var end: LineEnd? = null
    /** Ends the turn in the core as well, whose own actions (a timer) the phone cannot hold back. Set while the core has it. */
    @Volatile internal var endInCore: () -> Unit = {}
    private val acting = AtomicInteger()

    /** What the user said into the turn and the core took in. */
    internal val interjections: MutableList<String> = CopyOnWriteArrayList()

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

    /** The user ended the turn, or only the work of it ([halt]): nothing begins any more. */
    val stopped: Boolean get() = !job.isActive
    /** Nobody waits for the turn any more. */
    @Volatile private var over = false

    /** The last event that was heard. */
    private var seq = 0
    /** The words of the steps that run, in the order they began. */
    private val steps = LinkedHashMap<Int, String?>()

    /**
     * What the core reports of this turn. After [stop] nobody waits for it any more. The word of a step stays while the model reads what
     * came of it, until the next step or text begins. Of several at once the last one counts.
     */
    @Synchronized internal fun hear(event: AgentEvent) {
        if (over || event.turn != id || event.seq <= seq) return
        seq = event.seq
        when (event) {
            is AgentEvent.Say -> {
                val open = text.state.value.id
                when (event.state) {
                    AgentEvent.State.OPEN -> text.write(event.id, event.text)
                    AgentEvent.State.INTERIM -> text.stands(event.id, event.text)
                    // one that nobody saw being written comes with the result of the turn, in one piece
                    AgentEvent.State.ANSWER -> if (event.id == open) text.write(event.id, event.text)
                    AgentEvent.State.DROPPED -> text.drop()
                }
                if (event.id != open) view.status(null)
            }
            is AgentEvent.Step -> if (event.running) { steps[event.id] = event.word; view.status(event.word) }
                else { steps.remove(event.id); if (steps.isNotEmpty()) view.status(steps.values.last()) }
        }
    }

    /** The user stopped the work: what runs in [stoppable] is cancelled, everything else is finished. What Iris says of it is still heard. */
    internal fun halt() = job.cancel()

    /** The user ended the turn: the same, and nobody hears what comes of it. */
    fun stop() { over = true; halt(); end?.whenByUser(::endUnlessCovered); endUnlessCovered() }

    /**
     * The core goes on only for an app that Iris opened ([coveredByItsApp]). Whether the action that runs now opens one is known when it is
     * done, so this is asked again then.
     */
    private fun endUnlessCovered() {
        if (over && !coveredByItsApp && (end?.onlyCovered != true || acting.get() == 0)) endInCore()
    }

    /**
     * Cancels [work] when the user ends the turn, and begins nothing after that. What [work] still finishes counts: its result is
     * returned although the turn is over.
     */
    internal suspend fun <T : Any> stoppable(work: suspend () -> T): T {
        var result: T? = null
        try { withContext(job) { result = work() } } catch (e: CancellationException) { if (result == null) throw e }
        return result!!
    }

    /** Runs the action [id]; the cards it shows are its own. */
    internal suspend fun <T> during(id: String, args: String, action: suspend () -> T): T {
        val call = Call(id, args).also { calls += it }
        acting.incrementAndGet()
        try { return withContext(current.asContextElement(call)) { action() } } finally { acting.decrementAndGet(); endUnlessCovered() }
    }

    private companion object { val ids = AtomicLong() }
}
