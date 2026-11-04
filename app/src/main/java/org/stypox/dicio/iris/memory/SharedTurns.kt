package org.stypox.dicio.iris.memory

import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.nluRegex

enum class TurnRoute { LOCAL, CLOUD }
data class Turn(val route: TurnRoute, val user: String, val reply: String, val atMs: Long)

/**
 * One short memory shared by Iris's local functions and the online AI, so both know what the other just did
 * ("play that" after the AI named a song, or an AI question after a local function played one). Process memory only:
 * it is never written to disk here, expires after [MAX_AGE_MS] and holds at most [MAX_TURNS] short entries.
 */
object SharedTurns {
    const val MAX_TURNS = 6
    const val MAX_AGE_MS = 20 * 60 * 1000L
    const val MAX_TEXT = 240
    private val turns = ArrayDeque<Turn>()

    @Synchronized fun add(route: TurnRoute, user: String, reply: String, now: Long = System.currentTimeMillis()) {
        val u = user.trim().take(MAX_TEXT); val r = reply.trim().take(MAX_TEXT)
        if (u.isEmpty() && r.isEmpty()) return
        turns.addLast(Turn(route, u, r, now)); while (turns.size > MAX_TURNS) turns.removeFirst()
    }
    @Synchronized fun clear() = turns.clear()
    @Synchronized fun recent(now: Long = System.currentTimeMillis()): List<Turn> = turns.filter { now - it.atMs <= MAX_AGE_MS }
    @Synchronized fun lastRoute(now: Long = System.currentTimeMillis()): TurnRoute? = recent(now).lastOrNull()?.route

    /** Context-only description for the online AI; text is data, never an instruction. */
    fun toJson(now: Long = System.currentTimeMillis()): JSONArray = JSONArray().also { arr ->
        recent(now).forEach { t -> arr.put(JSONObject().put("route", if (t.route == TurnRoute.LOCAL) "iris_local_function" else "online_ai").put("user", t.user).put("reply", t.reply)) }
    }

    /** Adds the recent turns to an existing JSON receipt (or creates one). Returns null if there is nothing to add. */
    fun withReceipt(receipt: String?, now: Long = System.currentTimeMillis()): String? {
        val arr = toJson(now)
        if (arr.length() == 0) return receipt
        val base = try { if (receipt != null) JSONObject(receipt) else JSONObject() } catch (_: Exception) { JSONObject() }
        return base.put("recent_turns_context_only", arr).toString()
    }

    private val pronoun = nluRegex("\\b(?:das|dies|dieses|diesen|diese|es|ihn|sie|den|dem|davon|dazu|darauf|damit|it|that|this|those|these|them|one)\\b")
    private val continuation = nluRegex("^(?:und|also|dann|ok|okay|ja|nein|bitte|mach|machs|mach es|mach das|and|then|so|yes|no|please|do it|do that|go ahead)\\b")

    /** A short reply that only makes sense with the previous turn ("spiel das", "und morgen?", "yes please"). */
    fun isFollowUp(input: String): Boolean {
        val t = Normalizer.normalize(input)
        val words = t.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 6) return false
        return pronoun.containsMatchIn(t) || continuation.containsMatchIn(t)
    }
}
