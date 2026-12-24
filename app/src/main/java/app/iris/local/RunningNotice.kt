package app.iris.local

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.anisync.android.R

/**
 * The notification of a timer that has not ended: a countdown while it runs, a fixed time while it is paused, and for a sequence which
 * step it is at or that it waits for the user. Silent; what makes a sound is in [RingNotice].
 */
internal class RunningNotice(private val context: Context, private val alarms: RingAlarms) {
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    /** The remaining time is the main line, the label stays under it. The system itself updates a countdown (no app wake-ups). */
    fun show(entry: LocalEntry) {
        val standing = when {
            entry.paused -> LocalFormat.clock((entry.remainingMs + 999) / 1000)
            entry.waits -> context.getString(R.string.sequence_waits)
            else -> null
        }
        val name = SequenceText.name(context, entry)
        val label = if (entry.paused) context.getString(R.string.local_timer_paused_label, name) else name
        fun timerView(layout: Int) = RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.timer_label, label)
            if (standing != null) {
                setViewVisibility(R.id.timer_time, View.GONE)
                setViewVisibility(R.id.timer_paused_time, View.VISIBLE)
                setTextViewText(R.id.timer_paused_time, standing)
            } else {
                setChronometerCountDown(R.id.timer_time, true)
                setChronometer(R.id.timer_time, SystemClock.elapsedRealtime() + entry.leftAt(System.currentTimeMillis()), null, true)
            }
        }
        val builder = NotificationCompat.Builder(context, ReminderScheduler.TIMER_RUNNING)
            .setSmallIcon(R.drawable.ic_local_reminder)
            // Title and text remain for the lock screen, wearables and accessibility; the custom view replaces them in the shade.
            .setContentTitle(name)
            .setContentText(when {
                entry.paused -> context.getString(R.string.local_timer_paused_at, standing)
                else -> standing ?: context.getString(R.string.local_timer_running)
            })
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(timerView(R.layout.notification_timer_compact)).setCustomBigContentView(timerView(R.layout.notification_timer))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(alarms.openIris())
        actions(builder, entry)
        manager.notify(entry.id, RingNotice.NOTIFICATION, builder.build())
    }

    /** Three at most: Android shows no more. */
    private fun actions(builder: NotificationCompat.Builder, entry: LocalEntry) {
        fun button(label: Int, action: String) { builder.addAction(0, context.getString(label), alarms.action(action, entry.id)) }
        if (entry.paused || entry.waits) button(R.string.local_timer_resume, ReminderScheduler.ACTION_RESUME)
        else {
            builder.setWhen(entry.dueAt ?: 0).setShowWhen(false)
            button(R.string.local_timer_pause, ReminderScheduler.ACTION_PAUSE)
            if (entry.sequence?.isLast == false) button(R.string.sequence_next, ReminderScheduler.ACTION_SKIP)
            else button(R.string.local_timer_add_minute, ReminderScheduler.ACTION_ADD)
        }
        button(R.string.local_timer_stop, ReminderScheduler.ACTION_DONE)
    }
}
