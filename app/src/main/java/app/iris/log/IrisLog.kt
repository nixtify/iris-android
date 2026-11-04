package app.iris.log

import android.util.Log
import com.anisync.android.BuildConfig

/**
 * The single place Iris writes diagnostics. Everything goes to logcat under tags starting with
 * "Iris", so one filter (`adb logcat -s 'Iris*'` or the tag prefix `Iris`) shows the lot.
 *
 * Lines are only written when the build was made with full logs (debug and the "perf" build). A
 * normal release build writes nothing. Content that could identify the user (message text, tokens,
 * API keys, contacts) is never passed here; log sizes, timings and state names instead.
 */
object IrisLog {
    private val enabled: Boolean = BuildConfig.FULL_LOGS

    fun d(area: String, message: String) {
        if (enabled) Log.d("Iris.$area", message)
    }

    fun i(area: String, message: String) {
        if (enabled) Log.i("Iris.$area", message)
    }

    fun w(area: String, message: String, error: Throwable? = null) {
        if (enabled) Log.w("Iris.$area", message, error)
    }

    fun e(area: String, message: String, error: Throwable? = null) {
        // Errors are always worth keeping, in every build.
        Log.e("Iris.$area", message, error)
    }
}
