package app.iris.agent.host

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.skills.localized
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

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
 * One turn as the phone's own actions see it: the language the user spoke, the cards to show, the status line. The model's
 * lookups can run at the same time, so everything here may be used from several threads.
 */
class HostTurn(context: Context, val lang: String, private val view: TurnView = TurnView.NONE) {
    val german: Boolean = lang == "de"
    val locale: Locale = if (german) Locale.GERMAN else Locale.ENGLISH
    private val strings = context.localized(locale)
    private val shown = ConcurrentLinkedQueue<ChatCard>()
    private val statusLine = Any()
    private var working = 0
    private val stoppable = SupervisorJob()

    /** Something was done or looked up on the phone in this turn: its request must not be carried out from the beginning again. */
    @Volatile var acted = false
    /** At least one of these things worked. While only [acted] is set, nobody knows whether anything came of it. */
    @Volatile var succeeded = false

    /** The text resource in the language of the turn, which need not be the phone's. */
    fun string(id: Int, vararg args: Any): String = strings.getString(id, *args)

    /** Shows [card] with the answer; null shows nothing. */
    fun show(card: ChatCard?) { card?.let { shown += it } }

    /** Shows [card] at once, because the app it belongs to is about to cover the conversation. */
    fun showLeaving(card: ChatCard) { shown += card; view.leaving(card) }

    /** The cards of the turn so far, in the order they were shown. */
    fun cards(): List<ChatCard> = shown.toList()

    fun status(id: Int) = synchronized(statusLine) { view.status(string(id)) }

    /** The user ended the turn: what runs in [untilStopped] ends, everything else is finished. */
    fun stop() = stoppable.cancel()

    /** For a long lookup that changes nothing: it fails with a CancellationException as soon as the user ends the turn. */
    internal suspend fun <T> untilStopped(lookup: suspend () -> T): T = CoroutineScope(stoppable + Dispatchers.IO).async { lookup() }.await()

    /** Runs one action; the status line goes when the last one running at the same time is done. */
    internal suspend fun <T> during(action: suspend () -> T): T {
        synchronized(statusLine) { working++ }
        try { return action() } finally { synchronized(statusLine) { if (--working == 0) view.status(null) } }
    }
}
