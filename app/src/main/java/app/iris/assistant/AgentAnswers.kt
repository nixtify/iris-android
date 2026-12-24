package app.iris.assistant

import android.content.Context
import app.iris.agent.AgentResult
import app.iris.agent.AgentSettings
import app.iris.agent.AgentText
import app.iris.agent.AgentTexts
import app.iris.agent.AgentTurns
import app.iris.agent.Connection
import app.iris.agent.DefaultModel
import app.iris.agent.PlainText
import app.iris.agent.host.HostTurn
import app.iris.agent.host.TurnView
import app.iris.brain.BrainRuntime
import app.iris.core.CoreReply
import app.iris.core.EntryCards
import app.iris.persona.PersonaChoice
import app.iris.persona.Personas
import app.iris.skills.OnlineService
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.nlu.Fallback

/**
 * The language model's part of the conversation. Every request goes to the core's `agent_turn` first; the core decides whether the
 * model or the phone answers. Null always means: the phone answers.
 */
internal class AgentAnswers(
    private val context: Context,
    private val conv: Conversation,
    private val log: TurnLog,
    private val lookups: OnlineLookups,
    private val status: MutableStateFlow<String?>,
    /** Shows the card of an app that is about to cover the conversation. */
    private val progress: MutableStateFlow<ChatCard?>,
) {
    private val turns = AgentTurns(context)
    private val history = AgentHistory()
    private val permissions = PermissionCards(context)
    /** Why the model could not answer the current line; it is not asked a second time then. */
    private var failure: String? = null
    /** What the user is told with the phone's answer to the current line: why it is not the model's. */
    private var notice: Notice? = null
    /** The notice under the answers since the model last answered: it is said once, not with every answer. */
    private var saidNotice: String? = null

    /** [phone]: the [text] says that the phone answered. */
    private class Notice(val text: String, val phone: Boolean, val remedy: Remedy? = null)

    /** Where the model's answer to the current line grows. */
    private var text = AgentText()

    @Volatile private var view = LineView()

    /** All lines share one [status], so a cancelled turn that still finishes an action must not set its word beside the next line. */
    private inner class LineView : TurnView {
        override fun status(text: String?) { if (view === this) status.value = text }
        override fun leaving(card: ChatCard) { progress.value = card }
    }

    /** A new line of the user begins; the model's answer to it grows in [text]. */
    fun begin(text: AgentText) { failure = null; notice = null; this.text = text; view = LineView() }

    /** Whether a request goes to the model only when the phone does not understand it. */
    val balanced: Boolean get() = AgentSettings.mode(context) == AgentSettings.Mode.BALANCED

    /** The model's answer to [input], or null when the core gave it to the phone, or the model failed and the phone steps in. */
    suspend fun turn(input: String, lang: String): Reply? {
        if (Connection.online(context)) DefaultModel.lookUp(context)
        return ask(input, lang, AgentSettings.mode(context))
    }

    /** The phone's assistant could not answer [input] and asks the model itself: here a failure is the answer. */
    suspend fun handOver(input: String, lang: String): Reply {
        if (failure == null) ask(input, lang, AgentSettings.Mode.AI_FIRST)?.let { return it }
        notice = null
        log.route = "ai_failed"; log.reason = failure.orEmpty()
        return failed(AgentTexts(context, lang), failure ?: "network")
    }

    /** Nobody answered and nothing was done: why, what helps, and the line can be sent again. */
    private fun failed(texts: AgentTexts, error: String): Reply =
        Reply(texts.failure(if (error == "network" && !Connection.online(context)) "offline" else error), ok = false, remedy = remedy(texts, error), retry = true)

    private fun remedy(texts: AgentTexts, error: String): Remedy? = Remedy.AI_SETTINGS.takeIf { texts.needsTheUser(error) }

    private suspend fun ask(input: String, lang: String, mode: AgentSettings.Mode): Reply? {
        val settings = AgentSettings.settings(context, mode)
        val online = mode != AgentSettings.Mode.LOCAL
        val request = JSONObject().put("text", input.trim()).put("lang", lang).put("online", Connection.online(context))
            .put("settings", settings).put("options", AgentSettings.options(context))
            .put("memory", if (online && MemoryStore.useMemory(context)) MemoryDoc.forPrompt(MemoryStore.read(context)) else "")
            .put("persona", PersonaChoice.request(context))
            .put("history", if (online) history.forModel(settings.getJSONObject("models").toString()) else JSONArray())
        val host = HostTurn(context, lang, view, text)
        status.value = null
        val answered = turns.turn(request, host)
        status.value = null
        if ((answered as? AgentResult.Turn)?.done?.personaFellBack == true) withContext(Dispatchers.IO) { PersonaChoice.settle(context, Personas.load(lang)) }
        return when (val result = answered) {
            null -> null
            is AgentResult.Local -> {
                log.reason = result.reason
                if (result.reason == "offline") failure = "offline"
                if (result.offline) notice = Notice(AgentTexts(context, lang).offline(), phone = true)
                null
            }
            // what the model wrote before it failed stays until the phone's answer is there
            is AgentResult.Turn -> if (result is AgentResult.Failed && phoneTakesOver(result, lang)) null.also { host.text.working() } else finish(result, host)
        }
    }

    /** Whether the phone takes the whole request after a failure: a lookup may run twice, anything else would be done twice. */
    private fun phoneTakesOver(result: AgentResult.Failed, lang: String): Boolean {
        failure = result.error
        if (result.fallback == AgentResult.Fallback.ERROR || result.done.actions.any { it.mayHaveChanged }) return false
        val texts = AgentTexts(context, lang)
        notice = when {
            result.fallback == AgentResult.Fallback.LOCAL_WITH_NOTICE -> Notice(if (Connection.online(context)) texts.unreachable() else texts.offline(), phone = true)
            texts.needsTheUser(result.error) -> Notice(texts.failure(result.error), phone = false, remedy(texts, result.error))
            else -> null
        }
        // the user's line asked for what the model looked up, whoever answers it now
        keepPrivate(result.done)
        return true
    }

    /** What the turn's actions tell about the user stays out of the conversation log. */
    private fun keepPrivate(done: AgentResult.Done) = done.actions.forEach { log.holds += Privacy.ofAction(it.id); log.places += Privacy.places(it) }

    /** [told]: the first so many actions were done before the question the user just answered; what they lack was shown with it. */
    private fun finish(result: AgentResult.Turn, host: HostTurn, told: Int = 0): Reply {
        val texts = AgentTexts(context, host.lang)
        val done = result.done
        log.skill = "agent"; log.reason = result.reason
        log.netPath = "agent (${done.actions.joinToString(",") { it.id }.ifBlank { "no tools" }})"
        log.holds += history.holds()
        keepPrivate(done)
        // what the phone still lacks for a ring stands below, whatever else is shown
        val shown = shown(done, host)
        val cards = cards(shown, host).takeLast(MAX_CARDS) + permissions.of(done.actions.drop(told), host.rings())
        fun reply(text: String, ok: Boolean = true) = Reply(text, ok = ok, card = cards.firstOrNull(), moreCards = cards.drop(1))
        return when (result) {
            is AgentResult.Answer -> {
                log.route = "ai"
                reply(PlainText.of(result.text) + if (result.truncated) " " + texts.truncated() else "").copy(informed = result.informed)
            }
            is AgentResult.Confirm -> {
                log.route = "ai"; log.netPath += " asks before ${result.id}"
                log.holds += Privacy.ofAction(result.id)
                val service = OnlineService.LYRICS.takeIf { result.id == "lyrics.show" }
                val question = service?.let { lookups.question(it, host.locale) } ?: texts.question(result.id, result.args)
                conv.pending = Pending.AgentConfirm(question, host.lang, service, told = done.actions.size)
                reply(question).copy(before = PlainText.of(host.text.state.value.text), informed = result.informed)
            }
            is AgentResult.Failed -> {
                log.route = "ai_failed"; log.netPath += " failed: ${result.error}"
                // a turn the core did not finish does not say what it did; the phone knows whether something was begun and whether it worked.
                // Otherwise the results count: a timer that was refused was written and taken back, which the phone saw as two successes
                val broken = result.error == AgentTurns.CORE_FAILED
                // lookups change nothing: after them there is nothing to be careful about when the user asks again
                val begun = done.actions.any { it.changes } || broken && host.acted
                val worked = done.actions.any { it.changes && it.ok } || broken && host.succeeded
                val named = shown.filter { it.action.changes }.mapNotNull { it.reply?.text?.takeIf(String::isNotBlank) }
                if (!begun) failed(texts, result.error).copy(card = cards.firstOrNull(), moreCards = cards.drop(1))
                else reply(texts.failedAfter(result.error, named, worked), ok = false).copy(remedy = remedy(texts, result.error))
            }
        }
    }

    /** What came of an [action]: the [cards] of one the phone carried out, or the [reply] of the core's skill. */
    private class Shown(val action: AgentResult.Action, val cards: List<ChatCard>?, val reply: CoreReply?)

    /** The actions in the order in which the model asked for them: of lookups that ran at the same time, any may have finished first. */
    private fun shown(done: AgentResult.Done, host: HostTurn): List<Shown> {
        // From the end: after a yes, [done] also names what came before the question, whose cards are in the answer that asked it.
        val replies = done.replies.toMutableList()
        return done.actions.asReversed().map { action ->
            val cards = host.cardsOf(action)
            Shown(action, cards, if (cards == null && action.ok) replies.removeLastOrNull() else null)
        }.asReversed()
    }

    private fun cards(shown: List<Shown>, host: HostTurn): List<ChatCard> {
        val ordered = shown.flatMap { one ->
            one.cards ?: listOfNotNull(one.reply?.takeIf { it.entries.isNotEmpty() }?.let { EntryCards.card(context, it.entries, host.german, it.cardTitle) })
        }
        // a turn the core did not finish names no actions
        return (ordered + host.cards()).distinct()
    }

    /**
     * The user's answer to the question before an action. A yes or no goes to the core. A word or two that is neither gets the question
     * again; a whole sentence is a new request (null), and the action is not carried out.
     */
    suspend fun answer(open: Pending.AgentConfirm, input: String): Reply? {
        val texts = AgentTexts(context, open.lang)
        val yes = when {
            EntryCards.isDismissal(input) -> false
            else -> BrainRuntime.understand(context, conv.dialog.brainContext("confirm", ""), input)?.act?.takeIf { it.p >= SURE }?.let { act ->
                when (act.label) { "op_confirm" -> true; "op_deny" -> false; else -> null }
            }
        }
        if (yes == null && Fallback.wordCount(input) <= 2) { log.skill = "agent"; conv.pending = open; return Reply(texts.yesOrNo(open.question), ok = false) }
        conv.pending = null
        if (yes == null) { turns.drop(); return null }
        if (yes) open.service?.let(lookups::allow)
        val host = HostTurn(context, open.lang, view, text)
        val result = turns.confirm(yes, host)
        if (result is AgentResult.Failed) failure = result.error
        // The phone cannot take over a bare "yes", and it is nothing to send again.
        if (result is AgentResult.Turn && (yes || result !is AgentResult.Failed)) return finish(result, host, open.told).copy(retry = false)
        // after a no there is nothing left to do, whatever the model would have said
        log.skill = "agent"
        return if (yes) Reply(texts.failure(failure ?: "protocol"), ok = false).also { log.route = "ai_failed" } else Reply(texts.declined())
    }

    /** The user dismissed the question before an action. Returns at once. */
    fun drop() = turns.drop()

    /** Keeps the finished line for the model's next turn. */
    fun remember(input: String, reply: Reply) {
        if (AgentSettings.noModel(context) != null || !reply.ok) return
        if (log.skill == "agent") return history.add(input, reply.text, log.skills, reply.informed)
        val question = Privacy.question(log.skills, input, log.places)
        if (question == Privacy.HIDDEN) return
        val answer = Privacy.answer(log.skills, reply.text).let { if (it == Privacy.HIDDEN) AgentTexts(context, if (Locale.getDefault().language == "de") "de" else "en").answeredOnThePhone(PhoneLookup.action(log)) else it }
        history.add(question, answer, emptySet())
    }

    /** [reply] as the user gets it: with why the phone answered, and a [hint] about a setting, which is for reading only. */
    fun withNotice(reply: Reply, hint: String?): Reply {
        // the phone may have given the question to the research AI: then the answer is not the phone's
        val now = notice?.takeUnless { it.phone && log.route == "ai" }
        val heard = now != null && now.text != saidNotice
        if (now != null) saidNotice = now.text else if (notice == null && log.route == "ai") saidNotice = null
        if (now == null && hint == null) return reply
        val said = reply.spoken ?: reply.text
        return reply.copy(
            text = if (hint == null) reply.text else listOfNotNull(reply.text.takeUnless { reply.quiet || it.isBlank() }, hint).joinToString("\n\n"),
            spoken = if (now != null && heard) listOf(now.text, said).filter { it.isNotBlank() }.joinToString(" ") else said,
            quiet = reply.quiet && hint == null, notice = now?.text, remedy = reply.remedy ?: now?.remedy,
        )
    }

    /** Whether asking the chosen model for something extra makes sense now: there is a connection, and it did not just fail on this line. */
    fun reachable(): Boolean = failure == null && Connection.online(context)

    private companion object {
        /** Below this a "yes" is not sure enough to act on. */
        const val SURE = 0.6f
        /** A question about two or three things shows a card for each. A missing permission is shown besides. */
        const val MAX_CARDS = 3
    }
}
