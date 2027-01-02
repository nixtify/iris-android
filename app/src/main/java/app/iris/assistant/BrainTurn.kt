package app.iris.assistant

import android.content.Context
import app.iris.agent.AiConsent
import app.iris.brain.BrainRuntime
import app.iris.brain.Understanding
import app.iris.log.IrisLog
import java.time.LocalDate
import java.util.Locale
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.dialog.Carry
import org.stypox.dicio.iris.dialog.Ellipsis
import org.stypox.dicio.iris.dialog.FrameBuilder
import org.stypox.dicio.iris.memory.SharedTurns
import org.stypox.dicio.iris.memory.TurnRoute
import org.stypox.dicio.iris.nlu.Fallback
import org.stypox.dicio.iris.nlu.Prediction
import org.stypox.dicio.iris.provider.CloudBrain

/**
 * One turn of the on-device network: the conversation state and the sentence go to the network; it names the function or
 * the context operation and, per value, where it comes from. This only carries out that decision: no keyword decides
 * anything here. When the network is not sure, Iris asks back or (only with the user's consent) asks the online AI.
 */
internal class BrainTurn(
    private val context: Context,
    private val conv: Conversation,
    private val log: TurnLog,
    private val ai: OnlineAi,
    private val frames: FrameRunner,
    private val questions: OpenQuestions,
    private val shown: ShownAnswers,
) {
    /**
     * Whether [text] only points back at what the phone just answered ("und übermorgen?", "die dritte", "nochmal"). The model does not know
     * that answer, and the core judges a sentence without the conversation, so it would take these for something new.
     */
    suspend fun refersBack(text: String, lang: String): Boolean {
        if (!conv.phoneAnswered) return false
        val dialog = conv.dialog
        val act = BrainRuntime.understand(context, dialog.brainContext().copy(lang = lang), text)?.takeUnless { it.rulesOut }?.act ?: return false
        return act.p >= NET_MIN_CONFIDENCE && when (act.label) {
            "op_revise" -> dialog.lastFrameFresh() != null
            "op_list" -> dialog.brainContext().shown.isNotEmpty()
            "op_repeat", "op_say_again" -> dialog.replyFresh() != null
            else -> false
        }
    }

    suspend fun turn(text: String, lang: String, locale: Locale, say: Say, originalInput: String = text): Reply {
        val de = lang == "de"
        val today = LocalDate.now()
        val dialog = conv.dialog
        val open = conv.pending; conv.pending = null
        val (exp, slot) = questions.expectation(open)
        var u = BrainRuntime.understand(context, dialog.brainContext(exp, slot).copy(lang = lang), text)
            ?: return Reply(if (de) "Das Netz konnte nicht geladen werden." else "The network could not be loaded.", ok = false).also { log.route = "error"; log.reason = "net_unavailable"; log.netPath = "net unavailable" }
        // A whole new question while one of ours is open ("Brauche ich heute einen Regenschirm?" after "Für welche Stadt?"):
        // the network, asked without the open question, knows what it is; then the question is dropped.
        if (open != null && u.act.label.startsWith("op_") && u.act.label !in setOf("op_confirm", "op_deny", "op_answer", "op_pick")) {
            BrainRuntime.understand(context, dialog.brainContext().copy(lang = lang), text)
                ?.takeIf { !it.act.label.startsWith("op_") && it.act.label != "none" && it.act.p >= NET_MIN_CONFIDENCE }
                ?.let { u = it; log.netPath = "question dropped for a new request" }
        }
        log.netTop = u.acts.joinToString(" ") { "${it.label}@${(it.p * 100).toInt()}" }
        val heads = u.heads.filterValues { it.p >= 0.5f && it.label != "none" }.mapValues { it.value.label }
        log.netHeads = (if (exp.isNotEmpty()) "expect=$exp${if (slot.isNotEmpty()) ":$slot" else ""} " else "") + heads.entries.joinToString(" ") { "${it.key}=${it.value}" } + " | ctx: " + dialog.summary(exp, slot)
        log.netPath = "net"
        if (u.rulesOut) ruledOut(open, u.act, text, lang, say)?.let { return it }
        val online = AiConsent.given(context)
        val lastLabel = dialog.lastFrameFresh()?.label
        val act = u.act
        IrisLog.d("Brain", "act=${act.label} p=${"%.2f".format(act.p)} exp=$exp")
        val ranking = u.acts.map { Prediction(it.label, it.p) }
        // A follow-up to an answer of the online AI ("and the fifth one?") belongs to that conversation, not to a local list or a question back.
        val aiTurn = SharedTurns.lastRoute() == TurnRoute.CLOUD && ai.answeredRecently()
        val vague = act.label == "none" || act.p < NET_MIN_CONFIDENCE || act.label in setOf("op_list", "op_revise", "op_repeat", "op_say_again", "op_pick", "op_answer") || act.label.startsWith("smalltalk")
        if (open == null && online && aiTurn && vague && ai.takesFollowUps) {
            log.netPath = "online AI (follow-up)"; log.netPlan = "follow-up of the AI turn"
            // a follow-up to a researched answer goes to the research AI again, with the question it refers to
            val prev = ai.lastResearch?.takeIf { ai.answeredRecently() && CloudBrain.researchEnabled(context) }
            if (prev != null) return ai.askResearch(originalInput, lang, previous = prev).also { log.reason = "follow_up_research" }
            return ai.askProvider(originalInput, lang).also { log.route = if (log.route == "ai_failed") log.route else "ai"; log.reason = "follow_up" }
        }
        if (open == null && !u.rulesOut && !act.label.startsWith("op_") && (act.p < NET_MIN_CONFIDENCE || act.label == "none" || Clarifier.ambiguous(ranking))) {
            val candidates = Clarifier.offers(ranking, originalInput, de, heads)
            if (conv.cloudsEnabled() && candidates.isNotEmpty()) return conv.offer(candidates, Reply("", ok = false))
        }
        if (act.p < NET_MIN_CONFIDENCE || act.label == "none") {
            // Not sure: a short reply to an open question stays open; everything else is asked back or goes to the online AI.
            if (open != null && Fallback.wordCount(text) <= 3) conv.pending = open
            return unsure(u, originalInput, lang, online)
        }
        fun nothingToRefer(): Reply = Reply(conv.fallbackMessage(Fallback.Plan.Fragment, de, online, lastLabel), ok = false).also { log.netPlan = "nothing to refer to" }
        return when (act.label) {
            "op_confirm", "op_deny", "op_answer", "op_pick" -> questions.answerOpen(open, act.label, text, lang, locale, say, online, lastLabel)
            "op_repeat" -> dialog.lastFrameFresh()?.let { last -> log.netPath = "repeat action ${last.label}"; log.netPlan = "op_repeat"; frames.runStep(last, text, lang, locale, say) } ?: nothingToRefer()
            "op_say_again" -> dialog.replyFresh()?.let { log.holds += conv.lastSkills; log.action = conv.lastAction; log.netPath = "repeat text"; log.netPlan = "op_say_again"; Reply(it) } ?: nothingToRefer()
            "op_list" -> shown.askShown(heads, text, de)?.also { log.netPath = "list memory"; log.netPlan = "op_list nav=${heads["nav"]} attr=${heads["attr"]}" } ?: nothingToRefer()
            "op_revise" -> {
                val last = dialog.lastFrameFresh()
                val merged = last?.let { Ellipsis.apply(it, text, today, heads) }
                if (merged == null) nothingToRefer()
                else { log.netPath = "revise ${last.label}"; log.netPlan = "op_revise"; frames.runStep(merged, text, lang, locale, say) ?: nothingToRefer() }
            }
            else -> {
                val frame = Carry.apply(FrameBuilder.fill(FrameBuilder.build(act.label, text, today, heads), dialog), dialog)
                log.netPlan = "Run ${act.label}"
                // Uncertain choices have already returned above; this path runs the selected function once.
                frames.runStep(frame, text, lang, locale, say) ?: Reply((if (de) "Das Netz hat „${act.label}“ erkannt, dafür kann ich noch nichts ausführen." else "The network recognised “${act.label}”, but I cannot run that yet."), ok = false)
            }
        }
    }

    /**
     * "Nicht die erste", "bitte nicht nach Köln", "nicht nochmal": what is found in [text] is just what is not meant, so nothing is done with
     * it. The open question is asked again, also when only one option is left; a request of its own drops it and starts afresh. Null: the
     * turn goes on, because it is a plain no or nothing would be done anyway.
     */
    private suspend fun ruledOut(open: Pending?, act: Understanding.Scored, text: String, lang: String, say: Say): Reply? {
        val label = act.label
        val request = !label.startsWith("op_") && label != "none" && act.p >= NET_MIN_CONFIDENCE
        if (label == "op_deny" || open == null && !request && label !in POINTS_BACK) return null
        log.netPath = "rules out"; log.netPlan = label
        return when {
            open == null -> Reply(say(Situation.DIALOG_CANCELLED, emptyMap()))
            request -> questions.rerun(text)
            else -> questions.again(open, text, lang == "de", say)
        }
    }

    /** The network is not sure: ask back between two near candidates, say what is missing, or hand over to the online AI (only with consent). */
    private suspend fun unsure(u: Understanding, text: String, lang: String, online: Boolean): Reply {
        val de = lang == "de"
        // what the sentence rules out is no reading to offer: a "yes" or a tap would do just that
        val top = if (u.rulesOut) emptyList() else u.acts.filter { !it.label.startsWith("op_") }.map { Prediction(it.label, it.p) }
        val last = conv.dialog.lastFrameFresh()?.label
        val plan = Fallback.plan(top, text, last)
        val readings = Clarifier.offers(top, text, de, u.heads.filterValues { it.p >= .5f && it.label != "none" }.mapValues { it.value.label })
        log.netPlan = when (plan) { is Fallback.Plan.Clarify -> "Clarify ${plan.first}/${plan.second}"; is Fallback.Plan.Suggest -> "Suggest ${plan.labels.joinToString("/")}"; is Fallback.Plan.Knowledge -> "Knowledge"; is Fallback.Plan.Fragment -> "Fragment"; is Fallback.Plan.Unknown -> "Unknown"; is Fallback.Plan.Run -> "Run" }
        // Knowledge and web questions: with the online AI allowed they go there straight away, whatever the near misses were.
        if (online && ai.takesKnowledge && plan !is Fallback.Plan.Run && askedKnowledge(text))
            return ai.askProvider(text, lang, research = true).also { log.netPath = "online AI (knowledge)"; log.reason = "ai_knowledge" }
        return when (plan) {
            is Fallback.Plan.Clarify -> { conv.pending = Pending.Choose2(plan.first, plan.second, text); conv.offer(readings, Reply(conv.fallbackMessage(plan, de, online), ok = false)) }
            // Paid requests only for what is worth one: noise from the recogniser is asked back locally.
            is Fallback.Plan.Knowledge, is Fallback.Plan.Unknown, is Fallback.Plan.Suggest ->
                if (online && Fallback.worthCloud(plan, text)) ai.askProvider(text, lang, research = plan is Fallback.Plan.Knowledge).also { log.netPath = "online AI" }.let { if (plan is Fallback.Plan.Suggest) conv.offer(readings, it) else it }
                else if (online) conv.offer(readings, Reply(conv.fallbackMessage(plan, de, false, last), ok = false)).also { log.route = "local"; log.reason = "not_worth_cloud" }
                else conv.offer(readings, Reply(conv.fallbackMessage(plan, de, false, last), ok = false)).also { log.route = "no_online"; log.reason = "no_local_match" }
            else -> conv.offer(readings, Reply(conv.fallbackMessage(plan, de, online, last), ok = false)).also { log.route = "no_local"; log.reason = "unsure" }
        }
    }

    /** A real question or an explicit request to look something up: several words, a question word or "search", and none of the phone's own topics. */
    private fun askedKnowledge(text: String): Boolean {
        val t = text.trim()
        if (Fallback.wordCount(t) < 4) return false
        if (OWN_TOPICS.containsMatchIn(t)) return false
        return Fallback.isQuestion(t) || OnlineAi.WEB_REQUEST.containsMatchIn(t)
    }

    private companion object {
        /** Below this the network is not sure enough to act: a question back, or the online AI (only with the user's consent). */
        const val NET_MIN_CONFIDENCE = 0.60f
        /** What does something again, or with something else, because of an earlier turn. */
        val POINTS_BACK = setOf("op_repeat", "op_revise", "op_pick")
        val OWN_TOPICS = Regex("(?iu)\\b(wecker|timer|erinner\\w*|termin\\w*|kalender|wetter|stundenplan|stunde|hausaufgabe\\w*|raum|anime|folge|lied|song|musik|anruf\\w*|ruf\\w* an|navig\\w*|aufgabe\\w*|liste|notiz|alarm|reminder|weather|timetable|lesson|homework|calendar|appointment|call|navigate|task|note)\\b")
    }
}
