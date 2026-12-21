package org.stypox.dicio.iris.memory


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
}
