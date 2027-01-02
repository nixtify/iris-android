package app.iris.ui

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.robolectric.shadows.ShadowLooper

/** Lets the main thread and the work behind it go on until [done], at most 20 seconds. */
internal fun settle(what: String, done: () -> Boolean) {
    val end = System.currentTimeMillis() + 20_000
    while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(5) }
    assertTrue(what, done())
}
