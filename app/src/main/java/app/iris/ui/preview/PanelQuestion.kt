package app.iris.ui.preview

import android.content.Context
import app.iris.agent.AgentResult
import app.iris.draft.DraftConflicts
import app.iris.local.LocalFormat
import app.iris.skills.ClockFormat
import java.time.Instant
import java.time.ZonedDateTime
import java.util.Locale

/** What the core reports about an open question, as the panel shows it. The app adds nothing of its own to this. */
internal enum class PanelPhase {
    /** Iris's last words were this question: a plain yes means it. */
    ASKED,
    /** Still open, but the talk went on. Its buttons work, and so does a sentence that names the action. */
    WAITING,
    /** Ticked. The core carries it out as soon as the running turn ends. */
    CONFIRMED,
    /** The core will not carry it out any more. */
    EXPIRED,
}

/** The [question] in the panel; [expired]: the core said so. */
internal data class PanelQuestion(val question: AgentResult.Question, val expired: Boolean = false, /** What stood in the way of the last yes to this draft. */ val conflicts: DraftConflicts? = null) {
    val phase: PanelPhase get() = when {
        expired -> PanelPhase.EXPIRED
        question.confirmed -> PanelPhase.CONFIRMED
        question.asked -> PanelPhase.ASKED
        else -> PanelPhase.WAITING
    }

    /** The sentence that counts as a yes, once the user agreed without naming the action. */
    val sentence: String? get() = question.yesText?.takeIf { question.needsNamed && phase == PanelPhase.ASKED }
}

/** Since when a question waits: "14:10", on another day with it: "gestern, 22:10". */
internal fun waitsSince(context: Context, at: Instant, locale: Locale, now: ZonedDateTime = ZonedDateTime.now()): String {
    val local = at.atZone(now.zone)
    return if (local.toLocalDate() == now.toLocalDate()) ClockFormat.format(context, local.toLocalTime(), locale)
    else LocalFormat.whenLabel(at.toEpochMilli(), now.zone.id, locale, now, ClockFormat.formatter(context, locale))
}
