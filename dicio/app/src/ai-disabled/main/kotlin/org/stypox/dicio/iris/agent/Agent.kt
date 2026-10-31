package org.stypox.dicio.iris.agent

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.ZonedDateTime

/** Observer for one assistant turn. All callbacks come from the agent's coroutine. */
interface AgentListener {
    /** A complete sentence that can be spoken right away (streaming TTS). */
    fun onSpeakable(sentence: String)
    fun onToolStart(call: ToolCall, tool: Tool?) {}
    fun onToolResult(call: ToolCall, result: ToolResult) {}
}

data class AgentReply(
    /** Final text shown in the chat (also what was spoken). */
    val text: String,
    val toolsUsed: List<Pair<ToolCall, ToolResult>>,
    /** True if model text was dropped because it contradicted tool results or claimed unbacked actions. */
    val replacedByGuard: Boolean = false,
    /** Names of the tools that were offered to the model in this turn. */
    val offered: List<String> = emptyList(),
)

/**
 * LLM-first assistant loop: user text -> model -> (validated tool calls -> results -> model)* ->
 * spoken answer. The model never executes anything itself; [ToolRegistry] validates and runs it.
 * Sentences are streamed to speech as they are generated, but every sentence passes two guards
 * first: numbers must come from tool results, and action claims need a tool that reported ok.
 */
class Agent(
    private val backend: () -> LlmBackend,
    private val registry: ToolRegistry,
    private val persona: () -> Persona,
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now() },
    private val maxToolRounds: Int = 3,
    private val historyCharBudget: Int = 4000,
) {
    private val history = ArrayList<ChatMessage>()
    private var recentTools: Set<String> = emptySet()
    private var recentFacts: String = ""

    fun clearHistory() { history.clear(); recentTools = emptySet(); recentFacts = "" }
    fun historySnapshot(): List<ChatMessage> = history.toList()

    suspend fun respond(userText: String, listener: AgentListener, hintedTools: Set<String> = emptySet()): AgentReply {
        val llm = backend()
        val offered = ToolSelector.select(registry, userText, recentTools, hintedTools)
        val persona = persona()
        val now = clock()
        val turn = ArrayList<ChatMessage>()
        turn.add(ChatMessage(Role.USER, userText.take(2000)))
        val used = ArrayList<Pair<ToolCall, ToolResult>>()
        val spoken = ArrayList<String>()
        var blockedNumber = false
        var blockedClaim = false
        var nudged = false
        var rounds = 0
        val seen = HashSet<String>()

        fun emit(sentence: String) {
            if (used.isNotEmpty() && !NumberGuard.isConsistent(sentence, used.map { it.second.text } + userText)) {
                blockedNumber = true; return
            }
            if (used.none { it.second.ok } &&
                (ClaimGuard.claimsAction(sentence) || (used.isEmpty() && offered.isNotEmpty() && ClaimGuard.refuses(sentence)))
            ) {
                blockedClaim = true; return
            }
            spoken.add(sentence)
            listener.onSpeakable(sentence)
        }

        var lastRoundEmitted: Int
        while (true) {
            currentCoroutineContext().ensureActive()
            val splitter = SentenceSplitter()
            val before = spoken.size
            val resp = llm.generate(LlmRequest(persona, now, offered, history + turn, recentFacts.ifBlank { null })) { chunk ->
                splitter.push(chunk).forEach(::emit)
            }
            val assistant = ChatMessage(Role.ASSISTANT, resp.text, resp.toolCalls)
            if (resp.toolCalls.isEmpty() && !resp.malformed) {
                splitter.flush()?.let(::emit)
                lastRoundEmitted = spoken.size - before
                // The model talked about doing something without calling a tool: give it one chance.
                if (blockedClaim && used.isEmpty() && !nudged && offered.isNotEmpty()) {
                    nudged = true; blockedClaim = false
                    turn.add(assistant)
                    turn.add(ChatMessage(Role.USER, "Du hast eine passende Funktion, aber keine aufgerufen. Rufe sie jetzt auf und antworte nur mit dem Tool-Aufruf. Fehlt eine nötige Angabe, frage kurz danach."))
                    continue
                }
                break
            }
            splitter.flush()?.takeIf { resp.text.isNotBlank() }?.let(::emit)
            turn.add(assistant)
            if (resp.toolCalls.isEmpty()) {
                turn.add(ChatMessage(Role.USER, "Dein Werkzeugaufruf war kein gültiges JSON. Versuche es noch einmal oder antworte dem Nutzer direkt."))
            }
            rounds++
            if (rounds > maxToolRounds) {
                val msg = "Dafür brauche ich zu viele Schritte. Sag es mir bitte etwas einfacher."
                spoken.add(msg); listener.onSpeakable(msg)
                return finish(userText, spoken, used, true, offered)
            }
            for (call in resp.toolCalls) {
                val key = call.name + call.arguments.toString()
                val tool = registry.find(call.name)?.takeIf { it in offered }
                listener.onToolStart(call, tool)
                val result = if (!seen.add(key)) ToolResult(false, "Diesen Aufruf hast du schon gemacht, nutze das vorherige Ergebnis.")
                else registry.run(call, offered, userText)
                used.add(call to result)
                listener.onToolResult(call, result)
                turn.add(ChatMessage(Role.TOOL, result.text, toolName = call.name, toolOk = result.ok))
            }
        }

        var guarded = false
        if (used.isNotEmpty() && (blockedNumber || lastRoundEmitted == 0)) {
            // tools ran but the model said nothing usable (or garbled the numbers): use the tool's own wording
            val fallback = used.last().second.text
            spoken.add(fallback); listener.onSpeakable(fallback); guarded = true
        } else if (used.isEmpty() && blockedClaim) {
            val msg = "Das konnte ich gerade nicht ausführen. Sag es bitte noch einmal etwas anders."
            spoken.add(msg); listener.onSpeakable(msg); guarded = true
        } else if (used.isNotEmpty() && used.none { it.second.ok } && blockedClaim) {
            val fallback = used.last().second.text
            spoken.add(fallback); listener.onSpeakable(fallback); guarded = true
        }
        return finish(userText, spoken, used, guarded, offered)
    }

    private fun finish(
        userText: String,
        spoken: List<String>,
        used: List<Pair<ToolCall, ToolResult>>,
        guarded: Boolean,
        offered: List<Tool>,
    ): AgentReply {
        val text = spoken.joinToString(" ").trim()
        recentTools = used.map { it.first.name }.toSet()
        // follow-up questions ("und morgen?", "brauche ich eine Jacke?") need the data: pass it as context
        used.filter { it.second.ok }.takeIf { it.isNotEmpty() }?.let { ok ->
            recentFacts = ok.joinToString(" ") { it.second.text }.take(600)
        }
        history.add(ChatMessage(Role.USER, userText.take(2000)))
        history.add(ChatMessage(Role.ASSISTANT, text.take(1500)))
        while (history.sumOf { it.content.length } > historyCharBudget && history.size > 2) {
            history.removeAt(0); history.removeAt(0)
        }
        return AgentReply(text, used, guarded, offered.map { it.name })
    }
}
