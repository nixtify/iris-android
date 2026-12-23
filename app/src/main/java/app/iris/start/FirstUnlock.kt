package app.iris.start

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import androidx.core.content.ContextCompat

/**
 * After a restart Android keeps an app's ordinary storage closed until the phone is unlocked for the first time. Iris is started before
 * that only for her timers and reminders; settings, memory, core and network have to wait.
 */
object FirstUnlock {
    fun done(context: Context): Boolean = context.getSystemService(UserManager::class.java).isUserUnlocked

    /** Runs [work] once, on the main thread: at once when the phone was already unlocked, otherwise as soon as it is. */
    fun then(context: Context, work: () -> Unit) {
        if (done(context)) return work()
        val receiver = object : BroadcastReceiver() {
            private var ran = false
            override fun onReceive(received: Context, intent: Intent) {
                if (ran) return
                ran = true
                context.unregisterReceiver(this)
                work()
            }
        }
        val unlocked = Intent(Intent.ACTION_USER_UNLOCKED)
        ContextCompat.registerReceiver(context, receiver, IntentFilter(unlocked.action), ContextCompat.RECEIVER_NOT_EXPORTED)
        // It may have happened between the question and the registration.
        if (done(context)) receiver.onReceive(context, unlocked)
    }
}
