package app.iris.local

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.anisync.android.MainActivity
import com.anisync.android.R
import java.util.concurrent.Executors

/**
 * Plans and delivers Iris' own reminders and timers.
 *
 * A reminder arrives as a normal notification with "Done" and "In 10 minutes". A timer shows its countdown while it
 * runs and rings like an alarm (alarm volume, repeating) when it ends, until it is stopped or five minutes have passed.
 */
class ReminderScheduler(private val context: Context) {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val access = RingAccess(context)

    private fun ensureChannels() {
        manager.createNotificationChannel(NotificationChannel(REMINDERS, context.getString(R.string.local_reminders), NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(TIMER_RING, context.getString(R.string.local_channel_timer_ring), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 400, 500)
            setBypassDnd(false)
        })
        manager.createNotificationChannel(NotificationChannel(TIMER_RUNNING, context.getString(R.string.local_channel_timer_running), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        // The first version's timer channel made only a single notification sound.
        manager.deleteNotificationChannel("iris-timers")
    }

    /** Why the timer may not ring as an alarm, read back from the channel. A channel keeps the settings it was created with, so the code alone proves nothing. */
    enum class RingProblem { SILENT, NOT_ALARM, LOW_IMPORTANCE }

    fun ringProblem(): RingProblem? {
        ensureChannels()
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
        if (entry.paused || access.notificationsAllowed(entry.kind)) return schedule(entry)
        if (entry.kind != EntryKind.TIMER) schedule(entry)
        return false
    }

    fun schedule(entry: LocalEntry): Boolean {
        if (!entry.pending || entry.dueAt == null) return false
        // A paused timer has no alarm; its notification says where it stands.
        if (entry.paused) { alarms.cancel(operation(entry)); showRunning(entry); return true }
        val at = entry.dueAt.coerceAtLeast(System.currentTimeMillis() + 1000)
        val planned = try {
            when {
                !exactAllowed() -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation(entry))
                asClock(entry) -> alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, openIris()), operation(entry))
                else -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation(entry))
            }
            true
        } catch (_: SecurityException) {
            try { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation(entry)); true }
            catch (_: RuntimeException) { false }
        } catch (_: RuntimeException) { false }
        if (planned && entry.kind == EntryKind.TIMER) showRunning(entry)
        return planned
    }

    /**
     * Whether [entry] is planned like the alarm of a clock, which Android never puts off. Not the rule, because it then also counts as
     * the phone's next alarm and hides the user's own (AlarmActions), so not while Iris' battery use is restricted either: there the
     * user is told that it may be late. Needed for timers up to Android 11, which lets an app ring only once in nine minutes while the
     * phone sleeps.
     */
    private fun asClock(entry: LocalEntry) = Build.VERSION.SDK_INT < 31 && entry.kind == EntryKind.TIMER

    /** The countdown in the notification shade while a timer runs; silent, and gone when the timer ends or is stopped. */
    private fun showRunning(entry: LocalEntry) {
        if (!notificationsAllowed(EntryKind.TIMER)) return
        try {
            ensureChannels()
            if (!access.channelOpen(TIMER_RUNNING)) return
            // The remaining time is the main line; the label stays under it. Paused shows a fixed time, running a countdown the
            // system itself updates (no app wake-ups).
            fun timerView(layout: Int) = android.widget.RemoteViews(context.packageName, layout).apply {
                setTextViewText(R.id.timer_label, if (entry.paused) context.getString(R.string.local_timer_paused_label, entry.title) else entry.title)
                if (entry.paused) {
                    setViewVisibility(R.id.timer_time, android.view.View.GONE)
                    setViewVisibility(R.id.timer_paused_time, android.view.View.VISIBLE)
                    setTextViewText(R.id.timer_paused_time, LocalFormat.clock((entry.remainingMs + 999) / 1000))
                } else {
                    val left = ((entry.dueAt ?: 0) - System.currentTimeMillis()).coerceAtLeast(0)
                    setChronometerCountDown(R.id.timer_time, true)
                    setChronometer(R.id.timer_time, android.os.SystemClock.elapsedRealtime() + left, null, true)
                }
            }
            manager.notify(entry.id, NOTIFICATION, NotificationCompat.Builder(context, TIMER_RUNNING)
                .setSmallIcon(R.drawable.ic_local_reminder)
                // Title and text remain for the lock screen, wearables and accessibility; the custom view replaces them in the shade.
                .setContentTitle(entry.title)
                .setContentText(if (entry.paused) context.getString(R.string.local_timer_paused_at, LocalFormat.clock((entry.remainingMs + 999) / 1000)) else context.getString(R.string.local_timer_running))
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(timerView(R.layout.notification_timer_compact)).setCustomBigContentView(timerView(R.layout.notification_timer))
                .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setContentIntent(openIris())
                .apply {
                    if (entry.paused) addAction(0, context.getString(R.string.local_timer_resume), action(ACTION_RESUME, entry.id))
                    else {
                        setWhen(entry.dueAt ?: 0).setShowWhen(false)
                        addAction(0, context.getString(R.string.local_timer_pause), action(ACTION_PAUSE, entry.id))
                        addAction(0, context.getString(R.string.local_timer_add_minute), action(ACTION_ADD, entry.id))
                    }
                }
                .addAction(0, context.getString(R.string.local_timer_stop), action(ACTION_DONE, entry.id))
                .build())
        } catch (_: RuntimeException) { /* the timer itself is planned; only its countdown is not shown */ }
    }

    fun cancel(entry: LocalEntry) {
        alarms.cancel(operation(entry))
        manager.cancel(entry.id, NOTIFICATION)
    }

    fun replan() = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val now = System.currentTimeMillis()
        val shown = runCatching { manager.activeNotifications.mapNotNull { it.tag }.toSet() }.getOrDefault(emptySet())
        store.all().forEach { entry ->
            when {
                entry.pending && entry.dueAt != null -> schedule(entry)
                // A timer that has rung and is no longer on screen is over; a delivered reminder stays visible for a month.
                entry.kind == EntryKind.TIMER && !entry.pending && (entry.id !in shown || (entry.dueAt ?: 0) < now - RING_MILLIS) -> store.delete(entry.id)
                entry.kind == EntryKind.REMINDER && !entry.pending && (entry.dueAt ?: now) < now - 30L * 86_400_000 -> store.delete(entry.id)
            }
        }
    }

    fun deliver(id: String, dueAt: Long) {
        // Told to the core only after the store is free again: a sentence it works on holds the core and waits for the store. And on a
        // thread of its own, because such a sentence can take as long as the network does, and the next timer must not wait for it.
        if (show(id, dueAt) == EntryKind.REMINDER) tellCore.execute { app.iris.core.CoreBridge.rang(context, id) }
    }

    /** Shows what is due and plans what comes next. Returns what rang, null when nothing did. */
    private fun show(id: String, dueAt: Long): EntryKind? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.pending && !it.paused && it.dueAt == dueAt } ?: return null
        if (dueAt > System.currentTimeMillis() + 1000) { schedule(entry); return null }
        if (!notificationsAllowed(entry.kind)) {
            // A blocked reminder stays open: it is planned again once the user allows it. A timer is over; days later it helps nobody.
            if (entry.kind == EntryKind.TIMER) { manager.cancel(id, NOTIFICATION); store.delete(id) }
            return null
        }
        ensureChannels()
        val timer = entry.kind == EntryKind.TIMER
        val channelId = if (timer) TIMER_RING else REMINDERS
        if (!access.channelOpen(channelId)) return null
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_local_reminder)
            .setContentTitle(context.getString(if (timer) R.string.local_timer_finished else R.string.local_reminder))
            .setContentText(entry.title)
            .setContentIntent(openIris()).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (timer) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDeleteIntent(action(ACTION_DONE, entry.id))
        // Over the lock screen and every other app, like a clock's alarm: where Android allows full-screen intents. Otherwise the heads-up notification stays.
        if (timer) builder.setFullScreenIntent(ringScreen(entry.id), true)
        if (timer) builder.setTimeoutAfter(RING_MILLIS).addAction(0, context.getString(R.string.local_timer_stop), action(ACTION_DONE, entry.id))
            .apply { if (entry.durationMs > 0) addAction(0, context.getString(R.string.local_timer_restart), action(ACTION_RESTART, entry.id)) }
        else builder.setStyle(NotificationCompat.BigTextStyle().bigText(entry.title))
            .addAction(0, context.getString(R.string.local_done_action), action(ACTION_DONE, entry.id))
            .addAction(0, context.getString(R.string.local_snooze), action(ACTION_SNOOZE, entry.id))
        val notification = builder.build()
        // A timer keeps ringing until someone reacts, like a clock's.
        if (timer) notification.flags = notification.flags or Notification.FLAG_INSISTENT
        try { manager.notify(entry.id, NOTIFICATION, notification) } catch (_: SecurityException) { return null }
        val next = entry.nextAfter(System.currentTimeMillis())
        store.put(next ?: entry.copy(pending = false))
        if (next != null) schedule(next)
        entry.kind
    }

    /** "Done"/"Stop" on the notification, or the notification swiped away. A finished timer is removed; a reminder stays in the list as delivered. */
    fun done(id: String) = synchronized(LocalStore.lock) {
        manager.cancel(id, NOTIFICATION)
        val store = LocalStore(context)
        val entry = store.get(id) ?: return@synchronized
        if (entry.kind == EntryKind.TIMER) { alarms.cancel(operation(entry)); store.delete(id) }
    }

    /** "In 10 minutes": a new single reminder with the same words, so a repeating one keeps its rhythm. */
    fun snooze(id: String) = synchronized(LocalStore.lock) {
        manager.cancel(id, NOTIFICATION)
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.kind == EntryKind.REMINDER } ?: return@synchronized
        val again = LocalEntry(kind = EntryKind.REMINDER, title = entry.title, dueAt = System.currentTimeMillis() + SNOOZE_MILLIS)
        store.put(again)
        schedule(again)
    }

    // --- Timer controls: the same four steps for the voice, the card, the list and the notification. Each returns the timer as it now is, or null when it is gone. ---

    fun startTimer(seconds: Long, title: String): LocalEntry = synchronized(LocalStore.lock) {
        LocalEntry(kind = EntryKind.TIMER, title = title, dueAt = System.currentTimeMillis() + seconds * 1000, durationMs = seconds * 1000).also { LocalStore(context).put(it); schedule(it) }
    }

    fun pause(id: String): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.kind == EntryKind.TIMER && it.pending && !it.paused } ?: return@synchronized null
        val left = entry.leftAt(System.currentTimeMillis())
        if (left <= 0) return@synchronized null
        entry.copy(remainingMs = left).also { store.put(it); schedule(it) }
    }

    fun resume(id: String): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.paused } ?: return@synchronized null
        entry.copy(dueAt = System.currentTimeMillis() + entry.remainingMs, remainingMs = 0).also { store.put(it); schedule(it) }
    }

    /** Makes a running or paused timer longer (or, with a negative [millis], shorter; never below one second). */
    fun extend(id: String, millis: Long): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.kind == EntryKind.TIMER && it.pending } ?: return@synchronized null
        val now = System.currentTimeMillis()
        val left = (entry.leftAt(now) + millis).coerceAtLeast(1000)
        val longer = (entry.durationMs + millis).coerceAtLeast(left)
        (if (entry.paused) entry.copy(remainingMs = left, durationMs = longer) else entry.copy(dueAt = now + left, durationMs = longer)).also { store.put(it); schedule(it) }
    }

    /** Starts a timer from the top with its whole length: a running one, a paused one, or one that has just rung. */
    fun restart(id: String): LocalEntry? = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.kind == EntryKind.TIMER && it.durationMs > 0 } ?: return@synchronized null
        manager.cancel(id, NOTIFICATION)
        val now = System.currentTimeMillis()
        entry.copy(dueAt = now + entry.durationMs, remainingMs = 0, pending = true, createdAt = now).also { store.put(it); schedule(it) }
    }

    /** Timers that have ended and still ring. */
    fun ringing(): List<LocalEntry> = LocalStore(context).all(EntryKind.TIMER).filter { !it.pending }

    /**
     * Whether a finished timer sounds as an alarm: its notification rings, which ends by itself (one that is only shown stays), and the
     * user has not made it silent or given it another sound. Android plays the sound of one notification at a time, so several finished
     * timers are one sound.
     */
    internal fun soundsAsAlarm(): Boolean = manager.activeNotifications.any { it.notification.channelId == TIMER_RING && it.notification.timeoutAfter > 0 } &&
        manager.getNotificationChannel(TIMER_RING)?.let {
            it.importance >= NotificationManager.IMPORTANCE_DEFAULT && it.sound != null && it.audioAttributes?.usage == AudioAttributes.USAGE_ALARM
        } == true

    /** The full-screen ring page of a finished timer: Stop, +10 minutes, swipe. */
    private fun ringScreen(id: String): PendingIntent = PendingIntent.getActivity(context, id.hashCode(),
        Intent(context, TimerRingActivity::class.java).putExtra(TimerRingActivity.EXTRA_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun openIris(): PendingIntent = PendingIntent.getActivity(context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun action(name: String, id: String): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, ReminderReceiver::class.java).setAction(name).setData(Uri.parse("iris-local://$name/$id")).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun operation(entry: LocalEntry): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_DUE)
            .setData(Uri.parse("iris-local://reminder/${entry.id}"))
            .putExtra("id", entry.id).putExtra("dueAt", entry.dueAt ?: 0L),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    companion object {
        /** The channel as the system holds it (not as this code would create it) against what a timer needs. */
        internal fun ringProblemOf(channel: NotificationChannel): RingProblem? = when {
            channel.importance == NotificationManager.IMPORTANCE_NONE -> null // blocked: reported as "notifications off"
            channel.sound == null -> RingProblem.SILENT
            channel.audioAttributes?.usage != AudioAttributes.USAGE_ALARM -> RingProblem.NOT_ALARM
            channel.importance < NotificationManager.IMPORTANCE_HIGH -> RingProblem.LOW_IMPORTANCE
            else -> null
        }


        const val ACTION_DUE = "app.iris.REMINDER"
        const val ACTION_DONE = "app.iris.LOCAL_DONE"
        const val ACTION_SNOOZE = "app.iris.LOCAL_SNOOZE"
        const val ACTION_PAUSE = "app.iris.TIMER_PAUSE"
        const val ACTION_RESUME = "app.iris.TIMER_RESUME"
        const val ACTION_ADD = "app.iris.TIMER_ADD"
        const val ACTION_RESTART = "app.iris.TIMER_RESTART"
        internal const val REMINDERS = "iris-reminders"
        internal const val TIMER_RING = "iris-timer-alarm"
        private const val TIMER_RUNNING = "iris-timer-running"
        private const val NOTIFICATION = 1
        /** How long a finished timer rings by itself. */
        const val RING_MILLIS = 5 * 60_000L
        const val SNOOZE_MILLIS = 10 * 60_000L

        private val executor = Executors.newSingleThreadExecutor()
        private val tellCore = Executors.newSingleThreadExecutor()

        /** Runs [work] with a scheduler, one after the other and off the caller's thread; [done] always follows. */
        internal fun inBackground(context: Context, done: () -> Unit = {}, work: ReminderScheduler.() -> Unit) = executor.execute {
            try { ReminderScheduler(context.applicationContext).work() }
            catch (e: RuntimeException) { app.iris.log.IrisLog.w("Reminder", "delivery failed: ${e.javaClass.simpleName}") }
            finally { done() }
        }

        /** Plans everything open again, off the caller's thread. */
        fun replanSoon(context: Context) = inBackground(context) { replan() }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val id = intent.getStringExtra("id")
        val step: ReminderScheduler.() -> Unit = when {
            action in SYSTEM -> ({ replan() })
            id == null -> return
            else -> when (action) {
                ReminderScheduler.ACTION_DUE -> ({ deliver(id, intent.getLongExtra("dueAt", 0L)) })
                ReminderScheduler.ACTION_DONE -> ({ done(id) })
                ReminderScheduler.ACTION_SNOOZE -> ({ snooze(id) })
                ReminderScheduler.ACTION_PAUSE -> ({ pause(id) })
                ReminderScheduler.ACTION_RESUME -> ({ resume(id) })
                ReminderScheduler.ACTION_ADD -> ({ extend(id, 60_000) })
                ReminderScheduler.ACTION_RESTART -> ({ restart(id) })
                else -> return
            }
        }
        val pending = goAsync()
        ReminderScheduler.inBackground(context, done = { pending?.finish() }, work = step)
    }

    private companion object {
        /** After each of these, what is open has to be planned anew: the alarms are gone, or they can come on time (or at all) only now. */
        val SYSTEM = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED, NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED)
    }
}
