package app.iris.today

import app.iris.skills.StoredLogin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * How often Today may ask a server by itself, because every question is a login there: once in [every], and not at all while the server
 * refuses the stored login. A changed login may be tried at once. A server that gave no answer is asked again after two minutes, because
 * most of the time it was the phone that had no network, and then after twice as long each time: it may also be one that lets nobody read.
 *
 * @param elapsed milliseconds of a clock that nobody can set.
 */
internal class Pace(private val every: Duration, private val login: () -> StoredLogin, private val elapsed: () -> Long) {
    private class Asked(val at: Long, val login: Int, val wait: Duration)
    @Volatile private var asked: Asked? = null
    /** What [asked] was before the question of the user. */
    @Volatile private var before: Asked? = null
    /** How often in a row there was no answer. */
    @Volatile private var misses = 0

    /** How long to wait before the next question; null when only another login can help. */
    fun wait(): Duration? {
        val login = login(); val last = asked
        return when {
            login.refused -> null
            last == null || last.login != login.version -> ZERO
            else -> (last.wait - (elapsed() - last.at).milliseconds).coerceAtLeast(ZERO)
        }
    }

    /** A question is asked now. One [between] two others is the user's: unless it is answered, nothing changes about when the next is due. */
    fun asks(between: Boolean = false) {
        val login = login().version
        if (asked?.login != login) misses = 0
        before = asked?.takeIf { between && it.login == login }
        asked = Asked(elapsed(), login, every)
    }

    /** Whether the question that was just asked was answered. */
    fun heard(answer: Boolean) {
        if (answer) { misses = 0; return }
        before?.let { asked = it; return }
        val wait = minOf(Again * (1 shl misses), every)
        if (wait < every) misses++
        asked = asked?.run { Asked(at, login, wait) }
    }

    private companion object { val Again = 2.minutes }
}
