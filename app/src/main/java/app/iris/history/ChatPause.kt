package app.iris.history

import android.os.SystemClock
import java.time.Duration

/**
 * When the chat starts empty again: the app comes back after it was out of sight for longer than the pause that also begins a new
 * talk (`PAUSE_MS` in the core). While the app is in sight nothing is put away, however long nothing is said. [now] counts
 * milliseconds and does not jump when the clock is set.
 */
class ChatPause(private val now: () -> Long = SystemClock::elapsedRealtime) {
    private var hiddenAt: Long? = null

    fun hide() { hiddenAt = now() }

    /** The app is in sight again. True if the pause was over. */
    fun show(): Boolean {
        val since = hiddenAt ?: return false
        hiddenAt = null
        return now() - since > LENGTH.toMillis()
    }

    companion object { val LENGTH: Duration = Duration.ofMinutes(30) }
}
