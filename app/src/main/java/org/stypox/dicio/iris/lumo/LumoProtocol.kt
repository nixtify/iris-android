package org.stypox.dicio.iris.lumo

import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.actions.ExtraKind
import org.stypox.dicio.iris.dialogue.DialogReply
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.nluRegex
import java.time.ZonedDateTime

sealed interface LumoReply {
    /** [memory]: changes the model proposed for the user's memory ("set name: Ada; forget job"), checked before use. */
    data class Text(val text: String, val memory: String = "") : LumoReply
    data class Ask(val slot: LumoSlot) : LumoReply
    data class Tool(val skill: String, val command: String) : LumoReply
}
enum class LumoSlot { TIME, DATE, PLACE, DURATION, TITLE, TARGET, CHOICE }
class LumoProtocolException(val code: String) : Exception(code)

/** The model proposes data. Only the local evaluator can grant permissions and perform an action. */
object LumoProtocol {
    const val MAX_REPLY = 16_384
    fun parse(raw: String, request: String, enabled: Set<String>): LumoReply {
        if (raw.length > MAX_REPLY) throw LumoProtocolException("oversized_reply")
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = Regex("^```(?:json)?\\s*([\\s\\S]*?)\\s*```$", RegexOption.IGNORE_CASE)
                .matchEntire(text)?.groupValues?.get(1) ?: throw LumoProtocolException("invalid_fence")
        }
        if (!text.startsWith('{') || !text.endsWith('}')) throw LumoProtocolException("json_required")
        val fields = stringObject(text)
        fun string(key: String) = fields[key] ?: throw LumoProtocolException("invalid_field")
        if (string("request") != request) throw LumoProtocolException("wrong_request")
        val keys = fields.keys
        return when (string("type")) {
            "tool" -> {
                if (keys != setOf("request", "type", "skill", "command")) throw LumoProtocolException("unexpected_fields")
                val id = string("skill"); val command = string("command").trim()
                if (id !in enabled || id in setOf("text", "listening")) throw LumoProtocolException("disabled_skill")
                if (command.length !in 2..1024 || command.any { it.code < 32 }) throw LumoProtocolException("invalid_command")
                LumoReply.Tool(id, command)
            }
            "ask" -> {
                if (keys != setOf("request", "type", "slot")) throw LumoProtocolException("unexpected_fields")
                val slot = LumoSlot.entries.firstOrNull { it.name.lowercase() == string("slot") } ?: throw LumoProtocolException("invalid_slot")
                LumoReply.Ask(slot)
            }
            "reply" -> {
                if (keys != setOf("request", "type", "text") && keys != setOf("request", "type", "text", "memory")) throw LumoProtocolException("unexpected_fields")
                val answer = string("text").trim()
                if (answer.isEmpty() || answer.length > 4000 || answer.any { it.code < 32 && it != '\n' && it != '\t' }) throw LumoProtocolException("invalid_text")
                LumoReply.Text(answer, fields["memory"].orEmpty().take(600))
            }
            else -> throw LumoProtocolException("unknown_type")
        }
    }

    /** Android's JSONObject accepts duplicate keys and trailing objects; this bounded string-only grammar does not. */
    private fun stringObject(text: String): Map<String, String> {
        var index = 0
        fun fail(): Nothing = throw LumoProtocolException("invalid_json")
        fun white() { while (index < text.length && text[index] in " \r\n\t") index++ }
        fun char(value: Char) { white(); if (index >= text.length || text[index++] != value) fail() }
        fun string(): String {
            white(); if (index >= text.length || text[index++] != '"') fail()
            val out = StringBuilder()
            while (index < text.length) {
                val c = text[index++]
                when {
                    c == '"' -> return out.toString()
                    c.code < 32 -> fail()
                    c == '\\' -> {
                        if (index >= text.length) fail()
                        when (val escape = text[index++]) {
                            '"', '\\', '/' -> out.append(escape)
                            'b' -> out.append('\b'); 'f' -> out.append('\u000c')
                            'n' -> out.append('\n'); 'r' -> out.append('\r'); 't' -> out.append('\t')
                            'u' -> {
                                if (index + 4 > text.length) fail()
                                val code = text.substring(index, index + 4).toIntOrNull(16) ?: fail()
                                out.append(code.toChar()); index += 4
                            }
                            else -> fail()
                        }
                    }
                    else -> out.append(c)
                }
            }
            fail()
        }
        char('{'); white()
        val fields = linkedMapOf<String, String>()
        if (index < text.length && text[index] == '}') index++
        else while (true) {
            val key = string(); char(':'); val value = string()
            if (key in fields || fields.size >= 5) fail()
            fields[key] = value; white()
            if (index >= text.length) fail()
            when (text[index++]) { '}' -> break; ',' -> Unit; else -> fail() }
        }
        white(); if (index != text.length) fail()
        return fields
    }

    fun prompt(input: String, request: String, language: String, capabilities: List<LumoCapability>, receipt: String?, now: ZonedDateTime = ZonedDateTime.now(), nativeTools: Boolean = false, persona: String = "", currentInfo: Boolean = false) = LumoPromptTemplates.prompt(input, request, language, capabilities, receipt, now, nativeTools, persona, currentInfo)
    fun compact(input: String, request: String, language: String, capabilities: List<LumoCapability>, receipt: String?, now: ZonedDateTime = ZonedDateTime.now(), persona: String = "", currentInfo: Boolean = false) = LumoPromptTemplates.compact(input, request, language, capabilities, receipt, now, persona, currentInfo)
    fun bootstrap(request: String, language: String, capabilities: List<LumoCapability>, nativeTools: Boolean) = LumoPromptTemplates.bootstrap(request, language, capabilities, nativeTools)

    /** Do not forward phone books, appointments or notification contents into the cloud conversation. */
    fun receipt(skill: String, speech: String?, dialog: Boolean = false): String = JSONObject().put("skill", skill)
        .put("status", if (dialog) "local_dialog_pending" else "handled_locally").put("verified_completion", false)
        .also { if (skill !in setOf("telephone", "calendar", "notify")) speech?.take(1200)?.let { text -> it.put("local_answer", text) } }.toString()
}

/** Pure identity checks run BEFORE IntentBridge.prepare, which can set an alarm. */
object LumoRouting {
    val synthetic = setOf("alarm", "date")
    fun id(kind: IntentKind): String = when (kind) {
        IntentKind.WEATHER -> "weather"
        IntentKind.TIME -> "current_time"
        IntentKind.DATE -> "date"
        IntentKind.ALARM_SET, IntentKind.ALARM_NEXT, IntentKind.ALARM_LIST -> "alarm"
        IntentKind.TIMER_SET, IntentKind.TIMER_QUERY, IntentKind.TIMER_CANCEL -> "timer"
        IntentKind.CALENDAR_QUERY, IntentKind.CALENDAR_CREATE -> "calendar"
    }
    fun id(kind: ExtraKind) = kind.skillId
    fun matches(expected: String?, classified: String?) = expected == null || classified == null || expected == classified
    fun needsConfirmation(tool: LumoReply.Tool): Boolean {
        val partial = org.stypox.dicio.iris.nlu.IntentRouter.route(tool.command, "de") ?: org.stypox.dicio.iris.nlu.IntentRouter.route(tool.command, "en")
        if (partial?.clarification != null) return false // A native slot question has no side effect to approve yet.
        // These workflows already request their own final confirmation before writing/calling.
        if (tool.skill in setOf("telephone", "calendar")) return false
        if (tool.skill in setOf("weather", "current_time", "date", "calculator", "device", "joke", "translation", "lyrics", "notify", "media", "flashlight", "navigation", "search", "music-recognition", "system-panels")) return false
        if (tool.skill == "open") return org.stypox.dicio.iris.actions.ExtraCommandParser.parse(tool.command, "de")?.kind == ExtraKind.WEBSITE || org.stypox.dicio.iris.actions.ExtraCommandParser.parse(tool.command, "en")?.kind == ExtraKind.WEBSITE
        val t = DialogReply.normalize(tool.command)
        if (tool.skill == "alarm" && nluRegex("\\b(?:nächste|nächster|welche|wann|next|which|when)\\b").containsMatchIn(t)) return false
        if (tool.skill == "timer" && nluRegex("\\b(?:welche|laufen|which|running)\\b").containsMatchIn(t)) return false
        if (tool.skill == "media" && nluRegex("^(?:welches|welcher|wie heißt|was läuft|what|which)\\b").containsMatchIn(t)) return false
        return true
    }
}

/** Guards capability answers, not general world knowledge. Phone facts always come from local skills. */
object LumoClaims {
    fun requiresTool(question: String): Boolean {
        val t = DialogReply.normalize(question)
        if (nluRegex("^(?:wie funktioniert|wie funktionieren|erkläre was|what is a|how does|how do)\\b").containsMatchIn(t)) return false
        if (org.stypox.dicio.iris.nlu.IntentRouter.route(question, "de") != null || org.stypox.dicio.iris.nlu.IntentRouter.route(question, "en") != null ||
            org.stypox.dicio.iris.actions.ExtraCommandParser.parse(question, "de") != null || org.stypox.dicio.iris.actions.ExtraCommandParser.parse(question, "en") != null) return true
        return nluRegex("\\b(?:wetter|weather|wecker|alarm|alarms|timer|akkustand|battery|benachrichtigungen|notifications|kalender|calendar|termine|appointments)\\b").containsMatchIn(t) ||
            nluRegex("\\b(?:wie (?:viel|spät).*uhr|what time|welches lied|what song|schalte|öffne|rufe|call|open|turn on|turn off)\\b").containsMatchIn(t)
    }
    /**
     * Questions about recent events (news, "aktuelle Meldungen", latest developments). They are not phone data and
     * not a local skill; only a real web search can answer them honestly. Phone words keep them local.
     */
    fun needsCurrentInfo(question: String): Boolean {
        val t = DialogReply.normalize(question)
        if (nluRegex("\\b(?:mein|meine|meinen|meinem|meiner|mir|habe ich|auf meinem|my|do i have|on my)\\b").containsMatchIn(t)) return false
        if (requiresTool(question)) return false
        return nluRegex("\\b(?:aktuell\\w*|neueste\\w*|neuigkeiten|nachrichten|meldungen|schlagzeilen|news|headlines|latest|breaking|current events|what happened|was ist passiert|was passiert gerade|was gibt es neues|im moment los)\\b").containsMatchIn(t)
    }
    fun unsupportedCompletion(answer: String): Boolean {
        val t = DialogReply.normalize(answer)
        if (nluRegex("^(?:erledigt|ist erledigt|done|all done|alles erledigt)[.!]?(?:$| )").containsMatchIn(t)) return true
        return nluRegex("\\b(?:wecker|alarm|timer|termin|event|appointment|nachricht|message|taschenlampe|flashlight)\\b.{0,90}\\b(?:gestellt|gesetzt|gestartet|erstellt|gesendet|eingeschaltet|ausgeschaltet|set|started|created|sent|turned)\\b").containsMatchIn(t) ||
            nluRegex("\\b(?:habe ich|ich habe|i have|i ve)\\b.{0,80}\\b(?:angerufen|geöffnet|ausgeführt|called|opened|executed)\\b").containsMatchIn(t)
    }
}
