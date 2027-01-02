package app.iris.assistant

/**
 * When the conversation at hand began, whoever answers in it: with the first line after half an hour of quiet. What was done before is
 * not meant by "undo".
 */
internal class TalkClock(private val now: () -> Long = System::currentTimeMillis) {
    private var heard = 0L
    private var answered = 0L

    @get:Synchronized var beganAt = 0L
        private set

    /** The user said something. */
    @Synchronized fun line() {
        val at = now()
        if (at - maxOf(heard, answered) > QUIET_MS) beganAt = at
        heard = at
    }

    /** Iris answered: an answer that took long is no quiet. */
    @Synchronized fun answered() { answered = now() }

    companion object { const val QUIET_MS = 30 * 60_000L }
}
