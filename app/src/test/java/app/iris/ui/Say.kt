package app.iris.ui

import app.iris.assistant.Assistant
import app.iris.assistant.Reply
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.robolectric.shadows.ShadowLooper

/**
 * Says [text] to this assistant and waits for the answer. The assistant runs on its own thread, as in the app; the test's thread
 * keeps the main looper turning, so work that needs the main thread can finish.
 */
internal fun Assistant.say(text: String): Reply = answering { respond(text) }

internal fun Assistant.answering(ask: suspend Assistant.() -> Reply): Reply {
    val out = AtomicReference<Reply>()
    val asking = Thread { out.set(try { runBlocking { ask() } } catch (e: Throwable) { Reply("<<CRASH ${e.javaClass.simpleName}: ${e.message?.take(120)}>>") }) }
    asking.start()
    val end = System.currentTimeMillis() + 30_000
    while (asking.isAlive && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); asking.join(10) }
    return out.get() ?: Reply("<<TIMEOUT>>")
}
