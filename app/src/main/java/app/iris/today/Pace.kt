package app.iris.today

import app.iris.skills.StoredLogin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.milliseconds

/**
 * How often Today may ask a server by itself, because every question is a login there: once in [every], and not at all while the server
 * refuses the stored login. A changed login may be tried at once.
 *
 * @param elapsed milliseconds of a clock that nobody can set.
 */
internal class Pace(private val every: Duration, private val login: () -> StoredLogin, private val elapsed: () -> Long) {
    private class Asked(val at: Long, val login: Int)
    @Volatile private var asked: Asked? = null

    /** How long to wait before the next question; null when only another login can help. */
    fun wait(): Duration? {
        val login = login(); val last = asked
        return when {
            login.refused -> null
            last == null || last.login != login.version -> ZERO
            else -> (every - (elapsed() - last.at).milliseconds).coerceAtLeast(ZERO)
        }
    }

    fun asks() { asked = Asked(elapsed(), login().version) }
}
