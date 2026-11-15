package app.iris.brain

import android.content.Context
import app.iris.core.CoreBridge
import app.iris.log.IrisLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The network lives in the Rust core (`iris-brain` on ONNX Runtime). This keeps it in memory only while it is used: loaded on the first sentence
 * (or when the assistant opens), released after [IDLE_MS] without one. Nothing runs in the background; the only timer is the release.
 */
object BrainRuntime {
    private const val IDLE_MS = 3 * 60_000L
    private var release: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    /** Milliseconds the last load took, for the log. */
    @Volatile var lastLoadMs = 0L; private set
    @Volatile var lastError: String? = null; private set

    val loaded: Boolean get() = CoreBridge.brainLoaded()

    /** Understands one sentence in its conversation context, or null when the network could not be loaded. */
    suspend fun understand(context: Context, ctx: BrainContext, text: String): Understanding? = withContext(Dispatchers.Default) {
        val wasLoaded = CoreBridge.brainLoaded()
        val t0 = System.currentTimeMillis()
        val json = CoreBridge.understand(context, ctx.toJson(), text)
        if (!wasLoaded && json != null) noteLoad(System.currentTimeMillis() - t0)
        if (json == null) noteError(context)
        used()
        json?.let(Understanding::parse)
    }

    /** Loads the network ahead of the first sentence (the overlay does this when it opens). */
    fun warmUp(context: Context) {
        scope.launch {
            if (!CoreBridge.brainLoaded()) {
                val t0 = System.currentTimeMillis()
                if (CoreBridge.warmUp(context)) noteLoad(System.currentTimeMillis() - t0) else noteError(context)
            }
            used()
        }
    }

    /** The core used the network (its own classifier runs inside a turn): the idle time starts again. */
    fun used() {
        release?.cancel()
        release = scope.launch {
            delay(IDLE_MS)
            CoreBridge.releaseBrain()
            IrisLog.d("Brain", "released after idle")
        }
    }

    fun close() { release?.cancel(); CoreBridge.releaseBrain() }

    private fun noteLoad(ms: Long) { lastLoadMs = ms; lastError = null; IrisLog.d("Brain", "loaded in $ms ms") }

    private fun noteError(context: Context) {
        val e = CoreBridge.brainError(context)
        if (e != null && e != lastError) IrisLog.w("Brain", "network unavailable: ${e.take(120)}")
        lastError = e
    }
}
