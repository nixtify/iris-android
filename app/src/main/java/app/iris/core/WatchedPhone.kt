package app.iris.core

import app.iris.agent.host.HostTurn
import uniffi.iris_ffi.Phone

/**
 * The [phone] as the core sees it, noting in the current turn when something is done with it. Should the core fail in the middle of a
 * turn, this is all that is left to tell whether the request may be carried out a second time.
 */
internal class WatchedPhone(private val phone: Phone, private val turn: () -> HostTurn) : Phone by phone {
    private inline fun <T> acting(action: () -> T): T { turn().acted = true; return action() }

    override fun call(action: String, args: String) = acting { phone.call(action, args) }
    override fun putEntry(entry: String) = acting { phone.putEntry(entry) }
    override fun deleteEntry(id: String) = acting { phone.deleteEntry(id) }
    override fun createTask(task: String) = acting { phone.createTask(task) }
    override fun createEvent(event: String) = acting { phone.createEvent(event) }
    override fun setAlarm(alarm: String) = acting { phone.setAlarm(alarm) }
    override fun showAlarms() = acting { phone.showAlarms() }
    override fun device(action: String) = acting { phone.device(action) }
    override fun restore(token: String) = acting { phone.restore(token) }
    override fun replyTo(key: String, message: String) = acting { phone.replyTo(key, message) }
}
