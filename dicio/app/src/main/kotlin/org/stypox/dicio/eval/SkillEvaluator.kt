package org.stypox.dicio.eval

import android.util.Log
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

    private suspend fun evaluateMatchingSkill(utterances: List<String>) {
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
                userInput = utterances[0], // Iris: preserve original transcript while matching corrected command text.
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
