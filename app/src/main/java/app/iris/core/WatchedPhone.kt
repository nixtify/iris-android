package app.iris.core

import app.iris.agent.host.HostTurn
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger
import uniffi.iris_ffi.Phone

/**
 * The [phone] as the core sees it, noting in the current turn what is done with it. Should the core fail in the middle of a turn, this
 * is all that is left to tell whether the request may be carried out a second time, and whether a part of it is done. Everything that
 * changes something is listed here; the rest only reads, and of that only what is private is noted.
 */
internal class WatchedPhone(private val phone: Phone, private val turn: () -> HostTurn) : Phone by phone {
    /** An [action] counts as begun even if it throws, and as done only when its result says that it [worked]. */
    private inline fun <T> acting(worked: (T) -> Boolean, action: () -> T): T {
        val turn = turn()
        turn.acted = true
        return action().also { if (worked(it)) turn.succeeded = true }
    }

    override fun call(action: String, args: String, consent: String?) = acting(::ok) { phone.call(action, args, consent) }
    override fun device(action: String) = acting(::ok) { phone.device(action) }
    override fun putEntry(entry: String) = acting({ true }) { phone.putEntry(entry) }
    override fun deleteEntry(id: String) = acting({ it }) { phone.deleteEntry(id) }
    override fun schedule(entry: String) = acting({ it }) { phone.schedule(entry) }
    override fun unschedule(id: String) = acting({ true }) { phone.unschedule(id) }
    override fun keep(key: String, value: String?) = acting({ true }) { phone.keep(key, value) }
    override fun createTask(task: String) = acting({ it != null }) { phone.createTask(task) }
    override fun createEvent(event: String) = acting({ it != null }) { phone.createEvent(event) }
    override fun setAlarm(alarm: String) = acting({ it != null }) { phone.setAlarm(alarm) }
    override fun showAlarms() = acting({ it }) { phone.showAlarms() }
    override fun restore(token: String) = acting({ it }) { phone.restore(token) }
    override fun replyTo(key: String, message: String) = acting({ it }) { phone.replyTo(key, message) }

    // what the core looks up on its own names other people and the user's own words, and may end in no action that tells of it
    override fun entries(kind: String?) = phone.entries(kind).also { turn().sawOwnData = true }
    override fun entry(id: String) = phone.entry(id).also { turn().sawOwnData = true }
    override fun notifications(from: String) = phone.notifications(from).also { turn().sawOwnData = true; if (it != null) readOuts.incrementAndGet() }

    /** `{"ok": true, ...}`, as the phone's own actions and the device answer. */
    private fun ok(result: String): Boolean = runCatching { JSONObject(result).optBoolean("ok") }.getOrDefault(false)

    companion object {
        /** How often the core was handed the notifications of other apps. A sentence may ask for more than that, and only the last part is named. */
        val readOuts = AtomicInteger()
    }
}
