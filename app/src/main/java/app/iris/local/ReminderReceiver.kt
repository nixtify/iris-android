package app.iris.local

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** What Android and the buttons of Iris' notifications report about timers and reminders, also before the phone is unlocked for the first time. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id")
        val dueAt = intent.getLongExtra("dueAt", 0L)
        val step: ReminderScheduler.() -> Unit
        // Only what can happen before the unlocking: the other buttons are on notifications that are shown after it.
        var locked: LockedRings.() -> Unit = {}
        when (val action = intent.action) {
            in SYSTEM -> { step = { replan() }; locked = { replan() } }
            else -> {
                if (id == null) return
                when (action) {
                    ReminderScheduler.ACTION_DUE -> { step = { deliver(id, dueAt) }; locked = { deliver(id, dueAt) } }
                    ReminderScheduler.ACTION_DONE -> step = { done(id) }
                    ReminderScheduler.ACTION_STOP_UNREAD -> { step = { stopUnread(id) }; locked = { stop(id) } }
                    ReminderScheduler.ACTION_SNOOZE -> step = { snooze(id) }
                    ReminderScheduler.ACTION_PAUSE -> step = { pause(id) }
                    ReminderScheduler.ACTION_RESUME -> step = { resume(id) }
                    ReminderScheduler.ACTION_SKIP -> step = { skip(id) }
                    ReminderScheduler.ACTION_ADD -> step = { extend(id, 60_000) }
                    ReminderScheduler.ACTION_RESTART -> step = { restart(id) }
                    else -> return
                }
            }
        }
        val pending = goAsync()
        ReminderScheduler.inBackground(context, done = { pending?.finish() }, locked = locked, work = step)
    }

    private companion object {
        /** After each of these, what is open has to be planned anew: the alarms are gone, or they can come on time (or at all) only now. */
        val SYSTEM = setOf(Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED, NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED)
    }
}
