package org.stypox.dicio.iris.dialogue

/** Lazy expiry, no background timer. Unclear replies never silently consume a pending question. */
class DialogMemory<T>(private val now: () -> Long = { System.nanoTime() / 1_000_000 }, private val ttlMillis: Long = 300_000) {
    private var value: T? = null
    private var expires = 0L
    fun remember(pending: T) { value = pending; expires = now() + ttlMillis }
    fun current(): T? { if (value != null && now() >= expires) clear(); return value }
    fun clear() { value = null; expires = 0 }
}
