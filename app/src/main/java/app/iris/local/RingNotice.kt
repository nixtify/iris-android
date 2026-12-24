package app.iris.local

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import app.iris.skills.ClockFormat
import com.anisync.android.R
import java.time.ZoneId

/** The notification of a timer that ended or a reminder that is due, with what the user can do about it. */
internal class RingNotice(private val context: Context, private val alarms: RingAlarms) {
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val access = RingAccess(context)

    /** [steps]: also the one for the steps of a sequence. It stands in the settings of Android only for those who have set a sequence. */
    fun ensureChannels(steps: Boolean = false) {
        manager.createNotificationChannel(NotificationChannel(ReminderScheduler.REMINDERS, context.getString(R.string.local_reminders), NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(ReminderScheduler.TIMER_RING, context.getString(R.string.local_channel_timer_ring), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 400, 500)
            setBypassDnd(false)
        })
        manager.createNotificationChannel(NotificationChannel(ReminderScheduler.TIMER_RUNNING, context.getString(R.string.local_channel_timer_running), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        // The first version's timer channel made only a single notification sound.
        manager.deleteNotificationChannel("iris-timers")
        if (steps) ensureStepChannel()
    }

    private fun ensureStepChannel() {
        manager.createNotificationChannel(NotificationChannel(ReminderScheduler.TIMER_STEP, context.getString(R.string.sequence_channel), NotificationManager.IMPORTANCE_HIGH).apply {
            // short, but as loud as an alarm: nobody looks at the phone between two exercises
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 150, 300)
            setBypassDnd(false)
        })
    }

    /** Rings [entry] for its time [dueAt]. False when Android does not let Iris show it. */
    fun ring(entry: LocalEntry, dueAt: Long): Boolean {
        val now = System.currentTimeMillis()
        val builder = builder(entry.id, entry.kind, dueAt, entry.title)
        if (entry.kind == EntryKind.REMINDER) reminderActions(builder, entry.id)
        else if (!longOver(dueAt, now)) {
            timerActions(builder, entry, RING_MILLIS)
            // Over the lock screen and every other app, like a clock's alarm: where Android allows full-screen intents. Otherwise the heads-up notification stays.
            builder.setFullScreenIntent(ringScreen(entry.id), true)
        }
        return post(entry.id, entry.kind, builder, insistent = entry.kind == EntryKind.TIMER && !longOver(dueAt, now))
    }

    /** One sound for the step of [entry] that has just begun, with its name. The countdown of the sequence stays below it. */
    fun signalStep(entry: LocalEntry): Boolean {
        val sequence = entry.sequence ?: return false
        val text = context.getString(R.string.sequence_at, entry.title, SequenceText.place(context, sequence))
        val builder = NotificationCompat.Builder(context, ReminderScheduler.TIMER_STEP)
            .setSmallIcon(R.drawable.ic_local_reminder).setContentTitle(SequenceText.step(context, sequence)).setContentText(text)
            .setContentIntent(alarms.openIris()).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setTimeoutAfter(minOf(STEP_MILLIS, entry.durationMs))
        return post(entry.id, EntryKind.TIMER, builder, insistent = false, slot = SIGNAL)
    }

    /**
     * Rings because a step of [entry] was over at [dueAt] and the next one waits for the user. After five minutes it is quiet, and the
     * sequence still waits: that says the notification of the running timer. Swiping it away ends only the sound.
     */
    fun ringWaiting(entry: LocalEntry, dueAt: Long): Boolean {
        val sequence = entry.sequence ?: return false
        val rings = !longOver(dueAt, System.currentTimeMillis())
        val next = sequence.next?.name.orEmpty()
        val text = if (next.isBlank()) SequenceText.name(context, entry) else context.getString(R.string.sequence_then, next)
        val builder = builder(entry.id, EntryKind.TIMER, dueAt, text)
            .setContentTitle(context.getString(R.string.sequence_step_over, SequenceText.step(context, sequence)))
            .setDeleteIntent(null)
            .addAction(0, context.getString(R.string.local_timer_resume), alarms.action(ReminderScheduler.ACTION_RESUME, entry.id))
            .addAction(0, context.getString(R.string.local_timer_stop), alarms.action(ReminderScheduler.ACTION_DONE, entry.id))
        if (rings) builder.setTimeoutAfter(RING_MILLIS).setFullScreenIntent(ringScreen(entry.id), true)
        return post(entry.id, EntryKind.TIMER, builder, insistent = rings, slot = SIGNAL)
    }

    /**
     * Rings before the phone was unlocked for the first time after a restart. The title is not known then, and what is on screen can be
     * read by everybody: the notification says only what kind it is. "Stop" works without unlocking.
     */
    fun ringLocked(id: String, kind: EntryKind, dueAt: Long): Boolean {
        val rings = kind == EntryKind.TIMER && !longOver(dueAt, System.currentTimeMillis())
        val builder = builder(id, kind, dueAt, title = null)
            .addAction(0, context.getString(R.string.local_timer_stop), alarms.action(ReminderScheduler.ACTION_STOP_UNREAD, id))
        if (rings) builder.setTimeoutAfter(RING_MILLIS)
        return post(id, kind, builder, insistent = rings)
    }

    /**
     * Adds the title to what rang before the unlocking, without a sound. [shownAt]: since when it is on screen, null when it is not there
     * any more. It is not marked as insistent again: such an update would end the sound of a timer that still rings, or start it anew.
     */
    fun addTitle(entry: LocalEntry, dueAt: Long, shownAt: Long?) {
        val builder = builder(entry.id, entry.kind, dueAt, entry.title).setOnlyAlertOnce(true).setSilent(shownAt == null)
        if (entry.kind == EntryKind.REMINDER) reminderActions(builder, entry.id)
        else if (shownAt != null && !longOver(dueAt, shownAt)) timerActions(builder, entry, (shownAt + RING_MILLIS - System.currentTimeMillis()).coerceAtLeast(1000))
        post(entry.id, entry.kind, builder, insistent = false)
    }

    private fun builder(id: String, kind: EntryKind, dueAt: Long, title: String?): NotificationCompat.Builder {
        val timer = kind == EntryKind.TIMER
        val text = title ?: context.getString(R.string.ring_locked)
        val late = System.currentTimeMillis() - dueAt > LATE_MILLIS
        return NotificationCompat.Builder(context, if (timer) ReminderScheduler.TIMER_RING else ReminderScheduler.REMINDERS)
            .setSmallIcon(R.drawable.ic_local_reminder)
            .setContentTitle(when {
                late -> context.getString(if (timer) R.string.ring_was_due_timer else R.string.ring_was_due_reminder, time(dueAt, locked = title == null))
                else -> context.getString(if (timer) R.string.local_timer_finished else R.string.local_reminder)
            })
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(alarms.openIris()).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (timer) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(if (title == null) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
            .setDeleteIntent(alarms.action(if (title == null) ReminderScheduler.ACTION_STOP_UNREAD else ReminderScheduler.ACTION_DONE, id))
    }

    private fun timerActions(builder: NotificationCompat.Builder, entry: LocalEntry, ringsFor: Long) {
        builder.setTimeoutAfter(ringsFor).addAction(0, context.getString(R.string.local_timer_stop), alarms.action(ReminderScheduler.ACTION_DONE, entry.id))
        if (entry.durationMs > 0) builder.addAction(0, context.getString(R.string.local_timer_restart), alarms.action(ReminderScheduler.ACTION_RESTART, entry.id))
    }

    private fun reminderActions(builder: NotificationCompat.Builder, id: String) {
        builder.addAction(0, context.getString(R.string.local_done_action), alarms.action(ReminderScheduler.ACTION_DONE, id))
            .addAction(0, context.getString(R.string.local_snooze), alarms.action(ReminderScheduler.ACTION_SNOOZE, id))
    }

    private fun post(id: String, kind: EntryKind, builder: NotificationCompat.Builder, insistent: Boolean, slot: Int = NOTIFICATION): Boolean {
        if (!access.notificationsAllowed(kind)) return false
        ensureChannels(steps = slot == SIGNAL)
        val notification = builder.build()
        // A timer keeps ringing until someone reacts, like a clock's.
        if (insistent) notification.flags = notification.flags or Notification.FLAG_INSISTENT
        return try { manager.notify(id, slot, notification); true } catch (_: SecurityException) { false }
    }

    private fun time(at: Long, locked: Boolean): String {
        val locale = context.resources.configuration.locales[0]
        // the user's own choice of 12 or 24 hours can only be read once the phone was unlocked
        val clock = if (locked) ClockFormat.ofPhone(context, locale) else ClockFormat.formatter(context, locale)
        return LocalFormat.whenLabel(at, ZoneId.systemDefault().id, locale, timeFormatter = clock)
    }

    /** The full-screen ring page of a finished timer: Stop, +10 minutes, swipe. */
    private fun ringScreen(id: String): PendingIntent = PendingIntent.getActivity(context, id.hashCode(),
        Intent(context, TimerRingActivity::class.java).putExtra(TimerRingActivity.EXTRA_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    companion object {
        const val NOTIFICATION = 1
        /** What a sequence signals on the way, beside its countdown. */
        const val SIGNAL = 2
        /** How long the name of the next step stands over everything else. */
        private const val STEP_MILLIS = 15_000L
        /** How long a finished timer rings by itself. */
        const val RING_MILLIS = 5 * 60_000L
        /** From then on a notification names the time it was meant for. */
        const val LATE_MILLIS = 60_000L
        /** A timer that ended longer ago than this is reported once and does not ring for minutes. */
        const val LONG_OVER_MILLIS = 10 * 60_000L

        /** Whether a timer that ended at [dueAt] and is shown at [shownAt] is only reported. */
        fun longOver(dueAt: Long, shownAt: Long) = shownAt - dueAt > LONG_OVER_MILLIS
    }
}
