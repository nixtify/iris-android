package org.stypox.dicio.eval

import android.util.Log
import org.stypox.dicio.iris.lumo.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.dicio.skill.skill.InteractionPlan
import org.dicio.skill.skill.Permission
import org.dicio.skill.skill.SkillOutput
import org.stypox.dicio.di.SkillContextInternal
import org.stypox.dicio.di.SttInputDeviceWrapper
import org.stypox.dicio.io.graphical.ErrorSkillOutput
import org.stypox.dicio.io.graphical.MissingPermissionsSkillOutput
import org.stypox.dicio.io.input.InputEvent
import org.stypox.dicio.ui.home.Interaction
import org.stypox.dicio.ui.home.InteractionLog
import org.stypox.dicio.ui.home.PendingQuestion
import org.stypox.dicio.ui.home.QuestionAnswer
import javax.inject.Singleton
import org.dicio.skill.standard.util.MatchHelper

interface SkillEvaluator {
    val state: StateFlow<InteractionLog>

    var permissionRequester: suspend (List<Permission>) -> Boolean

    fun processInputEvent(event: InputEvent)

    // Iris: expose actual enabled skills to the single foreground Lumo host.
    fun lumoConfiguration(): LumoConfiguration
}

class SkillEvaluatorImpl(
    private val skillContext: SkillContextInternal,
    private val skillHandler: SkillHandler,
    private val sttInputDevice: SttInputDeviceWrapper,
    private val iris: org.stypox.dicio.iris.IrisAssistant, // Filen-style marker: Iris fork
) : SkillEvaluator {

    // Iris: rule routing precedes Dicio; keep at most one explicit clarification.
    private val pendingMemory = org.stypox.dicio.iris.dialogue.DialogMemory<org.stypox.dicio.iris.nlu.RoutedIntent>()
    private var pendingNlu: org.stypox.dicio.iris.nlu.RoutedIntent?
        get() = pendingMemory.current()
        set(value) { if (value == null) pendingMemory.clear() else pendingMemory.remember(value) }
    private val legacyMemory = org.stypox.dicio.iris.dialogue.DialogMemory<Boolean>()
    private var legacyQuestion: SkillOutput? = null
    private val intentBridge = org.stypox.dicio.iris.nlu.IntentBridge(skillContext, skillHandler, iris)
    private val scope = CoroutineScope(Dispatchers.Default)
    private val lumoConfirmation = org.stypox.dicio.iris.dialogue.DialogMemory<LumoReply.Tool>()
    private var lumoProposalRevision = 0L
    private var executingLumoSkill: String? = null
    private val inputMutex = Mutex() // Iris: prevent a late read-only result from stealing a newer turn.

    private val skillRanker: SkillRanker
        get() = skillHandler.skillRanker.value

    private val _state = MutableStateFlow(
        InteractionLog(
            interactions = listOf(),
            pendingQuestion = null,
        )
    )
    override val state: StateFlow<InteractionLog> = _state

    // must be kept up to date even when the activity is recreated, for this reason it is `var`
    override var permissionRequester: suspend (List<Permission>) -> Boolean = { false }

    override fun processInputEvent(event: InputEvent) {
        // barge-in: as soon as the user speaks again, stop talking
        if (event is InputEvent.Final || event is InputEvent.Partial) {
            skillContext.speechOutputDevice.stopSpeaking()
            org.stypox.dicio.iris.music.MusicRecognition.cancel()
            LumoSession.cancelForNewInput()
        }
        scope.launch {
            inputMutex.withLock { suspendProcessInputEvent(event) }
        }
    }

    private suspend fun suspendProcessInputEvent(event: InputEvent) {
        when (event) {
            is InputEvent.Error -> {
                addErrorInteractionFromPending(event.throwable)
            }
            is InputEvent.Final -> {
                _state.value = _state.value.copy(
                    pendingQuestion = PendingQuestion(
                        userInput = event.utterances[0].first,
                        continuesLastInteraction = skillRanker.hasAnyBatches(),
                        skillBeingEvaluated = null,
                    )
                )
                val utterances = event.utterances.map { it.first }
                evaluateMatchingSkill(utterances) // Iris: IntentRouter first; legacy patterns remain fallback.
            }
            InputEvent.None -> {
                _state.value = _state.value.copy(pendingQuestion = null)
            }
            is InputEvent.Partial -> {
                _state.value = _state.value.copy(
                    pendingQuestion = PendingQuestion(
                        userInput = event.utterance,
                        // the next input can be a continuation of the last interaction only if the
                        // last skill invocation provided some skill batches (which are the only way
                        // to continue an interaction/conversation)
                        continuesLastInteraction = skillRanker.hasAnyBatches(),
                        skillBeingEvaluated = null,
                    )
                )
            }
        }
    }

    private suspend fun irisReply(text: String) {
        executingLumoSkill?.let { LumoSession.rememberReceipt(it, text) }
        val output = object : org.stypox.dicio.io.graphical.HeadlineSpeechSkillOutput {
            override fun getSpeechOutput(ctx: org.dicio.skill.context.SkillContext) = text
        }
        appendOutput(output)
        withContext(Dispatchers.Main) { skillContext.speechOutputDevice.speak(text) }
    }

    /** Alarm phrases that Dicio has no skill for. Returns true if handled. */
    private suspend fun classicIntent(text: String): Boolean {
        val pack = iris.activePack()
        suspend fun say(situation: org.stypox.dicio.iris.agent.Situation, slots: Map<String, String>, fallback: String) {
            val styled = pack?.render(situation, slots)
                ?: if (situation != org.stypox.dicio.iris.agent.Situation.ERROR)
                    org.stypox.dicio.iris.classic.PersonaPhrases.done(iris.prefs.style) + " " + fallback else fallback
            irisReply(styled)
        }
        if (org.stypox.dicio.iris.classic.ClassicIntents.wantsNextAlarm(text)) {
            val n = iris.alarms.nextAlarm()
            if (n == null) say(org.stypox.dicio.iris.agent.Situation.ALARM_NONE, emptyMap(), "Es ist kein Wecker gestellt.")
            else {
                val r = iris.alarms.describeNext()
                say(org.stypox.dicio.iris.agent.Situation.ALARM_NEXT,
                    mapOf("time" to (r.time ?: ""), "day" to n.format(java.time.format.DateTimeFormatter.ofPattern("EEEE", java.util.Locale.GERMAN))), r.text)
            }
            return true
        }
        val time = org.stypox.dicio.iris.classic.ClassicIntents.parseAlarm(text) ?: return false
        val r = iris.alarms.set(time.hour, time.minute)
        if (r.ok) say(org.stypox.dicio.iris.agent.Situation.ALARM_SET, mapOf("time" to (r.time ?: ""), "status" to (r.status ?: "")), r.text)
        else say(org.stypox.dicio.iris.agent.Situation.ERROR, mapOf("reason" to r.text), r.text)
        return true
    }

    /** Adds an output to the current exchange: first one answers the pending question, later ones append. */
    private fun appendOutput(output: SkillOutput) {
        if (_state.value.pendingQuestion != null) {
            addInteractionFromPending(output)
        } else {
            val log = _state.value
            val list = log.interactions.toMutableList()
            if (list.isEmpty()) {
                list.add(Interaction(skill = null, questionsAnswers = listOf(QuestionAnswer(null, output))))
            } else {
                val last = list.last()
                list[list.size - 1] = last.copy(questionsAnswers = last.questionsAnswers + QuestionAnswer(null, output))
            }
            _state.value = log.copy(interactions = list)
        }
    }

    private suspend fun evaluateMatchingSkill(utterances: List<String>, allowLumo: Boolean = true, expectedSkill: String? = null, displayedInput: String = utterances[0]) {
        // Iris: typed invocation without normalizing back into a Dicio sentence.
        val language = skillContext.locale.language
        val prepared = org.stypox.dicio.iris.language.CommandParaphrases.prepare(utterances[0])
        fun phrase(situation: org.stypox.dicio.iris.agent.Situation) = iris.activePack()?.render(situation, emptyMap())
            ?: org.stypox.dicio.iris.agent.PersonaDefaults.pack(language).render(situation, emptyMap())!!
        if (skillRanker.hasAnyBatches() && legacyMemory.current() == null) { skillRanker.removeAllBatches(); legacyQuestion = null }
        val awaiting = pendingNlu
        if (org.stypox.dicio.iris.dialogue.DialogReply.cancel(utterances[0]) && (awaiting != null || skillRanker.hasAnyBatches())) {
            pendingNlu = null; legacyMemory.clear(); legacyQuestion = null; skillRanker.removeAllBatches()
            irisReply(phrase(org.stypox.dicio.iris.agent.Situation.DIALOG_CANCELLED)); return
        }
        if (org.stypox.dicio.iris.language.CommandParaphrases.isNegatedAction(prepared)) {
            pendingNlu=null;legacyMemory.clear();legacyQuestion=null;skillRanker.removeAllBatches()
            irisReply(phrase(org.stypox.dicio.iris.agent.Situation.DIALOG_CANCELLED));return
        }
        // Iris: cloud proposals cannot bypass local dialogs, scope checks or Android permissions.
        val lumoEnabled = LumoPreferences.isEnabled(skillContext.android)
        if (!lumoEnabled || lumoProposalRevision != LumoPreferences.revision) lumoConfirmation.clear()
        val proposal = lumoConfirmation.current()
        if (proposal != null && expectedSkill == null) {
            val answer = org.stypox.dicio.iris.dialogue.DialogReply.confirmation(utterances[0])
            if (answer != null || org.stypox.dicio.iris.dialogue.DialogReply.cancel(utterances[0])) {
                lumoConfirmation.clear()
                if (answer == true) executeLumoTool(proposal, displayedInput)
                else { LumoSession.rejectNative("user_declined"); irisReply(phrase(org.stypox.dicio.iris.agent.Situation.DIALOG_CANCELLED)) }
                return
            }
            val newCommand = org.stypox.dicio.iris.nlu.IntentRouter.route(prepared, language) != null ||
                org.stypox.dicio.iris.actions.ExtraCommandParser.parse(prepared, language) != null ||
                org.stypox.dicio.iris.nlu.nluRegex("(?i)^(?:öffne|open|ruf|rufe|call|schalte|turn|starte|start|erzähle|tell|übersetze|translate|navigiere|navigate)\\b").containsMatchIn(prepared)
            if (newCommand) lumoConfirmation.clear()
            else { lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_CONFIRM, mapOf("command" to proposal.command)); return }
        }
        val cloudDialogPending = pendingNlu != null || skillRanker.hasAnyBatches()
        val localFirst = LumoPreferences.localFirst(skillContext.android) || LumoSession.conversationInfo.value.limited
        if (LumoHybridRouting.cloud(lumoEnabled, allowLumo, localFirst, cloudDialogPending, null)) {
            runLumo(utterances[0]); return
        }
        val system = org.stypox.dicio.iris.device.SystemCommands.parse(prepared,language)
        val music = org.stypox.dicio.iris.music.MusicCommands.matches(prepared,language)
        val explicitAction = Regex("(?i)^(?:führe(?: die)? aktion|run action|starte aktion)\\b").containsMatchIn(prepared)
        val special: org.stypox.dicio.iris.nlu.IntentBridge.Outcome? = when {
            explicitAction -> {
                val skill=skillHandler.skillsById.value["user-actions"] as? org.stypox.dicio.iris.shortcuts.UserActionSkill
                val match=org.stypox.dicio.iris.shortcuts.UserActionMatcher.match(prepared,org.stypox.dicio.iris.shortcuts.UserActionStore.all(skillContext.android))
                if(skill!=null && match!=null) org.stypox.dicio.iris.nlu.IntentBridge.Outcome.Skill(SkillWithResult(skill,org.dicio.skill.skill.AlwaysBestScore,match))
                else org.stypox.dicio.iris.nlu.IntentBridge.Outcome.Message(org.stypox.dicio.iris.agent.Situation.USER_ACTION_MISSING)
            }
            system!=null -> {
                val skill=skillHandler.skillsById.value["system-panels"] as? org.stypox.dicio.iris.device.SystemSkill
                if(skill!=null)org.stypox.dicio.iris.nlu.IntentBridge.Outcome.Skill(SkillWithResult(skill,org.dicio.skill.skill.AlwaysBestScore,system))
                else org.stypox.dicio.iris.nlu.IntentBridge.Outcome.Message(org.stypox.dicio.iris.agent.Situation.CAPABILITY_UNAVAILABLE,mapOf("action" to "Android settings"))
            }
            music -> {
                val skill=skillHandler.skillsById.value["music-recognition"] as? org.stypox.dicio.iris.music.MusicSkill
                if(skill!=null)org.stypox.dicio.iris.nlu.IntentBridge.Outcome.Skill(SkillWithResult(skill,org.dicio.skill.skill.AlwaysBestScore,true))
                else org.stypox.dicio.iris.nlu.IntentBridge.Outcome.Message(org.stypox.dicio.iris.agent.Situation.CAPABILITY_UNAVAILABLE,mapOf("action" to "Shazam"))
            }
            else -> null
        }
        val extra = if(special==null)org.stypox.dicio.iris.actions.ExtraCommandParser.parse(prepared, language) else null
        val request = if(special!=null)null else org.stypox.dicio.iris.nlu.IntentRouter.route(prepared, language)
            ?: pendingNlu?.let { org.stypox.dicio.iris.nlu.IntentRouter.followUp(it, prepared, language) }
        pendingNlu = null
        val classifiedId = when {
            explicitAction -> "user-actions"
            system != null -> "system-panels"
            music -> "music-recognition"
            request != null -> LumoRouting.id(request.kind)
            extra != null -> LumoRouting.id(extra.kind)
            else -> null
        }
        if (!LumoRouting.matches(expectedSkill, classifiedId)) {
            lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_FAILED, mapOf("reason" to if (language == "en") "The proposed action does not match its function." else "Die vorgeschlagene Aktion passt nicht zu ihrer Funktion.")); return
        }
        val routed = try { special ?: request?.let { intentBridge.prepare(it, prepared) } ?: extra?.let { org.stypox.dicio.iris.actions.ExtraActions.prepare(it, skillHandler) } } catch (e: Exception) {
            addErrorInteractionFromPending(e)
            return
        }
        if (request != null || extra != null || special != null) { skillRanker.removeAllBatches(); legacyMemory.clear(); legacyQuestion = null }
        if (routed is org.stypox.dicio.iris.nlu.IntentBridge.Outcome.Message) {
            pendingNlu = request?.takeIf { it.clarification != null }
            val spoken = iris.activePack()?.render(routed.situation, routed.slots)
                ?: org.stypox.dicio.iris.agent.PersonaDefaults.pack(language).render(routed.situation, routed.slots)
                ?: routed.fallback
                ?: org.stypox.dicio.iris.agent.PersonaDefaults.pack(language).render(org.stypox.dicio.iris.agent.Situation.UNKNOWN, emptyMap())!!
            irisReply(spoken)
            return
        }
        val typed = (routed as? org.stypox.dicio.iris.nlu.IntentBridge.Outcome.Skill)?.invocation
        val (chosenInput, chosenSkill) = try {
            typed?.let { Pair(utterances[0], it) } ?: (listOf(prepared) + utterances).distinct().firstNotNullOfOrNull { input: String ->
                skillContext.standardMatchHelper = MatchHelper(skillContext.parserFormatter, input)
                skillRanker.getBest(skillContext, input)?.let { skillWithResult ->
                    Pair(input, skillWithResult)
                }
            } ?: Pair(utterances[0], skillRanker.getFallbackSkill(skillContext, utterances[0]))
        } catch (throwable: Throwable) {
            addErrorInteractionFromPending(throwable)
            return
        } finally {
            // standardMatchHelper only needs to be set while calling score() on skills, so once
            // all matching and scoring is done, free up the memory it uses (which may be
            // significant since the purpose of MatchHelper is to cache information about the input)
            skillContext.standardMatchHelper = null
        }
        val skillInfo = chosenSkill.skill.correspondingSkillInfo
        // Iris: native rules, slots and Dicio patterns get the first chance; only unmatched text uses cloud.
        if (LumoHybridRouting.cloud(lumoEnabled, allowLumo, localFirst, cloudDialogPending, skillInfo.id)) {
            runLumo(utterances[0]); return
        }
        if (expectedSkill != null && classifiedId == null && skillInfo.id != expectedSkill) {
            lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_FAILED, mapOf("reason" to if (language == "en") "That command did not match the requested function." else "Das Kommando wurde nicht als die angeforderte Funktion erkannt.")); return
        }
        // Iris: a failed reply does not consume the pending slot/candidate list or the previous output.
        if (skillInfo.id == "text" && (awaiting != null || skillRanker.hasAnyBatches())) {
            pendingNlu = awaiting
            val situation = when (awaiting?.clarification) {
                org.stypox.dicio.iris.nlu.Clarification.PLACE, org.stypox.dicio.iris.nlu.Clarification.PLACE_UNCLEAR -> org.stypox.dicio.iris.agent.Situation.ASK_PLACE
                org.stypox.dicio.iris.nlu.Clarification.TIME, org.stypox.dicio.iris.nlu.Clarification.INVALID_TIME -> org.stypox.dicio.iris.agent.Situation.ASK_TIME
                org.stypox.dicio.iris.nlu.Clarification.DURATION -> org.stypox.dicio.iris.agent.Situation.ASK_DURATION
                else -> org.stypox.dicio.iris.agent.Situation.DIALOG_RETRY
            }
            irisReply(if (awaiting == null) legacyQuestion?.getSpeechOutput(skillContext)?.takeIf { it.isNotBlank() } ?: phrase(situation) else phrase(situation)); return
        }

        _state.value = _state.value.copy(
            pendingQuestion = PendingQuestion(
                userInput = displayedInput, // Iris: preserve original transcript while matching corrected command text.
                // the skill ranker would have discarded all batches, if the chosen skill was not
                // the continuation of the last interaction (since continuing an
                // interaction/conversation is done through the stack of batches)
                continuesLastInteraction = skillRanker.hasAnyBatches(),
                skillBeingEvaluated = skillInfo,
            )
        )

        try {
            val permissions = skillInfo.neededPermissions
            if (permissions.isNotEmpty() && !permissionRequester(permissions)) {
                // permissions were not granted, show message
                addInteractionFromPending(MissingPermissionsSkillOutput(skillInfo))
                return
            }

            skillContext.previousOutput =
                _state.value.interactions.lastOrNull()?.questionsAnswers?.lastOrNull()?.answer
            skillContext.previousOutput = (skillContext.previousOutput as? org.stypox.dicio.iris.ui.SpokenOutput)?.original ?: skillContext.previousOutput
            if (skillInfo.id == "music-recognition") withContext(Dispatchers.Main) { sttInputDevice.stopListening() }
            val output = chosenSkill.generateOutput(skillContext)
            // Iris: a cached-weather place question must retain its date/advice for the next answer.
            if (output is org.stypox.dicio.iris.weather.WeatherAnswer &&
                output.situation == org.stypox.dicio.iris.agent.Situation.ASK_PLACE) {
                pendingNlu = request?.copy(clarification = org.stypox.dicio.iris.nlu.Clarification.PLACE)
            }

            val interactionPlan = output.getInteractionPlan(skillContext)
            if (lumoEnabled) LumoSession.rememberReceipt(expectedSkill ?: skillInfo.id, output.getSpeechOutput(skillContext), interactionPlan.reopenMicrophone)
            var recorded = false
            output.getSpeechOutput(skillContext).let { default ->
                if (default.isNotBlank()) {
                    // Iris: an imported personality phrases the REAL result (values come from the skill output);
                    // without one, a short built-in confirmation precedes Dicio's own text, only for actions that worked
                    val mapped = org.stypox.dicio.iris.classic.OutputMapper.map(output)
                    val styled = iris.activePack()?.let { pack -> mapped?.let { pack.render(it.situation, it.slots) } }
                    val speech = styled ?: run {
                        val failed = mapped?.situation == org.stypox.dicio.iris.agent.Situation.ERROR ||
                            output.javaClass.simpleName.let { n -> n.contains("Fail") || n.contains("Error") || n.contains("MissingPermission") }
                        if (language == "de" && skillInfo.id in PHRASE_SKILLS && !failed && output !is org.stypox.dicio.iris.weather.WeatherAnswer && output !is org.stypox.dicio.iris.actions.StructuredOutput) org.stypox.dicio.iris.classic.PersonaPhrases.done(iris.prefs.style) + " " + default else default
                    }
                    // Iris: chat and voice use the identical rendered response.
                    addInteractionFromPending(org.stypox.dicio.iris.ui.SpokenOutput(output, speech))
                    recorded = true
                    withContext (Dispatchers.Main) {
                        skillContext.speechOutputDevice.speak(speech)
                    }
                }
            }

            if (!recorded) addInteractionFromPending(output)
            when (interactionPlan) {
                InteractionPlan.FinishInteraction -> {
                    // current conversation has ended, reset to the default batch of skills
                    skillRanker.removeAllBatches()
                }
                is InteractionPlan.FinishSubInteraction -> {
                    skillRanker.removeTopBatch()
                }
                is InteractionPlan.Continue -> {
                    // nothing to do, just continue with current batches
                }
                is InteractionPlan.StartSubInteraction -> {
                    skillRanker.addBatchToTop(interactionPlan.nextSkills)
                }
                is InteractionPlan.ReplaceSubInteraction -> {
                    skillRanker.removeTopBatch()
                    skillRanker.addBatchToTop(interactionPlan.nextSkills)
                }
            }

            // Iris: expire lazily; no polling or background timeout job.
            if (skillRanker.hasAnyBatches()) { legacyMemory.remember(true); legacyQuestion = output }
            else { legacyMemory.clear(); legacyQuestion = null }
            if (interactionPlan.reopenMicrophone) {
                skillContext.speechOutputDevice.runWhenFinishedSpeaking {
                    sttInputDevice.tryLoad(this::processInputEvent)
                }
            }

        } catch (throwable: Throwable) {
            addErrorInteractionFromPending(throwable)
            return
        }
    }


    private suspend fun lumoSay(situation: org.stypox.dicio.iris.agent.Situation, values: Map<String, String> = emptyMap()) {
        val output = org.stypox.dicio.iris.actions.StructuredOutput(situation, values)
        irisReply(output.getSpeechOutput(skillContext))
    }

    override fun lumoConfiguration() = LumoConfiguration(skillContext.locale.language, lumoCapabilities())

    private fun lumoCapabilities(): List<LumoCapability> {
        val items = skillHandler.enabledSkillsInfo.value.orEmpty().filter { it.id !in setOf("listening", "text") }
            .map { LumoCapability(it.id, it.name(skillContext.android), it.sentenceExample(skillContext.android)) }
        return items + listOf(LumoCapability("alarm", "Google Clock alarms: set, next alarm, show list. Public API date limits apply.", if (skillContext.locale.language == "en") "Set an alarm tomorrow at 13:00" else "Stelle einen Wecker morgen um 13 Uhr"),
            LumoCapability("date", "Read the actual current date", if (skillContext.locale.language == "en") "What is the date today?" else "Welches Datum ist heute?"))
    }

    private suspend fun runLumo(input: String) {
        try {
            val capabilities = lumoCapabilities()
            val reply = LumoSession.plan(input, skillContext.locale.language, capabilities, LumoSession.takeReceipt())
            if (!LumoPreferences.isEnabled(skillContext.android)) { lumoSay(org.stypox.dicio.iris.agent.Situation.DIALOG_CANCELLED); return }
            when (reply) {
                is LumoReply.Text -> {
                    if (LumoClaims.requiresTool(input) || LumoClaims.unsupportedCompletion(reply.text)) throw LumoProtocolException("unverified_claim")
                    lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_REPLY, mapOf("text" to reply.text))
                }
                is LumoReply.Ask -> {
                    val en = skillContext.locale.language == "en"
                    val question = when (reply.slot) {
                        LumoSlot.TIME -> if(en) "At what time?" else "Für welche Uhrzeit?"
                        LumoSlot.DATE -> if(en) "On which day?" else "An welchem Tag?"
                        LumoSlot.PLACE -> if(en) "For which place?" else "Für welchen Ort?"
                        LumoSlot.DURATION -> if(en) "For how long?" else "Für welche Dauer?"
                        LumoSlot.TITLE -> if(en) "What should the appointment be called?" else "Wie soll der Termin heißen?"
                        LumoSlot.TARGET -> if(en) "Which app, person or destination do you mean?" else "Welche App, Person oder welches Ziel meinst du?"
                        LumoSlot.CHOICE -> if(en) "Which of those actions should I do first?" else "Welche der genannten Aktionen soll ich zuerst ausführen?"
                    }
                    lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_ASK, mapOf("question" to question))
                }
                is LumoReply.Tool -> {
                    if (LumoRouting.needsConfirmation(reply)) {
                        lumoProposalRevision = LumoPreferences.revision
                        lumoConfirmation.remember(reply)
                        lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_CONFIRM, mapOf("command" to reply.command))
                        if (androidx.core.content.ContextCompat.checkSelfPermission(skillContext.android, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            skillContext.speechOutputDevice.runWhenFinishedSpeaking { sttInputDevice.tryLoad(this::processInputEvent) }
                        }
                    } else executeLumoTool(reply, input)
                }
            }
        } catch (e: LumoUnavailable) {
            if (e.code == "cancelled") lumoSay(org.stypox.dicio.iris.agent.Situation.DIALOG_CANCELLED)
            else lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_FAILED, mapOf("reason" to lumoFailure(e.code)))
        } catch (_: LumoProtocolException) {
            LumoSession.rejectNative("invalid_request")
            lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_FAILED, mapOf("reason" to lumoFailure("protocol")))
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_FAILED, mapOf("reason" to lumoFailure("failed"))) }
    }

    private suspend fun executeLumoTool(tool: LumoReply.Tool, displayInput: String) {
        if (!LumoPreferences.isEnabled(skillContext.android) || tool.skill !in lumoCapabilities().map { it.id }) {
            LumoSession.rejectNative("disabled")
            lumoSay(org.stypox.dicio.iris.agent.Situation.LUMO_FAILED, mapOf("reason" to lumoFailure("disabled"))); return
        }
        executingLumoSkill = tool.skill
        try { evaluateMatchingSkill(listOf(tool.command), allowLumo = false, expectedSkill = tool.skill, displayedInput = displayInput) }
        finally { LumoSession.rejectNative("local_result_unavailable"); executingLumoSkill = null }
    }

    private fun lumoFailure(code: String): String {
        val en = skillContext.locale.language == "en"
        return when (code) {
            "timeout" -> if (en) "Lumo did not answer in time. Open the Lumo connection and check its status." else "Lumo hat nicht rechtzeitig geantwortet. Öffne die Lumo-Verbindung und prüfe den Status."
            "login" -> if (en) "Finish the Proton sign-in in the Lumo view, then return to Iris chat." else "Schließe die Proton-Anmeldung in der Lumo-Ansicht ab und kehre zum Iris-Sprachchat zurück."
            "not_sent" -> if (en) "The Lumo web client did not accept the question. Open its page, check access and return to Iris." else "Der Lumo-Webclient hat die Frage nicht angenommen. Öffne die Lumo-Seite, prüfe den Zugang und kehre zu Iris zurück."
            "new_chat" -> if (en) "Open Lumo and start a new conversation, then return to Iris." else "Öffne Lumo und beginne eine neue Unterhaltung. Kehre danach zu Iris zurück."
            "resetting" -> if (en) "The local web session is being cleared. Please wait briefly." else "Die lokalen Webdaten werden gerade gelöscht. Warte bitte kurz."
            "bootstrap" -> if (en) "The conversation rules were not confirmed. Prepare Lumo again in settings." else "Die Gesprächsregeln wurden nicht bestätigt. Bereite Lumo in den Einstellungen erneut vor."
            "limit" -> if (en) "Proton’s usage limit has been reached. Local commands still work. Please try Lumo again later." else "Das Nutzungslimit bei Proton ist erreicht. Lokale Befehle funktionieren weiter. Versuche Lumo später erneut."
            "provider_error" -> if (en) "Lumo reports an error. Open its page and check connection or account status." else "Lumo meldet einen Fehler. Öffne die Lumo-Seite und prüfe Verbindung oder Kontostatus."
            "connect", "page_changed" -> if (en) "Open Settings → AI / Lumo, load the page and sign in if needed." else "Öffne Einstellungen → KI / Lumo, lade die Seite und melde dich bei Bedarf an."
            "text_mode" -> if (en) "Use normal Lumo text chat without attachments, editing, image mode or a custom Lumo." else "Nutze den normalen Lumo-Textchat ohne Anhänge, Bearbeitung, Bildmodus oder eigenes Lumo."
            "protocol" -> if (en) "Lumo did not return a usable, verified Iris function request or answer." else "Lumo hat keinen nutzbaren, geprüften Iris-Funktionsaufruf oder Antworttext geliefert."
            "disabled" -> if (en) "Lumo or the requested function is disabled." else "Lumo oder die angeforderte Funktion ist deaktiviert."
            "busy" -> if (en) "Lumo is still busy. Stop its current response first." else "Lumo ist noch beschäftigt. Beende zuerst die laufende Antwort."
            else -> if (en) "Check the Lumo page for a connection, login or usage-limit message." else "Prüfe auf der Lumo-Seite Verbindung, Anmeldung oder ein Nutzungslimit."
        }
    }

    private fun addErrorInteractionFromPending(throwable: Throwable) {
        Log.e(TAG, "Error while evaluating skills", throwable)
        addInteractionFromPending(ErrorSkillOutput(throwable, true))
    }

    private fun addInteractionFromPending(skillOutput: SkillOutput) {
        val log = _state.value
        val pendingUserInput = log.pendingQuestion?.userInput
        val pendingContinuesLastInteraction = log.pendingQuestion?.continuesLastInteraction
            ?: skillRanker.hasAnyBatches()
        val pendingSkill = log.pendingQuestion?.skillBeingEvaluated
        val questionAnswer = QuestionAnswer(pendingUserInput, skillOutput)

        _state.value = log.copy(
            interactions = log.interactions.toMutableList().also { inters ->
                if (pendingContinuesLastInteraction && inters.isNotEmpty()) {
                    inters[inters.size - 1] = inters[inters.size - 1].let { i -> i.copy(
                        questionsAnswers = i.questionsAnswers.toMutableList()
                            .apply { add(questionAnswer) }
                    ) }
                } else {
                    inters.add(
                        Interaction(
                            skill = pendingSkill,
                            questionsAnswers = listOf(questionAnswer)
                        )
                    )
                }
            },
            pendingQuestion = null,
        )
    }

    companion object {
        val TAG = SkillEvaluator::class.simpleName
        private val PHRASE_SKILLS = setOf("timer", "flashlight", "media", "open", "weather", "current_time", "navigation", "search")
    }
}

@Module
@InstallIn(SingletonComponent::class)
class SkillEvaluatorModule {
    @Provides
    @Singleton
    fun provideSkillEvaluator(
        skillContext: SkillContextInternal,
        skillHandler: SkillHandler,
        sttInputDevice: SttInputDeviceWrapper,
        iris: org.stypox.dicio.iris.IrisAssistant,
    ): SkillEvaluator {
        return SkillEvaluatorImpl(skillContext, skillHandler, sttInputDevice, iris)
    }
}
