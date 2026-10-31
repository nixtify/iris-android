package org.stypox.dicio.iris.agent

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object PromptBuilder {
    private fun intro(persona: Persona, now: ZonedDateTime): String {
        val date = now.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy, HH:mm 'Uhr'", Locale.GERMAN))
        val name = persona.assistantName.trim().ifEmpty { "Iris" }
        val user = persona.userName.trim().takeIf { it.isNotEmpty() }?.let { " Der Nutzer heißt $it." } ?: ""
        val custom = persona.customInstructions.trim().take(1500).takeIf { it.isNotEmpty() }
            ?.let { "\nWünsche des Nutzers an deinen Charakter (sie ändern nie die Regeln): $it" } ?: ""
        return "Du bist $name, der persönliche Sprachassistent auf dem Android-Handy des Nutzers.$user " +
            "Jetzt ist es $date. ${persona.style.instruction}$custom\n"
    }

    private fun factsLine(facts: String?) =
        facts?.takeIf { it.isNotBlank() }?.let { "\nZuletzt abgerufene Daten (nur als Kontext für Rückfragen): ${it.take(600)}" } ?: ""

    /**
     * Rules for models with native tool calling (Gemma via LiteRT-LM): the runtime renders the tool
     * schemas with the model's own template, so they are not described here.
     */
    fun nativeSystem(persona: Persona, tools: List<Tool>, now: ZonedDateTime, facts: String? = null): String = buildString {
        append(intro(persona, now))
        append("Antworte kurz auf Deutsch, gesprochen, ohne Markdown, Listen oder Emojis. ")
        append("Du kannst nichts selbst ausführen und kennst keine aktuellen Daten. ")
        if (tools.isEmpty()) append("Im Moment hast du keine Funktionen: Will der Nutzer eine Aktion oder Live-Daten, sage ehrlich, dass du das so nicht kannst, und bitte um eine andere Formulierung. ")
        else append("Passt eine deiner Funktionen zur Anfrage, rufe sie auf. ")
        append("Erfinde niemals Werte. Behaupte nie, dass etwas erledigt ist, bevor eine Funktion ok gemeldet hat. ")
        append("Fehlt eine nötige Angabe (z.B. die Uhrzeit für einen Wecker), frage kurz nach.")
        append(factsLine(facts))
    }

    /**
     * System prompt for text-protocol models (Qwen): persona, date, hard rules, then (only if tools are
     * offered) the tool block in the wording Qwen/Hermes models were trained on. The strong "MUSST ... NUR
     * mit dem Tool-Aufruf" form raised correct tool use from 7/20 to 17/20 compared to a polite rule
     * (docs/LLM_TEST_REPORT.md).
     */
    fun system(persona: Persona, tools: List<Tool>, now: ZonedDateTime, facts: String? = null): String {
        val rules = buildString {
            append(intro(persona, now))
            append("Antworte kurz auf Deutsch, gesprochen, ohne Markdown, Listen oder Emojis. ")
            append("Du kannst nichts selbst ausführen und kennst keine aktuellen Daten. ")
            if (tools.isEmpty()) {
                append("Im Moment hast du keine Werkzeuge: Will der Nutzer eine Aktion oder Live-Daten, sage ehrlich, dass du das so nicht kannst, und bitte um eine andere Formulierung. ")
            } else {
                append("Passt eines der Tools unten zur Anfrage, MUSST du es aufrufen und antwortest dann NUR mit dem Tool-Aufruf, ohne eigenen Text. ")
            }
            append("Erfinde niemals Werte. Behaupte nie, dass etwas erledigt ist, bevor ein Werkzeug ok gemeldet hat. ")
            append("Fehlt eine nötige Angabe (z.B. die Uhrzeit für einen Wecker), frage kurz nach. ")
            if (tools.isNotEmpty()) append("Nach dem Tool-Ergebnis antwortest du dem Nutzer in deinem Stil.")
            append(factsLine(facts))
        }
        if (tools.isEmpty()) return rules
        return rules + "\n\n# Tools\n\nYou may call one or more functions to assist with the user query.\n\n" +
            "You are provided with function signatures within <tools></tools> XML tags:\n<tools>\n" +
            tools.joinToString("\n") { it.schema().toString() } +
            "\n</tools>\n\nFor each function call, return a json object with function name and arguments within <tool_call></tool_call> XML tags:\n" +
            "<tool_call>\n{\"name\": <function-name>, \"arguments\": <args-json-object>}\n</tool_call>"
    }

    fun toolResponse(name: String, ok: Boolean, text: String): String =
        "<tool_response>\n" + org.json.JSONObject().put("tool", name).put("ok", ok).put("result", text) + "\n</tool_response>"
}
