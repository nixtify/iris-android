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

    private fun channelOpen(id: String) = manager.getNotificationChannel(id)?.importance != NotificationManager.IMPORTANCE_NONE

    fun notificationsAllowed(kind: EntryKind? = null): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            (when (kind) { EntryKind.REMINDER -> listOf(REMINDERS); EntryKind.TIMER -> listOf(TIMER_RING); else -> listOf(REMINDERS, TIMER_RING) }).all(::channelOpen)

    fun exactAllowed(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    fun schedule(entry: LocalEntry): Boolean {
        if (!entry.pending || entry.dueAt == null) return false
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
            manager.notify(entry.id, NOTIFICATION, NotificationCompat.Builder(context, TIMER_RUNNING)
                .setSmallIcon(R.drawable.ic_local_reminder)
                .setContentTitle(entry.title)
                .setContentText(context.getString(R.string.local_timer_running))
                .setWhen(entry.dueAt ?: return).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setContentIntent(openIris())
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
        val entry = store.get(id)?.takeIf { it.pending && it.dueAt == dueAt } ?: return@synchronized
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
        if (timer) builder.setTimeoutAfter(RING_MILLIS).addAction(0, context.getString(R.string.local_timer_stop), action(ACTION_DONE, entry.id))
        else builder.setStyle(NotificationCompat.BigTextStyle().bigText(entry.title))
            .addAction(0, context.getString(R.string.local_done_action), action(ACTION_DONE, entry.id))
            .addAction(0, context.getString(R.string.local_snooze), action(ACTION_SNOOZE, entry.id))
        val notification = builder.build()
        // A timer keeps ringing until someone reacts, like a clock's.
        if (timer) notification.flags = notification.flags or Notification.FLAG_INSISTENT
        try { manager.notify(entry.id, NOTIFICATION, notification) } catch (_: SecurityException) { return@synchronized }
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

    /** Timers that have ended and still ring. */
    fun ringing(): List<LocalEntry> = LocalStore(context).all(EntryKind.TIMER).filter { !it.pending }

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
        const val ACTION_DUE = "app.iris.REMINDER"
        const val ACTION_DONE = "app.iris.LOCAL_DONE"
        const val ACTION_SNOOZE = "app.iris.LOCAL_SNOOZE"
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
        val own = setOf(ReminderScheduler.ACTION_DUE, ReminderScheduler.ACTION_DONE, ReminderScheduler.ACTION_SNOOZE)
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
                }
            } catch (e: RuntimeException) {
                app.iris.log.IrisLog.w("Reminder", "delivery failed: ${e.javaClass.simpleName}")
            } finally { pending.finish() }
        }
    }
    companion object { private val executor = Executors.newSingleThreadExecutor() }
}
