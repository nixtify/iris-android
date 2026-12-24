package app.iris.assistant

import android.content.Context
import app.iris.brain.BrainRuntime
import app.iris.skills.AppMatch
import java.util.Locale
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.dialog.Entity
import org.stypox.dicio.iris.dialog.FrameBuilder
import org.stypox.dicio.iris.dialog.PickTalk
import org.stypox.dicio.iris.dialog.SlotFill
import org.stypox.dicio.iris.nlu.Clarification
import org.stypox.dicio.iris.nlu.Fallback
import org.stypox.dicio.iris.nlu.NetCommands

/**
 * The answer to a question Iris asked back ([Pending]): yes, no, the missing value, or the pick among offered options.
 * An answer that does not fit asks the same question again; anything else drops the question.
 */
internal class OpenQuestions(
    private val context: Context,
    private val conv: Conversation,
    private val log: TurnLog,
    private val intents: IntentAnswers,
    private val frames: FrameRunner,
    private val calendarAnswers: CalendarAnswers,
    private val anime: AnimeAnswers,
    private val phone: PhoneActions,
    private val answers: DeviceAnswers,
    private val lookups: OnlineLookups,
    private val favorites: FavoriteAnswers,
    private val organizing: OrganizeAnswers,
    /** Answers a sentence from the start, as if just said (after the user allowed online lookups, or for a request in place of an answer). */
    val rerun: suspend (String) -> Reply,
) {
    /** What Iris is waiting for, as the network is told: an answer to a question for a value, a yes/no, or one of several offered options. */
    fun expectation(open: Pending?): Pair<String, String> = when (open) {
        null -> "" to ""
        is Pending.Slot -> "slot" to when (open.intent.clarification) {
            Clarification.TIME, Clarification.INVALID_TIME -> "time"; Clarification.DURATION -> "duration"
            Clarification.PLACE, Clarification.PLACE_UNCLEAR -> "place"; else -> "date"
        }
        is Pending.Fill -> "slot" to when (open.slot) { "dest" -> "place"; "query", "text" -> "text"; "song", "fact" -> "title"; else -> open.slot }
        is Pending.Draft -> "slot" to when { open.draft.date == null -> "date"; open.draft.time == null -> "time"; else -> "title" }
        is Pending.Choose, is Pending.Choose2, is Pending.CallChoose, is Pending.AppChoose -> "choice" to ""
        is Pending.ConfirmAction, is Pending.Confirm, is Pending.RunAction, is Pending.Online, is Pending.Organize -> "confirm" to ""
    }

    /** Yes / no / the answer / the pick for the question Iris asked. With nothing open: an option offered earlier may still be on the table. */
    suspend fun answerOpen(open: Pending?, op: String, text: String, lang: String, locale: Locale, say: Say, online: Boolean, last: String?): Reply {
        val de = lang == "de"
        log.netPath = "answer to open question"; log.netPlan = op
        if (open == null) {
            if (op == "op_pick") conv.dialog.choiceFresh()?.let { c ->
                if (c.kind == "contact") phone.choose(conv.offeredContacts, text, de)?.let {
                    if (conv.pending == null) conv.dialog.clearChoice()
                    log.netPath = "pick contact"; log.skill = "call"
                    return it
                }
            }
            return Reply(conv.fallbackMessage(Fallback.Plan.Fragment, de, online, last), ok = false)
        }
        return continueDialog(open, op, text, lang, locale, say) ?: again(open, text, de, say)
    }

    /** [text] is no answer to [open]: asks once more and keeps waiting, unless it says no to all that was offered. */
    suspend fun again(open: Pending, text: String, de: Boolean, say: Say): Reply {
        if (declines(open, text, de)) return Reply(say(Situation.DIALOG_CANCELLED, emptyMap()))
        conv.pending = open
        return Reply(question(open, de, say), ok = false)
    }

    /**
     * "Nein", "keine davon". Waiting for a choice, the network takes every short answer for one, a "no" too; asked as for a yes/no question it
     * knows better. "Nicht die erste" and "nicht Else" rule out one of several, so the others are still open.
     */
    private suspend fun declines(open: Pending, text: String, de: Boolean): Boolean {
        val options = options(open, de)
        if (options.isEmpty() || options.size > 1 && PickTalk.concerns(text, options)) return false
        return BrainRuntime.understand(context, conv.dialog.brainContext("confirm", ""), text)?.act?.let { it.label == "op_deny" && it.p >= CLEAR } == true
    }

    /** What [open] lets the user choose from; empty for a question of another kind. */
    private fun options(open: Pending, de: Boolean): List<Entity> = when (open) {
        is Pending.Choose -> open.calendars.map { Entity("calendar", it.name) }
        is Pending.Choose2 -> listOf(open.first, open.second).map { Entity("function", Fallback.name(it, de)) }
        is Pending.AppChoose -> open.apps.map { Entity("app", it.label) }
        is Pending.CallChoose -> open.entries.map(phone::option)
        else -> emptyList()
    }

    /** The question again, when the answer did not fit. */
    private fun question(open: Pending, de: Boolean, say: Say): String = when (open) {
        is Pending.Fill -> frames.missing(open.frame.label, de) ?: (if (de) "Was genau meinst du?" else "What exactly do you mean?")
        is Pending.Slot -> when (open.intent.clarification) {
            Clarification.TIME, Clarification.INVALID_TIME -> say(Situation.ASK_TIME, emptyMap()); Clarification.DURATION -> say(Situation.ASK_DURATION, emptyMap()); else -> say(Situation.ASK_PLACE, emptyMap())
        }
        is Pending.Draft -> say(when { open.draft.date == null -> Situation.CALENDAR_ASK_DATE; open.draft.time == null -> Situation.ASK_TIME; else -> Situation.CALENDAR_ASK_TITLE }, emptyMap())
        is Pending.CallChoose if open.entries.size == 1 -> phone.question(open.entries, de)
        is Pending.Choose, is Pending.Choose2, is Pending.CallChoose, is Pending.AppChoose -> if (de) "Welche meinst du? Sag zum Beispiel „die zweite“." else "Which one do you mean? Say for example “the second one”."
        else -> if (de) "Sag bitte ja oder nein." else "Please say yes or no."
    }

    /** Carries out the answer; null when it does not fit the question. */
    private suspend fun continueDialog(open: Pending, op: String, input: String, lang: String, locale: Locale, say: Say): Reply? {
        val yes = op == "op_confirm"; val no = op == "op_deny"; val answer = op == "op_answer"; val pick = op == "op_pick"
        fun cancelled() = Reply(say(Situation.DIALOG_CANCELLED, emptyMap()))
        val de = lang == "de"
        return when (open) {
            is Pending.Slot -> if (no) cancelled() else if (answer) SlotFill.apply(open.intent, input)?.let { intents.handle(it, input, lang, locale, say) } else null
            is Pending.Draft -> if (no) cancelled() else if (!answer) null else calendarAnswers.answerDraft(open.draft, input, locale, say)
            is Pending.Choose -> if (no) cancelled() else if (!pick) null else calendarAnswers.pickCalendar(open, input, locale, say)
            is Pending.ConfirmAction -> if (yes) anime.confirmed(open, de) else if (no) cancelled() else null
            is Pending.Fill -> if (no) cancelled() else if (!answer || input.length > 120) null else {
                val value = NetCommands.clean(input).takeIf { it.length >= 2 }
                val frame = open.frame.copy(slots = open.frame.slots + (open.slot to (value ?: input.trim())))
                log.skill = ""
                frames.runFrame(frame, input, lang, locale, say)?.also { if (it.ok) conv.dialog.done(frame, it.text) }
            }
            is Pending.Choose2 -> if (no) cancelled() else {
                val i = when {
                    yes -> 0
                    pick -> PickTalk.pick(input, options(open, de))
                    else -> null
                }
                i?.let { n ->
                    val label = if (n == 0) open.first else open.second
                    val frame = FrameBuilder.fill(FrameBuilder.build(label, open.text), conv.dialog)
                    frames.runStep(frame, open.text, lang, locale, say) ?: Reply(conv.fallbackMessage(Fallback.Plan.Unknown, de, false), ok = false)
                }
            }
            is Pending.Online -> if (yes) { lookups.allow(open.service); rerun(open.rerun) } else if (no) cancelled() else null
            is Pending.AppChoose -> if (no) cancelled() else if (!pick) null else
                PickTalk.pick(input, options(open, de))?.let { index ->
                    val chosen = open.apps[index]
                    answers.openApp(chosen, locale).also { if (it.ok) AppMatch.learn(context, open.heard, chosen.label) }
                }
            is Pending.CallChoose -> if (no) cancelled() else phone.choose(open.entries, input, de)
            is Pending.RunAction -> if (yes) favorites.run(open.action, say) else if (no) cancelled() else null
            is Pending.Confirm -> if (yes) calendarAnswers.save(open, locale, say) else if (no) cancelled() else null
            is Pending.Organize -> if (yes) organizing.confirmed(open, de)
                else if (no) Reply(if (de) "Okay, ich lasse es so, wie es ist." else "Okay, I leave it as it is.") else null
        }
    }

    private companion object {
        const val CLEAR = 0.9f
    }
}
