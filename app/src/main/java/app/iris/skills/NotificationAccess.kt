package app.iris.skills

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Lets Iris read the notifications that are on screen right now, only if the user switched on Notification access for
 * Iris in Android's settings. Android binds this service only then; Iris does not keep anything, store anything or read
 * in the background: it looks at the list when you ask and forgets it again.
 */
class IrisNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() { instance = this }
    override fun onListenerDisconnected() { if (instance === this) instance = null }

    companion object {
        @Volatile private var instance: IrisNotificationListener? = null

        /** Null when access is not granted (or the service is not connected yet). */
        fun current(): List<StatusBarNotification>? =
            try { instance?.activeNotifications?.toList() } catch (_: Exception) { null }
    }
}
