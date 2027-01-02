package app.iris.history

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * The chat starts empty when the app starts, and again after a pause ([ChatPause]); what was said is a pull away then. Without a
 * history nothing is put away, and neither is what Iris is still at or the user has not seen yet ([stays]). [empty] takes the lines of now off the screen and names the question that is still open, if there is one.
 */
class ChatStart(private val earlier: EarlierChat, private val pause: ChatPause = ChatPause(), private val stays: () -> Boolean = { false }, private val empty: () -> String?) : DefaultLifecycleObserver {
    /** Another one for every start, also for that of the app. */
    var mark by mutableLongStateOf(SystemClock.elapsedRealtimeNanos())
        private set
    /** The question that waits in one row, so that the start is not covered by what lies back, until the user opens it. */
    var asStrip by mutableStateOf<String?>(null)
        private set

    private var app: Lifecycle? = null

    /** Called by the window whose chat it is. The app is in sight as long as one of its windows is, whichever that is. */
    fun watch(lifecycle: Lifecycle = ProcessLifecycleOwner.get().lifecycle) {
        earlier.look()
        if (app != null) return
        app = lifecycle
        lifecycle.addObserver(this)
    }

    fun unwatch() { app?.removeObserver(this); app = null }

    override fun onStop(owner: LifecycleOwner) = pause.hide()

    override fun onStart(owner: LifecycleOwner) {
        if (!pause.show() || !earlier.keeps || stays()) return
        asStrip = empty()
        earlier.clear()
        mark = maxOf(mark + 1, SystemClock.elapsedRealtimeNanos())
    }

    /** The user wants to see what the question is about: the talk it comes from is there with it. */
    fun openQuestion() {
        asStrip = null
        if (earlier.lines.isEmpty()) earlier.load()
    }
}
