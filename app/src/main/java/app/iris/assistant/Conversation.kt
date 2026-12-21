package app.iris.assistant

import android.os.SystemClock
import app.iris.core.CoreBridge
import app.iris.memory.WorkingMemory
import com.anisync.android.data.AppSettings
import org.stypox.dicio.iris.dialog.DialogState
import org.stypox.dicio.iris.dialogue.DialogMemory
import org.stypox.dicio.iris.nlu.Fallback

/**
 * Everything the conversation keeps between turns: the question Iris asked back, the readings offered to tap, the state of a
 * plan the core or the AI is running, and what was shown or talked about (lists, the last contact, song, place, topic).
 * Each part of the assistant reads and changes this one object, so a turn sees what the turn before left.
 */
internal class Conversation(private val appSettings: AppSettings) {
    /** What Iris asked the user back, until it is answered or the user says something else. */
    var pending: Pending? = null

    /** Last request, shown lists (lessons), recent contact / song / place. */
    val dialog = DialogState()
    /** Typed things shown earlier and carried values (place), 7 days. */
    val workingMemory = WorkingMemory()
    /** Which topic the last turn was about (10 minutes). */
    val lastTopic = DialogMemory<String>(ttlMillis = 600_000)

    /** The sentence a planner question was about, when it was asked and how many rounds that took: the next answer completes it. */
    var planQuestion: Triple<String, Long, Int>? = null
    /** A step of a plan asked its own question here (which contact, which app); the core holds the rest of the plan meanwhile. */
    var planOnHost = false
    /** Set by the code that completes such a question; only a completed step lets the plan go on. */
    var planResume = false

    /** Set when the local side could not place the sentence and answered with its own "did not understand" text. */
    var localGaveUp = false

    /** The contacts of the last "which number?" question, for a later "the second one". */
    var offeredContacts: List<ChatCard.Contacts.Entry> = emptyList()

    /** Readings offered to tap; only the tap callback picks one ([selectedOffer]). */
    var offers: List<Clarifier.Offer> = emptyList()
    var selectedOffer: Clarifier.Offer? = null
    var offeredAt = 0L

    /** True while Iris has asked something back and waits for the answer (so voice mode can reopen the microphone). */
    val awaitingAnswer: Boolean get() = pending != null || planQuestion != null || CoreBridge.awaitingAnswer()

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
        planQuestion = null; pending = null; offers = emptyList(); planOnHost = false; planResume = false
        CoreBridge.cancelQuestion()
    }

    /** The canned local answer of a sentence nobody placed; marks that the local side gave up. */
    fun fallbackMessage(plan: Fallback.Plan, de: Boolean, online: Boolean, last: String? = null): String {
        localGaveUp = true
        return Fallback.message(plan, de, online, last)
    }

    /** A sentence for one of the core's features that the core did not understand: say so instead of guessing. */
    fun notUnderstood(lang: String): Reply {
        localGaveUp = true
        return Reply(if (lang == "de") "Das habe ich nicht verstanden. Sag es bitte noch einmal anders." else "I did not understand that. Please say it another way.", ok = false)
    }
}
