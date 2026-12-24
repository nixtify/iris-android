package app.iris.today

import app.iris.skills.StoredLogin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * How often Today may ask a server by itself, because every question is a login there: once in [every], and not at all while the server
 * refuses the stored login. A changed login may be tried at once, and a server that was out of reach after two minutes: most of the time it
 * was the phone that had no network.
 *
 * @param elapsed milliseconds of a clock that nobody can set.
 */
internal class Pace(private val every: Duration, private val login: () -> StoredLogin, private val elapsed: () -> Long) {
    private class Asked(val at: Long, val login: Int, val wait: Duration)
    @Volatile private var asked: Asked? = null

    /** How long to wait before the next question; null when only another login can help. */
    fun wait(): Duration? {
        val login = login(); val last = asked
        return when {
            login.refused -> null
            last == null || last.login != login.version -> ZERO
            else -> (last.wait - (elapsed() - last.at).milliseconds).coerceAtLeast(ZERO)
        }
    }

    fun asks() { asked = Asked(elapsed(), login().version, every) }

    /** The question that was just asked did not get there. */
    fun missed() { asked = asked?.run { Asked(at, login, minOf(Again, every)) } }

    private companion object { val Again = 2.minutes }
}
