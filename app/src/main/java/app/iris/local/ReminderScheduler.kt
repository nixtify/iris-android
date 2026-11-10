package app.iris.local

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.anisync.android.MainActivity
import com.anisync.android.R
import java.util.concurrent.Executors

class ReminderScheduler(private val context: Context) {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)
    fun notificationsAllowed(kind: EntryKind? = null): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            (when (kind) { EntryKind.REMINDER -> listOf("iris-reminders"); EntryKind.TIMER -> listOf("iris-timers"); else -> listOf("iris-reminders", "iris-timers") }).all { manager.getNotificationChannel(it)?.importance != NotificationManager.IMPORTANCE_NONE }
    }
    fun exactAllowed(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
    fun schedule(entry: LocalEntry): Boolean {
        if (!entry.pending || entry.dueAt == null) return false
        return try {
            val at = entry.dueAt.coerceAtLeast(System.currentTimeMillis() + 1000)
            if (exactAllowed()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation(entry))
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation(entry))
            true
        } catch (_: SecurityException) {
            try { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, entry.dueAt.coerceAtLeast(System.currentTimeMillis() + 1000), operation(entry)); true }
            catch (_: RuntimeException) { false }
        } catch (_: RuntimeException) { false }
    }
    fun cancel(entry: LocalEntry) {
        alarms.cancel(operation(entry))
        context.getSystemService(NotificationManager::class.java).cancel(entry.id, 1)
    }
    fun replan() = synchronized(LocalStore.lock) {
        LocalStore(context).all().filter { it.pending && it.dueAt != null }.forEach(::schedule)
    }
    fun deliver(id: String, dueAt: Long) = synchronized(LocalStore.lock) {
        val store = LocalStore(context)
        val entry = store.get(id)?.takeIf { it.pending && it.dueAt == dueAt } ?: return@synchronized
        if (dueAt > System.currentTimeMillis() + 1000) { schedule(entry); return@synchronized }
        // Keep blocked reminders pending: returning to Iris after granting access replans them.
        if (!notificationsAllowed(entry.kind)) return@synchronized
        val manager = context.getSystemService(NotificationManager::class.java)
        val timer = entry.kind == EntryKind.TIMER
        val channelId = if (timer) "iris-timers" else "iris-reminders"
        manager.createNotificationChannel(NotificationChannel(channelId, context.getString(if (timer) R.string.local_timers else R.string.local_reminders), NotificationManager.IMPORTANCE_HIGH))
        if (manager.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE) return@synchronized
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_local_reminder)
            .setContentTitle(context.getString(if (timer) R.string.local_timer_finished else R.string.local_reminder))
            .setContentText(entry.title).setStyle(NotificationCompat.BigTextStyle().bigText(entry.title))
            .setContentIntent(open).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (timer) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        try { manager.notify(entry.id, 1, notification) } catch (_: SecurityException) { return@synchronized }
        val next = entry.nextAfter(System.currentTimeMillis())
        store.put(next ?: entry.copy(pending = false))
        if (next != null) schedule(next)
    }
    private fun operation(entry: LocalEntry): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, ReminderReceiver::class.java).setAction("app.iris.REMINDER")
            .setData(Uri.parse("iris-local://reminder/${entry.id}"))
            .putExtra("id", entry.id).putExtra("dueAt", entry.dueAt ?: 0L),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val allowed = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
        val id = intent.getStringExtra("id")
        if (intent.action != "app.iris.REMINDER" && intent.action !in allowed) return
        val pending = goAsync()
        executor.execute {
            try {
                val scheduler = ReminderScheduler(context)
                if (intent.action == "app.iris.REMINDER" && id != null) scheduler.deliver(id, intent.getLongExtra("dueAt", 0L))
                else scheduler.replan()
            } catch (e: RuntimeException) {
                app.iris.log.IrisLog.w("Reminder", "delivery failed: ${e.javaClass.simpleName}")
            } finally { pending.finish() }
        }
    }
    companion object { private val executor = Executors.newSingleThreadExecutor() }
}
