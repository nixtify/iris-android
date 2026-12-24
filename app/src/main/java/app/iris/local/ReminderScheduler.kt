package app.iris.local

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import app.iris.start.FirstUnlock
import java.util.concurrent.Executors

/**
 * Plans and delivers Iris' own reminders and timers.
 *
 * A reminder arrives as a normal notification with "Done" and "In 10 minutes". A timer shows its countdown while it
 * runs and rings like an alarm (alarm volume, repeating) when it ends, until it is stopped or five minutes have passed.
 */
class ReminderScheduler(private val context: Context) {
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val access = RingAccess(context)
    private val alarms = RingAlarms(context)
    private val notice = RingNotice(context, alarms)
    private val running = RunningNotice(context, alarms)
    private val plan = RingPlan(context)

    /** Why the timer may not ring as an alarm, read back from the channel. A channel keeps the settings it was created with, so the code alone proves nothing. */
    enum class RingProblem { SILENT, NOT_ALARM, LOW_IMPORTANCE }

    fun ringProblem(): RingProblem? {
        notice.ensureChannels()
        return manager.getNotificationChannel(TIMER_RING)?.let(::ringProblemOf)
    }

    /** The system page of the timer-finished channel: sound, importance and Do Not Disturb exceptions as Android applies them. */
    fun ringSettings(): Intent = access.channelSettings(TIMER_RING)

    fun notificationsAllowed(kind: EntryKind? = null): Boolean = access.notificationsAllowed(kind)

    fun exactAllowed(): Boolean = access.exactAllowed()

    /**
     * Plans [entry] for the core, which tells the user what became of it: true only when they will notice it. A reminder nobody would
     * notice now is planned all the same, so that it comes once the user allows it; a timer is not, a forgotten one helps nobody.
     */
    fun scheduleHeard(entry: LocalEntry): Boolean {
        // a paused timer does not ring anyway
        if (entry.paused || entry.waits || access.notificationsAllowed(entry.kind, steps = entry.sequence != null)) return schedule(entry)
        if (entry.kind != EntryKind.TIMER) schedule(entry)
        return false
    }

    fun schedule(entry: LocalEntry): Boolean {
        // A paused timer has no alarm, and neither has a sequence that waits; the notification says where it stands.
        if (entry.paused || entry.waits) { alarms.cancel(entry.id); showRunning(entry); return true }
        if (!entry.pending || entry.dueAt == null) return false
        val planned = alarms.set(entry.id, entry.kind, entry.dueAt, entry.sequence?.step?.durationMs)
        if (planned && entry.kind == EntryKind.TIMER) showRunning(entry)
        return planned
    }

    /** The countdown in the notification shade while a timer runs; silent, and gone when the timer ends or is stopped. */
    private fun showRunning(entry: LocalEntry) {
        if (!notificationsAllowed(EntryKind.TIMER)) return
        try {
            notice.ensureChannels(steps = entry.sequence != null)
            if (access.channelOpen(TIMER_RUNNING)) running.show(entry)
        } catch (_: RuntimeException) { /* the timer itself is planned; only its countdown is not shown */ }
    }

    fun cancel(entry: LocalEntry) {
        alarms.cancel(entry.id)
        clear(entry.id)
    }

    /** Takes everything about the entry [id] off the screen. */
    private fun clear(id: String) { manager.cancel(id, NOTIFICATION); manager.cancel(id, RingNotice.SIGNAL) }

    fun replan() = settled { store ->
        MutedRings(context).look()
        val entries = store.all()
        plan.replace(entries)
        val now = System.currentTimeMillis()
        val shown = onScreen().keys
        entries.forEach { entry ->
            when {
                entry.pending && entry.dueAt != null || entry.waits -> schedule(entry)
                // a sequence that waited and whose steps cannot be read any more: a timer without a time, which would never ring
                entry.kind == EntryKind.TIMER && entry.pending && !entry.paused -> { cancel(entry); store.delete(entry.id) }
                // A timer that has rung and is no longer on screen is over; a delivered reminder stays visible for a month.
                entry.kind == EntryKind.TIMER && !entry.pending && (entry.id !in shown || (entry.dueAt ?: 0) < now - RingNotice.LONG_OVER_MILLIS - RING_MILLIS) -> store.delete(entry.id)
                entry.kind == EntryKind.REMINDER && !entry.pending && (entry.dueAt ?: now) < now - 30L * 86_400_000 -> store.delete(entry.id)
            }
        }
    }

    /** The notifications of entries that are on screen, with the time they were shown. */
    private fun onScreen(): Map<String, Long> =
        runCatching { manager.activeNotifications.filter { it.id == NOTIFICATION }.mapNotNull { shown -> shown.tag?.let { it to shown.postTime } }.toMap() }.getOrDefault(emptyMap())

    /**
     * Works on the store after taking over what rang while the phone was locked after a restart. The core hears of it only when the store
     * is free again: a sentence it works on holds the core and waits for the store.
     */
    private fun <T> settled(work: (LocalStore) -> T): T {
        val (told, result) = synchronized(LocalStore.lock) { LocalStore(context).let { settle(it) to work(it) } }
        told.forEach(::tell)
        return result
    }

    /** On a thread of its own: a sentence the core works on can take as long as the network does, and the next timer must not wait for it. */
    private fun tell(id: String) = tellCore.execute { app.iris.core.CoreBridge.rang(context, id) }

    /**
     * What [LockedRings] noted becomes part of the database, whose word counts: an entry that is gone or was moved is left as it is. The
     * others have rung and do not ring again, their next time is planned. A reminder gets its title without a sound, also when it was
     * stopped or left the screen, because nobody could read yet what it was about. Returns those reminders.
     */
    private fun settle(store: LocalStore): List<String> {
        val planned = plan.read()
        // set before the unlocking for an entry that is no longer there
        planned.filter { store.get(it.id) == null }.forEach { alarms.cancel(it.id) }
        val rang = planned.filter { it.shown != null }
        if (rang.isEmpty()) return emptyList()
        val screen = onScreen()
        val told = rang.sortedBy { it.shown }.mapNotNull { ring ->
            val shown = ring.shown ?: return@mapNotNull null
            val entry = store.get(ring.id)?.takeIf { it.pending && !it.paused && it.dueAt == ring.times.first() }
            val shownAt = screen[ring.id]
            // The plan holds only the next few times. When more were missed, the notification stood for all of them, not only for its own.
            val dueAt = maxOf(shown, shownAt?.let { entry?.lastDue(it) } ?: shown)
            when {
                entry == null -> { manager.cancel(ring.id, NOTIFICATION); null }
                // Only the step that ran could ring while the phone was locked. The sequence goes on from there, and what came after it is new.
                entry.sequence != null -> { manager.cancel(ring.id, NOTIFICATION); moveOn(store, entry, rang = shown, stopped = shownAt == null); null }
                // stopped, or its five minutes are over
                entry.kind == EntryKind.TIMER && shownAt == null -> { store.delete(entry.id); null }
                else -> {
                    notice.addTitle(entry, dueAt, shownAt)
                    advance(store, entry, dueAt, shownAt ?: System.currentTimeMillis())
                    entry.id.takeIf { entry.kind == EntryKind.REMINDER }
                }
            }
        }
        plan.replace(store.all())
        return told
    }

    /** [entry] was shown at [shownAt] for its time [dueAt]: plans the next time, or keeps it as delivered. */
    private fun advance(store: LocalStore, entry: LocalEntry, dueAt: Long, shownAt: Long) {
        val next = entry.nextAfter(dueAt)
        when {
            next != null -> { store.put(next); schedule(next) }
            // only reported, it does not ring: nothing is left to stop or to start again
            entry.kind == EntryKind.TIMER && RingNotice.longOver(dueAt, shownAt) -> store.delete(entry.id)
            else -> store.put(entry.copy(pending = false))
        }
    }

    fun deliver(id: String, dueAt: Long) {
        // Told to the core only after the store is free again, see settled.
        if (settled { store -> show(store, id, dueAt) } == EntryKind.REMINDER) tell(id)
    }

    /** Shows what is due and plans what comes next. Returns what rang, null when nothing did. */
    private fun show(store: LocalStore, id: String, dueAt: Long): EntryKind? {
        val entry = store.get(id)?.takeIf { it.pending && !it.paused && it.dueAt == dueAt } ?: return null
        val now = System.currentTimeMillis()
        if (dueAt > now + 1000) { schedule(entry); return null }
        if (entry.sequence != null) return moveOn(store, entry)
        // Of a repeating reminder that was missed several times only the last one comes.
        val last = entry.lastDue(now) ?: dueAt
        if (!notificationsAllowed(entry.kind)) {
            // A blocked reminder stays open: it is planned again once the user allows it. A timer is over; days later it helps nobody.
            if (entry.kind == EntryKind.TIMER) { manager.cancel(id, NOTIFICATION); store.delete(id) }
            return null
        }
        if (!notice.ring(entry, last)) return null
        advance(store, entry, last, now)
        return entry.kind
    }

    /**
     * The time of a sequence has come: it is stored and planned as it stands now, and only then the user hears of it. What breaks off in
     * between costs a sound and never the sequence. However late this is, only the step that runs now is signalled.
     *
     * [rang]: the step that was over then has rung before the phone was unlocked, and does not run again when the clock was set back
     * since. [stopped]: that ringing is over, so the same moment is not signalled a second time.
     */
    private fun moveOn(store: LocalStore, entry: LocalEntry, rang: Long? = null, stopped: Boolean = false): EntryKind? {
        val now = maxOf(System.currentTimeMillis(), rang ?: 0)
        val (next, moved, since) = entry.caughtUp(now)
        // the clock was set back since the alarm was planned, or the alarm came a moment early
        if (moved == Moved.NOT) { schedule(entry); return null }
        manager.cancel(entry.id, RingNotice.SIGNAL)
        val signal = !(stopped && since == rang)
        if (moved == Moved.ENDED) {
            // over, and nobody will hear or has heard of it: as for a single timer nothing of it stays
            if (!signal || !notificationsAllowed(EntryKind.TIMER)) { cancel(entry); store.delete(entry.id); return null }
            alarms.cancel(entry.id)
            advance(store, next, since, now)
            return EntryKind.TIMER.takeIf { notice.ring(next, since) }
        }
        store.put(next)
        schedule(next)
        val heard = signal && if (moved == Moved.WAITS) notice.ringWaiting(next, since) else notice.signalStep(next)
        return EntryKind.TIMER.takeIf { heard }
    }

    /** "Done"/"Stop" on the notification, or the notification swiped away. A finished timer is removed; a reminder stays in the list as delivered. */
    fun done(id: String) = settled { store ->
        clear(id)
        val entry = store.get(id) ?: return@settled
        if (entry.kind == EntryKind.TIMER) { alarms.cancel(entry.id); store.delete(id) }
    }

    /**
     * "Stop" on a notification without a title, or that one swiped away, when it arrives after the unlocking. A reminder keeps the title
     * it got meanwhile or gets now: what was pressed was the notification that did not say yet what it is about. Of a sequence only the
     * step that rang is stopped, as it is before the unlocking: the notification did not say that more steps follow. When the entry is
     * gone already, what stands there now is the report of its end, and that stays.
     */
    fun stopUnread(id: String) {
        val stopped = synchronized(LocalStore.lock) { LocalStore(context).get(id)?.also { if (it.sequence != null) stopNoted(id) } }
        val left = settled { store -> store.get(id)?.kind }
        if (stopped != null && stopped.sequence == null && left != EntryKind.REMINDER) done(id)
    }

    /** Takes what rang for [id] before the unlocking off the screen. Once it was taken over, the countdown stands in its place and stays. */
    private fun stopNoted(id: String) { if (plan.read().any { it.id == id && it.shown != null }) manager.cancel(id, NOTIFICATION) }

    /** "In 10 minutes": a new single reminder with the same words, so a repeating one keeps its rhythm. */
    fun snooze(id: String) = settled { store ->
        manager.cancel(id, NOTIFICATION)
        val entry = store.get(id)?.takeIf { it.kind == EntryKind.REMINDER } ?: return@settled
        val again = LocalEntry(kind = EntryKind.REMINDER, title = entry.title, dueAt = System.currentTimeMillis() + SNOOZE_MILLIS)
        store.put(again)
        schedule(again)
    }

    // --- Timer controls: the same four steps for the voice, the card, the list and the notification. Each returns the timer as it now is, or null when it is gone. ---

    fun startTimer(seconds: Long, title: String): LocalEntry = synchronized(LocalStore.lock) {
        newTimer(seconds, title).also { LocalStore(context).put(it); schedule(it) }
    }

    /** Starts a timer only if the user will notice its end, like [scheduleHeard] for the core. Null when they would not; then nothing is left of it. */
    fun startHeard(seconds: Long, title: String): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = newTimer(seconds, title)
        if (!notificationsAllowed(EntryKind.TIMER)) return@synchronized null
        store.put(entry)
        if (schedule(entry)) return@synchronized entry
        cancel(entry)
        store.delete(entry.id)
        null
    }

    private fun newTimer(seconds: Long, title: String) =
        LocalEntry(kind = EntryKind.TIMER, title = title, dueAt = System.currentTimeMillis() + seconds * 1000, durationMs = seconds * 1000)

    fun pause(id: String): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.kind == EntryKind.TIMER && it.pending && !it.paused } ?: return@synchronized null
        val now = System.currentTimeMillis()
        // its time has come, and it rings in a moment
        if (entry.leftAt(now) <= 0) return@synchronized null
        manager.cancel(id, RingNotice.SIGNAL)
        entry.pausedAt(now)?.also { store.put(it); schedule(it) }
    }

    /** Lets a paused timer run on, and a sequence that waits begin its next step. */
    fun resume(id: String): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.kind == EntryKind.TIMER && it.pending } ?: return@synchronized null
        manager.cancel(id, RingNotice.SIGNAL)
        entry.resumedAt(System.currentTimeMillis())?.also { store.put(it); schedule(it) }
    }

    /** Goes on to the next step of a sequence, whether it runs, is paused or waits. After the last one it is over and gone. */
    fun skip(id: String): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.sequence != null && it.pending } ?: return@synchronized null
        manager.cancel(id, RingNotice.SIGNAL)
        val next = entry.skipped(System.currentTimeMillis())
        if (next == null) { cancel(entry); store.delete(id) } else { store.put(next); schedule(next) }
        next
    }

    /** Makes a running or paused timer longer (or, with a negative [millis], shorter; never below one second). */
    fun extend(id: String, millis: Long): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.kind == EntryKind.TIMER && it.pending } ?: return@synchronized null
        val now = System.currentTimeMillis()
        if (entry.sequence != null) {
            manager.cancel(id, RingNotice.SIGNAL)
            return@synchronized entry.extended(millis, now).also { store.put(it); schedule(it) }
        }
        val left = (entry.leftAt(now) + millis).coerceAtLeast(1000)
        val longer = (entry.durationMs + millis).coerceAtLeast(left)
        (if (entry.paused) entry.copy(remainingMs = left, durationMs = longer) else entry.copy(dueAt = now + left, durationMs = longer)).also { store.put(it); schedule(it) }
    }

    /** Starts a timer from the top with its whole length: a running one, a paused one, or one that has just rung. */
    fun restart(id: String): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.kind == EntryKind.TIMER && it.durationMs > 0 } ?: return@synchronized null
        clear(id)
        val now = System.currentTimeMillis()
        val again = if (entry.sequence != null) entry.fromTheTop(now) else entry.copy(dueAt = now + entry.durationMs, remainingMs = 0)
        again.copy(pending = true, createdAt = now).also { store.put(it); schedule(it) }
    }

    /** Timers that have ended and still ring. */
    fun ringing(): List<LocalEntry> = LocalStore(context).all(EntryKind.TIMER).filter { !it.pending }

    /**
     * Whether a finished timer sounds as an alarm: its notification rings, which ends by itself (one that is only shown stays), and the
     * user has not made it silent or given it another sound. Android plays the sound of one notification at a time, so several finished
     * timers are one sound.
     */
    internal fun soundsAsAlarm(): Boolean = manager.activeNotifications.any { it.notification.channelId == TIMER_RING && it.notification.timeoutAfter > 0 } &&
        manager.getNotificationChannel(TIMER_RING)?.let(::soundsAsAlarm) == true

    companion object {
        /** The channel as the system holds it (not as this code would create it) against what a timer needs. */
        internal fun ringProblemOf(channel: NotificationChannel): RingProblem? = when {
            channel.importance == NotificationManager.IMPORTANCE_NONE -> null // blocked: reported as "notifications off"
            // "Silent" in the settings of Android lowers the importance and keeps the sound; "none" as the sound removes it
            channel.importance < NotificationManager.IMPORTANCE_DEFAULT || channel.sound == null || channel.sound == Uri.EMPTY -> RingProblem.SILENT
            channel.audioAttributes?.usage != AudioAttributes.USAGE_ALARM -> RingProblem.NOT_ALARM
            channel.importance < NotificationManager.IMPORTANCE_HIGH -> RingProblem.LOW_IMPORTANCE
            else -> null
        }

        /** Whether what comes through [channel] is heard as an alarm; that it does not pop up ([RingProblem.LOW_IMPORTANCE]) makes no difference to the sound. */
        internal fun soundsAsAlarm(channel: NotificationChannel): Boolean =
            channel.importance != NotificationManager.IMPORTANCE_NONE && ringProblemOf(channel).let { it == null || it == RingProblem.LOW_IMPORTANCE }

        const val ACTION_DUE = "app.iris.REMINDER"
        const val ACTION_DONE = "app.iris.LOCAL_DONE"
        const val ACTION_STOP_UNREAD = "app.iris.LOCAL_STOP_UNREAD"
        const val ACTION_SNOOZE = "app.iris.LOCAL_SNOOZE"
        const val ACTION_PAUSE = "app.iris.TIMER_PAUSE"
        const val ACTION_RESUME = "app.iris.TIMER_RESUME"
        const val ACTION_ADD = "app.iris.TIMER_ADD"
        const val ACTION_SKIP = "app.iris.TIMER_SKIP"
        const val ACTION_RESTART = "app.iris.TIMER_RESTART"
        internal const val REMINDERS = "iris-reminders"
        internal const val TIMER_RING = "iris-timer-alarm"
        internal const val TIMER_RUNNING = "iris-timer-running"
        internal const val TIMER_STEP = "iris-timer-step"
        private const val NOTIFICATION = RingNotice.NOTIFICATION
        private const val RING_MILLIS = RingNotice.RING_MILLIS
        const val SNOOZE_MILLIS = 10 * 60_000L

        private val executor = Executors.newSingleThreadExecutor()
        private val tellCore = Executors.newSingleThreadExecutor()

        /**
         * Runs [work] with a scheduler, one after the other and off the caller's thread; [done] always follows. As long as the phone was
         * not unlocked since the restart, [locked] runs instead.
         */
        internal fun inBackground(context: Context, done: () -> Unit = {}, locked: LockedRings.() -> Unit = {}, work: ReminderScheduler.() -> Unit) = executor.execute {
            val iris = context.applicationContext
            try { if (FirstUnlock.done(iris)) ReminderScheduler(iris).work() else LockedRings(iris).locked() }
            catch (e: RuntimeException) { app.iris.log.IrisLog.w("Reminder", "delivery failed: ${e.javaClass.simpleName}") }
            finally { done() }
        }

        /** Plans everything open again, off the caller's thread. */
        fun replanSoon(context: Context) = inBackground(context) { replan() }
    }
}
