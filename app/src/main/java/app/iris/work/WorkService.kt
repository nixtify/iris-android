package app.iris.work

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import app.iris.log.IrisLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Keeps Android from ending what Iris is at while the user is elsewhere, and says so in a notification. It does none of the work itself:
 * that goes on where it began, and the service is there as long as [current] is.
 *
 * It is started while the window is still there ([begin]), because later Android does not allow it.
 */
class WorkService : Service() {
    /** What Iris is at. [stop] is the button of the notification; [end]: nobody can wait for it any more. */
    internal class Work(val word: StateFlow<String?>, val stop: () -> Unit, val end: () -> Unit)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val notices by lazy { WorkNotices(this) }
    private var awake: PowerManager.WakeLock? = null
    private var following = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val work = current.value
        if (work == null) { stopSelf(); return START_NOT_STICKY }
        if (intent?.action == ACTION_STOP) { work.stop(); return START_NOT_STICKY }
        try {
            ServiceCompat.startForeground(this, WorkNotices.RUNNING_ID, notices.running(work.word.value), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        } catch (e: RuntimeException) {
            // not allowed any more, or the hours Android gives are used up
            IrisLog.w("Work", "no foreground service: ${e.javaClass.simpleName}")
            work.end(); stopSelf()
            return START_NOT_STICKY
        }
        if (!following) { following = true; stayAwake(); follow() }
        return START_NOT_STICKY
    }

    private fun follow() = scope.launch {
        current.collectLatest { work ->
            // what it is at when this begins is shown already
            if (work == null) stopSelf() else work.word.drop(1).collect(notices::showRunning)
        }
    }

    /** With the screen off the phone would sleep between two answers of the model. */
    private fun stayAwake() {
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "iris:work").apply { setReferenceCounted(false); acquire(AWAKE_MS) }
    }

    /** Android 15 and newer: the hours for such a service are used up. It has to be gone within seconds. */
    override fun onTimeout(startId: Int, fgsType: Int) { IrisLog.w("Work", "out of time"); current.value?.end?.invoke(); stopSelf() }

    /** The user swiped Iris away. */
    override fun onTaskRemoved(rootIntent: Intent?) { current.value?.end?.invoke(); stopSelf() }

    override fun onDestroy() {
        scope.cancel()
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        internal const val ACTION_STOP = "app.iris.WORK_STOP"
        private const val AWAKE_MS = 30 * 60_000L

        private val working = MutableStateFlow<Work?>(null)
        internal val current: StateFlow<Work?> = working

        /** Called while a window of Iris is still there. False when Android does not let the service start. */
        internal fun begin(context: Context, work: Work): Boolean {
            working.value = work
            // not startForegroundService: the work may be over before the service is there, and then Android would end the app
            val begun = runCatching { context.startService(Intent(context, WorkService::class.java)) != null }.getOrDefault(false)
            if (!begun) over(work)
            return begun
        }

        /** The [work] is done, or the user is back and sees it. */
        internal fun over(work: Work) { working.compareAndSet(work, null) }
    }
}
