package app.iris.local

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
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
    fun ringSettings(): Intent = Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, TIMER_RING)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun channelOpen(id: String) = manager.getNotificationChannel(id)?.importance != NotificationManager.IMPORTANCE_NONE

    fun notificationsAllowed(kind: EntryKind? = null): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            (when (kind) { EntryKind.REMINDER -> listOf(REMINDERS); EntryKind.TIMER -> listOf(TIMER_RING); else -> listOf(REMINDERS, TIMER_RING) }).all(::channelOpen)

    fun exactAllowed(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    fun schedule(entry: LocalEntry): Boolean {
        if (!entry.pending || entry.dueAt == null) return false
        // A paused timer has no alarm; its notification says where it stands.
        if (entry.paused) { alarms.cancel(operation(entry)); showRunning(entry); return true }
        val at = entry.dueAt.coerceAtLeast(System.currentTimeMillis() + 1000)
        val planned = try {
            if (exactAllowed()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation(entry))
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation(entry))
            true
        } catch (_: SecurityException) {
            try { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation(entry)); true }
            catch (_: RuntimeException) { false }
        } catch (_: RuntimeException) { false }
        if (planned && entry.kind == EntryKind.TIMER) showRunning(entry)
        return planned
    }

    /** The countdown in the notification shade while a timer runs; silent, and gone when the timer ends or is stopped. */
    private fun showRunning(entry: LocalEntry) {
        if (!notificationsAllowed(EntryKind.TIMER)) return
        try {
            ensureChannels()
            if (!channelOpen(TIMER_RUNNING)) return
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

    fun deliver(id: String, dueAt: Long) = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.pending && !it.paused && it.dueAt == dueAt } ?: return@synchronized
        if (dueAt > System.currentTimeMillis() + 1000) { schedule(entry); return@synchronized }
        // Keep blocked reminders pending: returning to Iris after granting access replans them.
        if (!notificationsAllowed(entry.kind)) return@synchronized
        ensureChannels()
        val timer = entry.kind == EntryKind.TIMER
        val channelId = if (timer) TIMER_RING else REMINDERS
        if (!channelOpen(channelId)) return@synchronized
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
        try { manager.notify(entry.id, NOTIFICATION, notification) } catch (_: SecurityException) { return@synchronized }
        if (!timer) app.iris.core.CoreBridge.rang(context, entry.id)
        val next = entry.nextAfter(System.currentTimeMillis())
        store.put(next ?: entry.copy(pending = false))
        if (next != null) schedule(next)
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
        private const val REMINDERS = "iris-reminders"
        private const val TIMER_RING = "iris-timer-alarm"
        private const val TIMER_RUNNING = "iris-timer-running"
        private const val NOTIFICATION = 1
        /** How long a finished timer rings by itself. */
        const val RING_MILLIS = 5 * 60_000L
        const val SNOOZE_MILLIS = 10 * 60_000L
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val system = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
        val own = setOf(ReminderScheduler.ACTION_DUE, ReminderScheduler.ACTION_DONE, ReminderScheduler.ACTION_SNOOZE,
            ReminderScheduler.ACTION_PAUSE, ReminderScheduler.ACTION_RESUME, ReminderScheduler.ACTION_ADD, ReminderScheduler.ACTION_RESTART)
        val action = intent.action
        if (action !in system && action !in own) return
        val id = intent.getStringExtra("id")
        val pending = goAsync()
        executor.execute {
            try {
                val scheduler = ReminderScheduler(context.applicationContext)
                when {
                    action in system -> scheduler.replan()
                    id == null -> Unit
                    action == ReminderScheduler.ACTION_DUE -> scheduler.deliver(id, intent.getLongExtra("dueAt", 0L))
                    action == ReminderScheduler.ACTION_DONE -> scheduler.done(id)
                    action == ReminderScheduler.ACTION_SNOOZE -> scheduler.snooze(id)
                    action == ReminderScheduler.ACTION_PAUSE -> scheduler.pause(id)
                    action == ReminderScheduler.ACTION_RESUME -> scheduler.resume(id)
                    action == ReminderScheduler.ACTION_ADD -> scheduler.extend(id, 60_000)
                    action == ReminderScheduler.ACTION_RESTART -> scheduler.restart(id)
                }
            } catch (e: RuntimeException) {
                app.iris.log.IrisLog.w("Reminder", "delivery failed: ${e.javaClass.simpleName}")
            } finally { pending.finish() }
        }
    }
    companion object { private val executor = Executors.newSingleThreadExecutor() }
}
