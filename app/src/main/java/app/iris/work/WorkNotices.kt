package app.iris.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import com.anisync.android.MainActivity
import com.anisync.android.R

/** What Iris says in the notifications about work the user is not watching: that she is at it, and what came of it. */
internal class WorkNotices(private val context: Context) {
    /** How work ended that nobody saw. */
    enum class End(@StringRes val title: Int) { DONE(R.string.work_done), ASKS(R.string.work_asks), FAILED(R.string.work_failed) }

    private val manager get() = context.getSystemService(NotificationManager::class.java)

    private fun ensureChannels() {
        manager.createNotificationChannel(NotificationChannel(RUNNING, context.getString(R.string.work_channel_running), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        manager.createNotificationChannel(NotificationChannel(OVER, context.getString(R.string.work_channel_over), NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** [word]: the step she is at ("Timetable"), where it has one. */
    fun running(word: String?): Notification {
        ensureChannels()
        return NotificationCompat.Builder(context, RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.step_working))
            .setContentText(word)
            .setProgress(0, 0, true)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openChat())
            .addAction(0, context.getString(R.string.work_stop), PendingIntent.getService(context, 0, Intent(context, WorkService::class.java).setAction(WorkService.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
    }

    fun showRunning(word: String?) = manager.notify(RUNNING_ID, running(word))

    /** [text]: the answer or the question. On a locked phone only the title is shown, unless the user wants to read everything there. */
    fun showOver(end: End, text: String) {
        ensureChannels()
        fun builder() = NotificationCompat.Builder(context, OVER).setSmallIcon(R.drawable.ic_notification).setContentTitle(context.getString(end.title))
        manager.notify(OVER_ID, builder()
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(builder().build())
            .setAutoCancel(true)
            .setContentIntent(openChat())
            .build())
    }

    fun dropOver() = manager.cancel(OVER_ID)

    private fun openChat(): PendingIntent = PendingIntent.getActivity(context, CHAT, MainActivity.openChat(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object {
        const val RUNNING = "iris-work-running"
        const val OVER = "iris-work-over"
        const val RUNNING_ID = 7_301
        const val OVER_ID = 7_302
        private const val CHAT = 7_303
    }
}
