package app.iris.brain

import android.content.Context
import app.iris.log.IrisLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps the network in memory only while it is used: loaded on the first sentence (under a second), released after [IDLE_MS] without one.
 * Nothing runs in the background; the only timer is the release.
 */
object BrainRuntime {
    private const val IDLE_MS = 3 * 60_000L
    private val lock = Mutex()
    private var model: BrainModel? = null
    private var release: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    /** Seconds the last load took, for the log. */
    @Volatile var lastLoadMs = 0L; private set
    @Volatile var lastError: String? = null; private set

    val loaded: Boolean get() = model != null

    /** Understands one sentence in its conversation context, or null when the network could not be loaded. */
    suspend fun understand(context: Context, ctx: BrainContext, text: String): Understanding? = withContext(Dispatchers.Default) {
        lock.withLock {
            val m = model ?: load(context) ?: return@withLock null
            val u = try { m.understand(ctx, text) } catch (e: Throwable) { lastError = e.javaClass.simpleName; IrisLog.w("Brain", "inference failed: ${e.javaClass.simpleName}"); null }
            scheduleRelease()
            u
        }
    }

    /** Loads the network ahead of the first sentence (the overlay does this when it opens). */
    fun warmUp(context: Context) { scope.launch { lock.withLock { if (model == null) load(context); scheduleRelease() } } }

    fun close() { scope.launch { lock.withLock { release?.cancel(); model?.close(); model = null } } }

    private fun load(context: Context): BrainModel? {
        val t0 = System.currentTimeMillis()
        return try {
            BrainModel.fromAssets(context).also { model = it; lastLoadMs = System.currentTimeMillis() - t0; lastError = null; IrisLog.d("Brain", "loaded in ${lastLoadMs} ms") }
        } catch (e: Throwable) {
            lastError = e.javaClass.simpleName; IrisLog.w("Brain", "load failed: ${e.javaClass.simpleName}: ${e.message?.take(80)}"); null
        }
    }

    private fun scheduleRelease() {
        release?.cancel()
        release = scope.launch {
            delay(IDLE_MS)
            lock.withLock { model?.close(); model = null; IrisLog.d("Brain", "released after idle") }
        }
    }
}
