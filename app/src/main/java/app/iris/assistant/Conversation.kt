package app.iris.assistant

import android.os.SystemClock
import app.iris.core.CoreBridge
import app.iris.memory.WorkingMemory
import com.anisync.android.data.AppSettings
import org.stypox.dicio.iris.dialog.DialogState
import org.stypox.dicio.iris.dialogue.DialogMemory
import org.stypox.dicio.iris.nlu.Fallback

/**
 * Everything the conversation keeps between turns: the question Iris asked back, the readings offered to tap, and what
 * was shown or talked about (lists, the last contact, song, place, topic).
 * Each part of the assistant reads and changes this one object, so a turn sees what the turn before left.
 */
internal class Conversation(private val appSettings: AppSettings) {
    private var asked: Pending? = null
    private var askedAt = 0L
    /** What Iris asked the user back, until it is answered, the user says something else, or [QUESTION_MS] passed: an "ok" hours later is no answer to it. */
    var pending: Pending?
        get() = asked?.takeIf { SystemClock.elapsedRealtime() - askedAt < QUESTION_MS }
        set(value) { asked = value; askedAt = SystemClock.elapsedRealtime() }

    /** Forgets a question that was open for too long and returns it. */
    fun lapsed(): Pending? = asked?.takeIf { pending == null }?.also { asked = null }

    /** The window the last line was said in. What Iris asks back belongs to it: the other window neither shows the question nor ends it. */
    var window: Any? = null

    /** The phone itself answered the last line, not a language model (which does not know that answer). */
    var phoneAnswered = false

    /** Last request, shown lists (lessons), recent contact / song / place. */
    val dialog = DialogState()
    /** Typed things shown earlier and carried values (place), 7 days. */
    val workingMemory = WorkingMemory()
    /** Which topic the last turn was about (10 minutes). */
    val lastTopic = DialogMemory<String>(ttlMillis = 600_000)

    /** The skills whose data the last answer held; an answer that repeats it holds the same. */
    var lastSkills: Set<String> = emptySet()

    /** The contacts of the last "which number?" question, for a later "the second one". */
    var offeredContacts: List<ChatCard.Contacts.Entry> = emptyList()

    /** Readings offered to tap; only the tap callback picks one ([selectedOffer]). */
    var offers: List<Clarifier.Offer> = emptyList()
    var selectedOffer: Clarifier.Offer? = null
    var offeredAt = 0L

    /** True while Iris has asked something back and waits for the answer (so voice mode can reopen the microphone). */
    val awaitingAnswer: Boolean get() = pending != null || CoreBridge.awaitingAnswer()

    fun cloudsEnabled() = appSettings.clarificationClouds.value

    /** Shows [found] as readings to tap instead of [reply], when the user allows them and there are any. */
    fun offer(found: List<Clarifier.Offer>, reply: Reply): Reply {
        offers = if (cloudsEnabled()) found else emptyList()
        if (offers.isEmpty()) return reply
        offeredAt = SystemClock.elapsedRealtime()
        return Reply("", ok = false, quiet = true, spoken = "", suggestions = offers)
    }

    /** The user dismissed whatever Iris was waiting for: all open questions go, and nothing else. */
    fun cancelOpenQuestion() {
        pending = null; offers = emptyList()
        CoreBridge.cancelQuestion()
    }

    /** The canned local answer of a sentence nobody placed. */
    fun fallbackMessage(plan: Fallback.Plan, de: Boolean, online: Boolean, last: String? = null): String = Fallback.message(plan, de, online, last)

    /** A sentence for one of the core's features that the core did not understand: say so instead of guessing. */
    fun notUnderstood(lang: String): Reply =
        Reply(if (lang == "de") "Das habe ich nicht verstanden. Sag es bitte noch einmal anders." else "I did not understand that. Please say it another way.", ok = false)

    companion object {
        /** How long a question waits for its answer. */
        const val QUESTION_MS = 10 * 60_000L
    }
}
