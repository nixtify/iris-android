package app.iris.core

import uniffi.iris_ffi.Phone

/**
 * The [phone] with every text it hands to the core made [wellFormed]: an entry, a notification or a setting can hold half a character, and
 * the way into the core throws at it, which would stop the core with every later call. A method that returns text is listed here;
 * HalfCharactersTest notices one that is missing.
 */
internal class WellFormedPhone(private val phone: Phone) : Phone by phone {
    override fun zone() = phone.zone().wellFormed()
    override fun setting(key: String) = phone.setting(key)?.wellFormed()
    override fun call(action: String, args: String, consent: String?) = phone.call(action, args, consent).wellFormed()
    override fun prepare(action: String, args: String) = phone.prepare(action, args).wellFormed()
    override fun taskLists() = phone.taskLists()?.wellFormed()
    override fun createTask(task: String) = phone.createTask(task)?.wellFormed()
    override fun createEvent(event: String) = phone.createEvent(event)?.wellFormed()
    override fun alarmState() = phone.alarmState().wellFormed()
    override fun device(action: String) = phone.device(action).wellFormed()
    override fun nowPlaying() = phone.nowPlaying()?.wellFormed()
    override fun notifications(from: String) = phone.notifications(from)?.wellFormed()
    override fun entries(kind: String?) = phone.entries(kind).wellFormed()
    override fun entry(id: String) = phone.entry(id)?.wellFormed()
}
