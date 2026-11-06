package org.stypox.dicio.iris.memory

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One logged exchange. [route] is local/ai/ai_failed; [reason] says why the AI (or no function) answered. */
data class LogEntry(val atMs: Long, val language: String, val route: String, val reason: String, val skill: String, val user: String, val reply: String, val net: String = "") {
    fun json(): JSONObject = JSONObject().put("t", atMs).put("lang", language).put("route", route).put("reason", reason).put("skill", skill).put("user", user).put("reply", reply).put("net", net)
    companion object {
        fun parse(line: String): LogEntry? = try { JSONObject(line).let { LogEntry(it.getLong("t"), it.optString("lang"), it.optString("route"), it.optString("reason"), it.optString("skill"), it.optString("user"), it.optString("reply"), it.optString("net")) } } catch (_: Exception) { null }
    }
}

/** Pure formatting and bounds for the opt-in conversation log. */
object ConversationLogFormat {
    const val MAX_ENTRIES = 5000
    const val MAX_TEXT = 600
    fun entry(now: Long, language: String, route: String, reason: String, skill: String, user: String, reply: String, net: String = "") =
        LogEntry(now, language.take(8), route.take(16), reason.take(64), skill.take(40), user.filterNot { it.isISOControl() }.take(MAX_TEXT), reply.filterNot { it.isISOControl() }.take(MAX_TEXT), net.filterNot { it.isISOControl() }.take(200))

    /** Short statistics that show where Iris should get better: how often local functions answered, how often the AI had to. */
    fun summary(entries: List<LogEntry>): String {
        if (entries.isEmpty()) return "0"
        val local = entries.count { it.route == "local" }; val ai = entries.count { it.route == "ai" }; val failed = entries.count { it.route == "ai_failed" }
        val noMatch = entries.count { it.reason == "no_local_match" }
        return "${entries.size} Einträge · lokal $local · KI $ai · KI-Fehler $failed · davon ohne lokale Funktion $noMatch"
    }

    fun markdown(entries: List<LogEntry>, zone: java.util.TimeZone = java.util.TimeZone.getDefault(), versions: String = ""): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).apply { timeZone = zone }
        return buildString {
            append("# Iris conversation log\n\n").append(versions).append(summary(entries)).append("\n\n")
            append("Route: local = Iris function answered; ai = online AI answered; ai_failed = online AI failed.\n")
            append("Reason: no_local_match = no local function understood it; follow_up = short follow-up of an AI turn; ai_first_setting = function handed to the AI by setting; ai_preferred = AI-first mode.\n\n")
            entries.forEach { e ->
                append("## ").append(fmt.format(Date(e.atMs))).append(" · ").append(e.language).append(" · ").append(e.route)
                if (e.reason.isNotBlank()) append(" · ").append(e.reason)
                if (e.skill.isNotBlank()) append(" · ").append(e.skill)
                append("\n- User: ").append(e.user).append("\n- Iris: ").append(e.reply)
                if (e.net.isNotBlank()) append("\n- Net: ").append(e.net)
                append("\n\n")
            }
        }
    }
}

/** Opt-in, on-device only. Off by default; export is a user action; no automatic upload. */
object ConversationLog {
    private fun file(context: Context) = File(context.applicationContext.filesDir, "iris-conversations.jsonl")
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("iris-memory", Context.MODE_PRIVATE)
    /** Off by default; a full-logs test build (perf) starts with it on, so unanswered questions can be learned from. */
    fun enabled(context: Context): Boolean = prefs(context).getBoolean("log-enabled", com.anisync.android.BuildConfig.FULL_LOGS)
    fun setEnabled(context: Context, value: Boolean) { prefs(context).edit().putBoolean("log-enabled", value).apply(); if (!value) clear(context) }

    @Synchronized fun append(context: Context, entry: LogEntry) {
        if (!enabled(context)) return
        try {
            val f = file(context)
            f.appendText(entry.json().toString() + "\n")
            // Trim only now and then, so each line does not rewrite the whole file.
            if (f.length() > ConversationLogFormat.MAX_ENTRIES * 400L) {
                f.writeText(f.readLines().takeLast(ConversationLogFormat.MAX_ENTRIES).joinToString("\n") + "\n")
            }
        } catch (_: Exception) { }
    }
    @Synchronized fun read(context: Context): List<LogEntry> = try { file(context).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull { LogEntry.parse(it) } } catch (_: Exception) { emptyList() }
    @Synchronized fun clear(context: Context) { file(context).delete() }
}
