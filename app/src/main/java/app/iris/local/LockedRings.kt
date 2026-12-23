package app.iris.local

import android.app.NotificationManager
import android.content.Context

/**
 * Timers and reminders between a restart and the first unlocking. The database cannot be opened then: this knows only the [RingPlan],
 * and notes there what it showed. [ReminderScheduler] takes over from it once the phone is unlocked.
 */
internal class LockedRings(private val context: Context) {
    private val plan = RingPlan(context)
    private val alarms = RingAlarms(context)
    private val notice = RingNotice(context, alarms)

    fun replan() = synchronized(LocalStore.lock) { plan.read().forEach(::set) }

    private fun set(ring: PlannedRing) { ring.next(System.currentTimeMillis())?.let { alarms.set(ring.id, ring.kind, it) } }

    fun deliver(id: String, dueAt: Long) = synchronized(LocalStore.lock) {
        val ring = plan.read().firstOrNull { it.id == id && dueAt in it.times && (it.shown == null || dueAt > it.shown) } ?: return
        val now = System.currentTimeMillis()
        val due = ring.next(now) ?: return
        // the clock was set back since the alarm was planned
        if (due > now + 1000) return set(ring)
        // What Iris may not show stays open, as it does after the unlocking.
        if (!notice.ringLocked(id, ring.kind, due)) return
        val shown = ring.copy(shown = due)
        plan.note(shown)
        set(shown)
    }

    /** "Stop" on the notification, or the notification swiped away. That it was shown is noted already, so it does not come again. */
    fun stop(id: String) = context.getSystemService(NotificationManager::class.java).cancel(id, RingNotice.NOTIFICATION)
}
