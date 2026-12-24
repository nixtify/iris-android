package app.iris.local

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.anisync.android.MainActivity

/**
 * The alarms of timers and reminders at Android, one per entry. Before and after the first unlocking they are the same ones: planning an
 * entry again replaces its alarm, so nothing rings twice.
 */
internal class RingAlarms(private val context: Context) {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)
    private val access = RingAccess(context)

    /**
     * Rings [id] at [dueAt], or at once when that has passed. [stepMs]: the length of the step when it is one of a sequence. False when
     * Android does not take the alarm.
     */
    fun set(id: String, kind: EntryKind, dueAt: Long, stepMs: Long? = null): Boolean {
        val at = dueAt.coerceAtLeast(System.currentTimeMillis() + 1000)
        val due = operation(id, dueAt)
        return try {
            when {
                !access.exactAllowed() -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, due)
                asClock(kind, stepMs) -> alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, openIris()), due)
                else -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, due)
            }
            true
        } catch (_: SecurityException) {
            try { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, due); true }
            catch (_: RuntimeException) { false }
        } catch (_: RuntimeException) { false }
    }

    fun cancel(id: String) = alarms.cancel(operation(id, 0L))

    /**
     * Whether an entry of [kind] is planned like the alarm of a clock, which Android never puts off. Not the rule, because it then also
     * counts as the phone's next alarm and hides the user's own (AlarmActions), so not while Iris' battery use is restricted either: there
     * the user is told that it may be late. Needed for timers up to Android 11, which lets an app ring only once in nine minutes while the
     * phone sleeps. Needed for the short steps of a sequence on every version: Android lets the other alarms of an app through about once
     * a minute at most, and while the phone sleeps far less often.
     */
    private fun asClock(kind: EntryKind, stepMs: Long?) = kind == EntryKind.TIMER && (Build.VERSION.SDK_INT < 31 || stepMs != null && stepMs < SHORT_STEP_MS)

    fun openIris(): PendingIntent = PendingIntent.getActivity(context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** A button of the notification of [id]; [name] is one of the actions of [ReminderScheduler]. */
    fun action(name: String, id: String): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, ReminderReceiver::class.java).setAction(name).setData(Uri.parse("iris-local://$name/$id")).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun operation(id: String, dueAt: Long): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, ReminderReceiver::class.java).setAction(ReminderScheduler.ACTION_DUE)
            .setData(Uri.parse("iris-local://reminder/$id"))
            .putExtra("id", id).putExtra("dueAt", dueAt),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private companion object { const val SHORT_STEP_MS = 60_000L }
}
