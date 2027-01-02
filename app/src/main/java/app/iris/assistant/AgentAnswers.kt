package app.iris.assistant

import android.content.Context
import app.iris.agent.AgentResult
import app.iris.history.KeptHistory
import app.iris.agent.AgentSettings
import app.iris.agent.AgentText
import app.iris.agent.AgentTexts
import app.iris.agent.AgentTurns
import app.iris.agent.Connection
import app.iris.agent.DefaultModel
import app.iris.agent.HiddenNames
import app.iris.agent.PlainText
import app.iris.agent.Thinking
import app.iris.agent.host.HostTurn
import app.iris.agent.host.TurnView
import app.iris.brain.BrainRuntime
import app.iris.core.CoreBridge
import app.iris.core.CoreReply
import app.iris.core.CoreWorkspace
import app.iris.draft.DraftOutcome
import app.iris.draft.RebuildNotice
import app.iris.core.EntryCards
import app.iris.persona.PersonaChoice
import app.iris.persona.Personas
import app.iris.skills.OnlineService
import app.iris.skills.Polite
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import com.anisync.android.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import uniffi.iris_ffi.Interjection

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
    private val kept = KeptHistory.of(context)
    private val clock = TalkClock()
    /** The place of the current line in the kept conversation, until its answer is written there; null when it is not kept. */
    private var said: Long? = null
    /** The words kept there: of a tapped offer they are not what the user sent with this turn. */
    private var line = ""
    /** [KeptHistory.deletions] when the current line came in. */
    private var era = 0
    /** Who the model's answer to the current line came from. */
    private var answeredBy: JSONObject? = null
    private val permissions = PermissionCards(context)
    private val questions = AgentQuestions()
    private val turns = AgentTurns(context, questions::update)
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
    /** The turns the model works on, by where their answers grow. */
    private val hosts = ConcurrentHashMap<AgentText, HostTurn>()
    /** The lines the model is to get as soon as it is their turn, by where their answers grow. */
    private val expected = ConcurrentHashMap.newKeySet<AgentText>()
    /** What the user said into the current line: what its answer is about too, and what nobody answered. */
    private var heard = emptyList<String>()
    private var unheard = emptyList<String>()

    @Volatile private var view = LineView()

    /** All lines share one [status], so a cancelled turn that still finishes an action must not set its word beside the next line. */
    private inner class LineView : TurnView {
        /** The step it is at, also while an earlier line has the screen: a ticked action begins before that one is put away. */
        @Volatile var word: String? = null
            private set
        override fun status(text: String?) { word = text; if (view === this) status.value = text }
        override fun leaving(card: ChatCard) { if (view === this) progress.value = card }
    }

    /** A new line of the user begins; the model's answer to it grows in [text]. */
    fun begin(text: AgentText) { failure = null; notice = null; heard = emptyList(); unheard = emptyList(); this.text = text; view = LineView(); clock.line() }

    /** The user deleted all conversations while this line ran: nothing of it is written down any more. */
    val deletedMeanwhile: Boolean get() = kept.deletions != era

    /** When this conversation began. */
    val beganAt: Long get() = clock.beganAt

    /**
     * The line [input] is about to be handled. [hidden]: the chat does not show it, such as what a tick stands for. Returns what was
     * kept of it, null when nothing was.
     */
    suspend fun writeDown(input: String, hidden: Boolean = false): KeptHistory.Kept? {
        said = null; answeredBy = null; line = input.trim(); era = kept.deletions
        if (line.isEmpty()) return null
        val mode = AgentSettings.mode(context)
        val provider = if (mode == AgentSettings.Mode.LOCAL || AgentSettings.noModel(context) != null) null
            else AgentSettings.settings(context, mode).optJSONObject("model")?.optJSONObject("provider")
        return kept.asked(line, provider, hidden).also { said = it?.place }
    }

    /** A line whose answer grows in [text] was sent, and waits for the ones before it. Where the phone comes first, it does not go to the model. */
    fun expect(text: AgentText) { if (!balanced) expected += text }
    /** That line does not wait for the model any more. */
    fun expectNoMore(text: AgentText) { expected -= text }
    /** The line that is answered now does not go to the model, or not before the phone has tried. */
    fun thePhonesTurn() = expectNoMore(text)

    /**
     * The user says [words] into the line whose answer grows in [text]. Suspends until the model has the line and them. Anything but
     * [Interjection.REFUSED], which comes when it has just finished: it answers them there. Null: it does not work on that line.
     */
    suspend fun interject(text: AgentText, words: String, stops: () -> Unit): Interjection? {
        while (true) {
            val host = hosts[text]
            if (host == null && text !in expected) return null
            host?.let { turns.interject(it, words, stops) }?.let { return it }
            delay(AGAIN_MS)
        }
    }

    /** The user stops the work on the line whose answer grows in [text]. False: the model does not work on it yet, or not any more. */
    suspend fun stop(text: AgentText): Boolean = hosts[text]?.let { turns.stop(it) } ?: false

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

    /** The model took a question back, because the user said no or wanted something else, and failed before it went on. */
    private fun declinedOnly(texts: AgentTexts, error: String): Reply {
        log.skill = "agent"; log.route = "ai_failed"
        return failed(texts, error).let { it.copy(text = texts.declined() + " " + it.text, retry = false) }
    }

    private fun remedy(texts: AgentTexts, error: String): Remedy? = Remedy.AI_SETTINGS.takeIf { texts.needsTheUser(error) }

    /** What the user let Iris know about them: their rules for lists, and the memory while it is on. */
    private fun known(lang: String): String {
        val rules = IrisCloudPreferences.aiRulesToSend(context).trim().ifEmpty { null }?.let(AgentTexts(context, lang)::listRules)
        val memory = if (MemoryStore.useMemory(context)) MemoryDoc.forPrompt(MemoryStore.read(context)) else ""
        return listOfNotNull(rules, memory.ifBlank { null }).joinToString("\n")
    }

    /** Who speaks. Without the core there is no turn either, and [turns] deals with that. */
    private fun persona(): JSONObject = try { PersonaChoice.request(context) } catch (e: LinkageError) { JSONObject() }

    private suspend fun ask(input: String, lang: String, mode: AgentSettings.Mode): Reply? {
        val settings = AgentSettings.settings(context, mode)
        val online = mode != AgentSettings.Mode.LOCAL
        val request = JSONObject().put("text", input.trim()).put("lang", lang).put("online", Connection.online(context))
            .put("settings", settings).put("options", AgentSettings.options(context))
            .put("memory", if (online) known(lang) else "")
            .put("persona", withContext(Dispatchers.IO) { persona() })
            // the core reads what was said before from the kept conversation
            .putOpt("said", if (online) said else null)
            .putOpt("privacy", if (online) HiddenNames.forCore(context) else null)
            .put("began_at", clock.beganAt)
        var open = emptyList<AgentQuestions.Asked>()
        var asked: AgentQuestions.Asked? = null
        val host = HostTurn(context, lang, view, text)
        status.value = null
        hosts[text] = host
        val answered = try {
            turns.turn(request, host) { questions.begin(); open = questions.all(); asked = questions.last(); host.draftStep = questions.draftStep }
        } finally { hosts -= text; expected -= text }
        status.value = null
        keepSaid(answered, host)
        // the settings say so, and the next request is asked as they show it
        (answered as? AgentResult.Turn)?.done?.unknownLevel?.let { Thinking.turnOff(context, it) }
        if ((answered as? AgentResult.Turn)?.done?.personaFellBack == true) withContext(Dispatchers.IO) { PersonaChoice.settle(context, Personas.load(context, lang)) }
        return when (val result = answered) {
            null -> null
            is AgentResult.Local -> {
                log.reason = result.reason
                if (result.reason == "offline") {
                    failure = "offline"
                    asked?.let { withoutTheModel(it, input, "offline") }?.let { return it }
                }
                if (result.offline) notice = Notice(AgentTexts(context, lang).offline(), phone = true)
                null
            }
            is AgentResult.Turn -> {
                if (result is AgentResult.Failed) {
                    failure = result.error
                    // a question that is gone now was answered with these words, however long ago it was asked: they are no request for the phone.
                    // a core that broke lost every question, answered or not: then they are only taken for an answer right after it
                    val broken = result.error == AgentTurns.CORE_FAILED
                    val answered = if (broken) asked else open.firstOrNull { questions.now(it) == null }
                    // the model took the words for a change to a proposal, which waits under another id: they are no request for the phone either,
                    // and no answer that is still to be judged
                    val change = if (broken) null else open.firstNotNullOfOrNull { was -> questions.now(was)?.takeIf { it.id != was.id } }
                    if (change != null) {
                        if (result.done.actions.isNotEmpty() || host.acted) return finish(result, host)
                        log.skill = "agent"; log.route = "ai_failed"
                        return failed(AgentTexts(context, change.lang), result.error)
                    }
                    if (result.done.actions.isEmpty() && !host.acted && !host.stored) {
                        (answered ?: asked?.let { questions.now(it) ?: it })?.let { withoutTheModel(it, input, result.error) }?.let { return it }
                        if (answered != null && !broken) return declinedOnly(AgentTexts(context, answered.lang), result.error)
                    }
                    if (answered == null && phoneTakesOver(result, host)) return null
                }
                finish(result, host)
            }
        }
    }

    /** Sorts what was said into the turn of [host]: answered with it, or still to be answered. A core that broke answered none of it. */
    private fun keepSaid(result: AgentResult?, host: HostTurn) {
        val turn = result as? AgentResult.Turn
        unheard = if (turn is AgentResult.Failed && turn.error == AgentTurns.CORE_FAILED) host.interjections.toList() else turn?.unheard.orEmpty()
        heard = host.interjections - unheard.toSet()
    }

    /** A question the user ticked: the core knows of it already, whatever Iris is still busy with. */
    class Tick internal constructor(internal val id: String, internal val host: HostTurn, internal val view: TurnView, internal val running: AgentTurns.Running, /** Completes once the action was carried out and the model is asked for its answer. */ val done: Deferred<Unit>)

    /**
     * The user ticked the question [id]. That counts at once, also while a turn runs; [respond] then says what came of it, in [text]. Null
     * when there is nothing to tick: it is not open any more, or it was ticked before.
     */
    fun confirm(id: String, text: AgentText): Tick? {
        val asked = questions.tick(id) ?: return null
        val view = LineView()
        val host = HostTurn(context, asked.lang, view, text).also { it.draftStep = asked.question.draft?.step }
        val done = CompletableDeferred<Unit>()
        hosts[text] = host
        val running = turns.confirm(id, host, done = { questions.over(id); done.complete(Unit) }) { result ->
            if (result is AgentResult.Failed && result.error == EXPIRED) questions.expire(id)
            if (result is AgentResult.Stopped) questions.untick(id)
        }
        return Tick(id, host, view, running, done)
    }

    /** The answer to the [tick] is the line that counts from now on. */
    fun begin(tick: Tick) { begin(tick.host.text); view = tick.view as LineView; status.value = view.word }

    /**
     * What Iris says after the ticked action. Null when nothing came of the tick: the running turn had carried the action out or closed it,
     * and its answer says so, or it was too late, which the panel says.
     */
    suspend fun respond(tick: Tick): Reply? {
        val result = try { turns.await(tick.running) } finally { hosts -= tick.host.text }
        status.value = null
        keepSaid(result, tick.host)
        val nothing = result is AgentResult.Failed && result.error in NOTHING_TICKED || result is AgentResult.Stopped && result.done.actions.isEmpty()
        return if (result !is AgentResult.Turn || nothing) null.also {
            // nothing answers it, but what was said into it stands in the chat
            said?.let { kept.answered(it, null, heard) }
            if (result == null) questions.update(null)
        }
        else finish(result, tick.host).copy(retry = false)
    }

    /** Nobody gets to see what comes of the [tick]. */
    fun leave(tick: Tick) = turns.leave(tick.running)

    /** What the model is told the user said when they ticked. */
    fun ticked(tick: Tick): String = tick.host.string(R.string.agent_history_ticked)

    /** Whether the phone takes the whole request after a failure: a lookup may run twice, anything else would be done twice. */
    private fun phoneTakesOver(result: AgentResult.Failed, host: HostTurn): Boolean {
        if (result.fallback == AgentResult.Fallback.ERROR || result.done.actions.any { it.mayHaveChanged }) return false
        val texts = AgentTexts(context, host.lang)
        notice = when {
            result.fallback == AgentResult.Fallback.LOCAL_WITH_NOTICE -> Notice(if (Connection.online(context)) texts.unreachable() else texts.offline(), phone = true)
            texts.needsTheUser(result.error) -> Notice(texts.failure(result.error), phone = false, remedy(texts, result.error))
            else -> null
        }
        // the phone answers the request as it was, so what was said into it is a request of its own
        unheard = host.interjections.toList(); heard = emptyList()
        // the user's line asked for what the model looked up, whoever answers it now
        keepPrivate(result.done, host)
        return true
    }

    /**
     * What the turn's actions tell about the user stays out of the conversation log. So does what the phone only looked up before one: when
     * two contacts fit, nobody is called, but the model asks with both names.
     */
    private fun keepPrivate(done: AgentResult.Done, host: HostTurn) {
        (done.actions + host.prepared()).forEach { log.holds += Privacy.ofAction(it.id); log.places += Privacy.places(it) }
        if (host.sawOwnData) log.holds += Privacy.LOCAL
    }

    private fun finish(result: AgentResult.Turn, host: HostTurn): Reply {
        val texts = AgentTexts(context, host.lang)
        val done = result.done
        log.skill = "agent"; log.reason = result.reason
        log.netPath = "agent (${done.actions.joinToString(",") { it.id }.ifBlank { "no tools" }})"
        log.holds += done.historyMarks
        answeredBy = done.provider
        keepPrivate(done, host)
        // what the phone still lacks for a ring stands below, whatever else is shown
        val shown = shown(done, host)
        // a turn the core did not finish names no actions
        val cards = (cards(shown, host.german) + host.cards()).distinct().takeLast(MAX_CARDS) + permissions.of(done.actions, host.rings())
        // what the core's skills say about what was changed, where the model does not
        val named = shown.filter { it.action.changes }.mapNotNull { it.reply?.text?.takeIf(String::isNotBlank) }
        // what became of a draft, after a yes by tick or by voice
        val outcome = DraftOutcome.of(done)
        val rebuilt = when (outcome) {
            DraftOutcome.Kept -> host.draftStep?.let { RebuildNotice.Kept(it) }
            is DraftOutcome.Discarded -> outcome.undone.takeIf { it.isNotEmpty() }?.let(RebuildNotice::TakenBack)
            is DraftOutcome.Blocked -> null.also { questions.blocked(outcome.conflicts) }
            null -> null
        }
        fun reply(text: String, ok: Boolean = true) = Reply(text, ok = ok, card = cards.firstOrNull(), moreCards = cards.drop(1), rebuilt = rebuilt)
        return when (result) {
            is AgentResult.Answer -> {
                log.route = "ai"
                val said = reply(PlainText.of(result.text) + if (result.truncated) " " + texts.truncated() else "").copy(informed = result.informed, expectsReply = result.expectsReply)
                // a finished draft is not a question of its own kind: the model says what it is, and the panel asks
                val drafted = questions.claim(conv.window) ?: return said
                said.copy(question = drafted.question.spoken?.let { texts.withYes(it, drafted.question) }, asks = drafted.id)
            }
            is AgentResult.Decided -> {
                log.route = "ai"
                val error = done.actions.lastOrNull { it.id == DraftOutcome.ACTION }?.result?.optString("error").orEmpty()
                when {
                    // the line about it says so, or the panel names what is in the way
                    error.isEmpty() || outcome is DraftOutcome.Blocked -> reply("").copy(quiet = true, spoken = "", shown = true)
                    else -> reply(host.string(if (error == "draft_gone") R.string.draft_gone else R.string.draft_undo_failed), ok = false)
                }
            }
            is AgentResult.Confirm -> {
                val asked = result.question
                log.route = "ai"; log.netPath += " asks before ${asked.action}"
                log.holds += Privacy.ofAction(asked.action)
                val service = OnlineService.entries.firstOrNull { it.host == asked.consent }
                // after a tick the user may have said something new already. The question is closed then, but what the tick did is told
                if (!questions.ask(AgentQuestions.Asked(asked, host.lang, conv.window))) reply(named.joinToString(" ")).copy(informed = result.informed)
                // what the model wrote before it asked stands already. The question is the app's, from the checked arguments: the panel shows it
                else reply("").copy(question = texts.withYes(service?.let { lookups.question(it, host.locale) } ?: texts.question(asked.action, asked.args), asked), informed = result.informed, asks = asked.id)
            }
            is AgentResult.Stopped -> {
                log.route = "ai"; log.netPath += " stopped"
                // what was looked up before nobody waits for any more
                val changed = cards(shown.filter { it.action.changes }, host.german).takeLast(MAX_CARDS) + permissions.of(done.actions, host.rings())
                val left = if (result.text == null) listOf(DoneWords.stopped(done, host)) + changed else changed
                Reply(PlainText.of(result.text.orEmpty()), card = left.firstOrNull(), moreCards = left.drop(1), informed = result.informed)
            }
            is AgentResult.Failed -> {
                log.route = "ai_failed"; log.netPath += " failed: ${result.error}"
                // a turn the core did not finish does not say what it did; the phone knows whether something was begun and whether it worked.
                // Otherwise the results count: a timer that was refused was written and taken back, which the phone saw as two successes
                val broken = result.error == AgentTurns.CORE_FAILED
                // lookups change nothing: after them there is nothing to be careful about when the user asks again
                val begun = done.actions.any { it.changes } || broken && (host.acted || host.stored)
                val worked = done.actions.any { it.changes && it.ok } || broken && (host.succeeded || host.stored)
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

    private fun cards(shown: List<Shown>, german: Boolean): List<ChatCard> = shown.flatMap { one ->
        one.cards ?: listOfNotNull(one.reply?.takeIf { it.entries.isNotEmpty() }?.let { EntryCards.card(context, it.entries, german, it.cardTitle) })
    }.distinct()

    /**
     * The user answered [asked], and the model, which judges what an answer means, is out of reach ([error]). A no needs no judge, because
     * after it nothing happens; a yes does nothing, and Iris says so. The words she asked to hear are a yes, whatever the network makes of
     * them ("Ja, löschen" sounds like a no to it). Null: it was no answer to the question.
     */
    private suspend fun withoutTheModel(asked: AgentQuestions.Asked, input: String, error: String): Reply? {
        val texts = AgentTexts(context, asked.lang)
        val act = when {
            EntryCards.isCancelWord(input) -> "op_deny"
            asked.yes?.let { saysYes(input, it) } == true -> "op_confirm"
            else -> BrainRuntime.understand(context, conv.dialog.brainContext("confirm", ""), input)?.act?.takeIf { it.p >= SURE }?.label
        }
        return when {
            act == "op_deny" -> { log.skill = "agent"; Reply(texts.declined(), rebuilt = cancel(asked.id)) }
            act == "op_confirm" && questions.isOpen(asked.id) -> {
                log.skill = "agent"; log.route = "ai_failed"
                failed(texts, error).let { it.copy(text = texts.notCarriedOut(it.text), asks = asked.id) }
            }
            else -> null
        }
    }

    /** Whether [input] is the sentence [yes], apart from its marks and a "please" at the beginning of either clause. */
    private fun saysYes(input: String, yes: String): Boolean {
        fun words(text: String) = Regex("[\\p{L}\\p{N}]+").findAll(text.lowercase()).map { it.value }.toList()
        val said = words(Polite.clean(input))
        return words(yes) == said.take(1) + words(Polite.clean(said.drop(1).joinToString(" ")))
    }

    /** What the model said to the line before its answer. */
    fun interims(): List<String> = text.state.value.interims.map { PlainText.of(it.text) }

    /** All that the user said in the current line, which began with [input]. */
    fun said(input: String): String = (listOf(input) + heard).joinToString("\n")

    /** Whether a question of the model is open. As long as one is, every line goes to the core: only there is known what may count as an answer. */
    val waiting: Boolean get() = questions.waiting

    /** The model's question that was the last thing Iris said. */
    fun asked(): AgentQuestions.Asked? = questions.last()

    /** What the windows show of the model's questions. */
    val shown: StateFlow<List<AgentQuestions.Asked>> = questions.shown

    /** Asks the core what is still open, after the app was away. */
    fun lookAgain() = questions.update(null)

    /** A draft from before a restart is only asked about again once the core is loaded: that is done when one waits. */
    suspend fun restoreDraft() {
        // a file that cannot be read shows its own notice on the pages
        val waits = withContext(Dispatchers.IO) { runCatching { CoreWorkspace.rebuild(context) != null && CoreBridge.agent(context) != null }.getOrDefault(false) }
        if (waits) questions.update(null)
    }

    /** The model writes: a question it has carried out or closed before that goes. */
    fun dropClosed() = questions.dropClosed()

    /** The user dismissed the question [id]. Returns at once. What is said about it, when a draft took other changes with it. */
    fun cancel(id: String): RebuildNotice? {
        if (questions.shown.value.none { it.id == id && it.question.draft != null }) return null.also { questions.cancel(id) }
        questions.over(id)
        val outcome = CoreBridge.cancelConfirmation(id)?.let { DraftOutcome.of(JSONObject(it).optJSONObject("result") ?: JSONObject()) }
        return (outcome as? DraftOutcome.Discarded)?.undone?.takeIf { it.isNotEmpty() }?.let(RebuildNotice::TakenBack)
    }

    /** The user dismissed what the model asked in [window]. Returns at once. */
    fun cancelIn(window: Any?) = questions.cancelIn(window)

    /** Nobody gets to see [reply], so what it asks must not be answered. */
    fun unseen(reply: Reply) {
        // a draft waits also when nobody saw the words that came with it
        reply.asks?.takeIf { id -> questions.shown.value.none { it.id == id && it.question.draft != null } }?.let(questions::cancel)
    }

    /** Keeps the finished line, for the chat to show again and for the model's next turn. */
    fun remember(reply: Reply) {
        questions.said(reply.asks)
        // the user deleted the conversations while this line ran: a yes to what it asks would send them once more
        if (deletedMeanwhile) reply.asks?.let(questions::cancel)
        clock.answered()
        val place = said ?: return
        said = null
        // nothing was said or shown in answer to it
        if (reply.told.isBlank()) return kept.answered(place, null, heard)
        val byModel = log.skill == "agent"
        // of a line the phone answered, the model gets to know nothing when the question itself names something personal
        val local = AgentSettings.noModel(context) != null || !byModel && Privacy.question(log.skills, line, log.places) != line
        kept.answered(place, KeptHistory.Answer(
            reply.told, byModel, action = if (byModel) null else PhoneLookup.action(log), informed = reply.informed.takeIf { byModel },
            local = local, marks = if (byModel) log.skills else emptyList(), failed = !reply.ok, provider = answeredBy.takeIf { byModel },
        ), heard)
    }

    /** [reply] as the user gets it: with why the phone answered, a [hint] about a setting, which is for reading only, and what is still to be answered. */
    fun withNotice(reply: Reply, hint: String?): Reply = noticed(reply, hint).copy(unheard = unheard)

    private fun noticed(reply: Reply, hint: String?): Reply {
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
        const val AGAIN_MS = 10L
        /** The core's codes for a tick it did nothing for. */
        const val EXPIRED = "expired"
        val NOTHING_TICKED = setOf(EXPIRED, "not_found", "already_confirmed")
    }
}
