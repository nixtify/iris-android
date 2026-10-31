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

    private val scope = CoroutineScope(Dispatchers.Default)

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

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    // the running LLM turn; kept apart from the short-lived jobs that handle single input events
    private var agentJob: kotlinx.coroutines.Job? = null

    init {
        iris.permissionAsker = org.stypox.dicio.iris.tools.PermissionAsker { id ->
            permissionRequester(listOf(Permission.NormalPermission(org.stypox.dicio.R.string.iris_permission_generic, id)))
        }
    }

    override fun processInputEvent(event: InputEvent) {
        // the user started talking: load the model now, so it is ready when the sentence ends
        if (event is InputEvent.Partial) iris.warmUp()
        if (event is InputEvent.Final || event is InputEvent.Partial) {
            // barge-in: as soon as the user speaks again, stop generating and stop talking
            agentJob?.cancel()
            skillContext.speechOutputDevice.stopSpeaking()
        }
        scope.launch {
            suspendProcessInputEvent(event)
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
                if (iris.hasBackend() && !isFastCommand(utterances)) {
                    agentJob = scope.launch { irisTurn(utterances[0]) }
                } else {
                    evaluateMatchingSkill(utterances)
                }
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

    /** Optional shortcut: only unambiguous device commands skip the language model. */
    private fun isFastCommand(utterances: List<String>): Boolean {
        if (!iris.prefs.fastCommands) return false
        return try {
            val best = utterances.firstNotNullOfOrNull { input ->
                skillContext.standardMatchHelper = MatchHelper(skillContext.parserFormatter, input)
                skillRanker.getBest(skillContext, input)
            }
            best != null && best.skill.correspondingSkillInfo.id in FAST_SKILL_IDS
        } catch (_: Throwable) {
            false
        } finally {
            skillContext.standardMatchHelper = null
        }
    }

    /**
     * The classic Dicio matcher is only a hint for which tool to OFFER the model (a second opinion
     * to the keyword selection); it never executes anything on this path.
     */
    private fun classicHint(text: String): Set<String> = try {
        skillContext.standardMatchHelper = MatchHelper(skillContext.parserFormatter, text)
        val id = skillRanker.getBest(skillContext, text)?.skill?.correspondingSkillInfo?.id
        setOfNotNull(id?.let { HINT_TOOLS[it] })
    } catch (_: Throwable) {
        emptySet()
    } finally {
        skillContext.standardMatchHelper = null
    }

    /** One LLM-first turn: the model decides, tools act, sentences are spoken while generated. */
    private suspend fun irisTurn(userText: String) {
        var bubble: org.stypox.dicio.iris.ui.StreamingTextOutput? = null
        val backend = iris.currentBackend()
        val footer = if (backend?.isCloud == true) "Cloud-Antwort: ${backend.label}" else null
        iris.outputSink = org.stypox.dicio.iris.tools.OutputSink { out -> appendOutput(out) }
        val listener = object : org.stypox.dicio.iris.agent.AgentListener {
            override fun onSpeakable(sentence: String) {
                val b = bubble ?: org.stypox.dicio.iris.ui.StreamingTextOutput(footer).also {
                    bubble = it
                    appendOutput(it)
                }
                b.append(sentence)
                // sentences are spoken in order while the model keeps generating; the speech
                // device is not thread safe, so hand over to the main thread (FIFO)
                mainHandler.post { skillContext.speechOutputDevice.speak(sentence) }
            }
            override fun onToolStart(call: org.stypox.dicio.iris.agent.ToolCall, tool: org.stypox.dicio.iris.agent.Tool?) {
                bubble = null // text after the tool result goes below the tool's card
            }
            override fun onToolResult(call: org.stypox.dicio.iris.agent.ToolCall, result: org.stypox.dicio.iris.agent.ToolResult) {
                appendOutput(org.stypox.dicio.iris.ui.NoteOutput(
                    (if (result.ok) "✓ " else "✗ ") + call.name + "(" + call.arguments.keys().asSequence()
                        .joinToString(", ") { k -> "$k=${call.arguments.opt(k)}" } + ")"
                ))
            }
        }
        try {
            val reply = iris.agent.respond(userText, listener, classicHint(userText))
            if (reply.text.isBlank()) irisReply("Dazu ist mir nichts eingefallen.")
            if (iris.prefs.keepListening && reply.text.trimEnd().endsWith("?")) {
                skillContext.speechOutputDevice.runWhenFinishedSpeaking {
                    sttInputDevice.tryLoad(this::processInputEvent)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "Iris turn failed", e)
            appendOutput(ErrorSkillOutput(e, true))
            withContext(Dispatchers.Main) {
                skillContext.speechOutputDevice.speak("Die KI konnte nicht antworten.")
            }
        } finally {
            iris.outputSink = null
            if (_state.value.pendingQuestion != null) {
                _state.value = _state.value.copy(pendingQuestion = null)
            }
        }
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
        val (chosenInput, chosenSkill) = try {
            utterances.firstNotNullOfOrNull { input: String ->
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

        _state.value = _state.value.copy(
            pendingQuestion = PendingQuestion(
                userInput = chosenInput,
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
            val output = chosenSkill.generateOutput(skillContext)

            val interactionPlan = output.getInteractionPlan(skillContext)
            addInteractionFromPending(output)
            output.getSpeechOutput(skillContext).let {
                if (it.isNotBlank()) {
                    withContext (Dispatchers.Main) {
                        skillContext.speechOutputDevice.speak(it)
                    }
                }
            }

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
        private val FAST_SKILL_IDS = setOf("flashlight", "media", "current_time")
        private val HINT_TOOLS = mapOf(
            "weather" to "get_weather", "open" to "open_app", "media" to "media_control", "flashlight" to "flashlight",
            "timer" to "set_timer", "search" to "web_search", "navigation" to "navigate", "lyrics" to "song_lyrics",
            "notify" to "read_notifications", "current_time" to "get_time", "calculator" to "calculate",
        )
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
