package org.stypox.dicio.iris.nlu

import android.content.Context
import android.os.SystemClock
import app.iris.log.IrisLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Holds the loaded intent model for the whole process and measures it: how long loading took and how long one guess takes, in the
 * log (numbers only). The model is loaded ahead of time when the overlay or the chat opens (only if the network-only beta is on),
 * so it is ready before the first sentence is spoken.
 */
object NluRuntime {
    @Volatile private var model: IntentClassifier? = null
    @Volatile private var loading = false
    @Volatile var loadMillis: Long = -1L; private set

    fun current(): IntentClassifier? = model

    /** Starts loading in the background at low priority; a no-op if loaded or loading. */
    fun preload(context: Context) {
        if (model != null || loading) return
        loading = true
        Thread({ load(context.applicationContext) }, "iris-nlu-load").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    @Synchronized private fun load(context: Context): IntentClassifier? {
        model?.let { return it }
        val t0 = SystemClock.elapsedRealtime()
        val m = runCatching { IntentClassifier.fromAsset(context) }.getOrNull()
        loadMillis = SystemClock.elapsedRealtime() - t0
        model = m; loading = false
        IrisLog.i("Nlu", "model ${if (m != null) "loaded" else "FAILED"} in $loadMillis ms")
        return m
    }

    /** The model, waiting for it (off the main thread) if it is not loaded yet. */
    suspend fun ready(context: Context): IntentClassifier? = model ?: withContext(Dispatchers.IO) { load(context.applicationContext) }

    /** The best [k] guesses, for follow-up and fallback decisions. */
    fun predictTop(m: IntentClassifier, text: String, k: Int): List<IntentClassifier.Prediction> =
        runCatching { m.predictTop(text, k) }.getOrDefault(emptyList())

    /** One guess with its duration in the log. */
    fun predict(m: IntentClassifier, text: String): IntentClassifier.Prediction? {
        val t0 = System.nanoTime()
        val g = runCatching { m.predict(text) }.getOrNull()
        IrisLog.d("Nlu", "predict took ${(System.nanoTime() - t0) / 1000} us")
        return g
    }
}
