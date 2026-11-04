package org.stypox.dicio.iris.speech

/** Actual engine callbacks drive Speaking; merely queued speech is Preparing. */
enum class SpeechPhase { IDLE, PREPARING, SPEAKING }

/** Main-thread session logic, independent of Android's asynchronous engine initialization. */
class SpeechSession(
    private val enqueue: (String, String) -> Boolean,
    private val failure: (String) -> Unit,
    private val phaseChanged: (SpeechPhase) -> Unit = {},
) {
    private var ready = false
    private var closed = false
    private var sequence = 0L
    private var lastFailed = false
    private val pending = ArrayDeque<Pair<String,String>>()
    private val active = mutableMapOf<String,String>()
    private val started = mutableSetOf<String>()
    private val completions = mutableListOf<() -> Unit>()
    @Volatile var phase: SpeechPhase = SpeechPhase.IDLE
        private set
    val busy: Boolean get() = pending.isNotEmpty() || active.isNotEmpty()

    fun speak(rawText: String) {
        val text = SpeechText.clean(rawText, english = java.util.Locale.getDefault().language == "en")
        if (closed || text.isBlank()) return
        lastFailed = false
        val item = "iris_${++sequence}" to text
        if (ready) send(item)
        else if (pending.size < 8) pending.addLast(item)
        else { lastFailed = true; completions.clear(); failure(text) }
        update()
    }
    fun onReady() {
        if (closed) return
        ready = true
        while (pending.isNotEmpty()) send(pending.removeFirst())
        update()
    }
    fun onStart(id: String) { if (!closed && id in active) { started.add(id); update() } }
    fun onDone(id: String) {
        if (closed || active.remove(id) == null) return
        started.remove(id)
        update()
        if (!busy) {
            val callbacks = completions.toList()
            completions.clear()
            callbacks.forEach { it() }
        }
    }
    fun onError(id: String) {
        if (closed) return
        val text = active.remove(id) ?: return
        lastFailed = true
        failure(text)
        started.remove(id)
        completions.clear() // Failed/cancelled audio must not automatically reopen the microphone.
        update()
    }
    fun onCancelled(id: String) {
        if (closed || active.remove(id) == null) return
        started.remove(id); completions.clear(); lastFailed = true; update()
    }
    fun whenFinished(callback: () -> Unit) {
        if (closed || lastFailed) return
        if (busy) completions.add(callback) else callback()
    }
    fun stop() {
        pending.clear(); active.clear(); started.clear(); completions.clear(); lastFailed = true; update()
    }
    fun close() { closed = true; ready = false; stop() }
    private fun send(item: Pair<String,String>) {
        active[item.first] = item.second
        if (!enqueue(item.second, item.first)) {
            active.remove(item.first)
            lastFailed = true
            completions.clear()
            failure(item.second)
        }
    }
    private fun update() {
        val next = when { started.isNotEmpty() -> SpeechPhase.SPEAKING; busy -> SpeechPhase.PREPARING; else -> SpeechPhase.IDLE }
        if (next != phase) { phase = next; phaseChanged(next) }
    }
}
