package org.stypox.dicio.iris.ui

/** Counts real page types. Original STT platform-dependent pages remain authoritative. */
data class SetupProgress(val sttPages: Int, val ttsPages: Int) {
    init { require(sttPages > 0 && ttsPages > 0) }
    val total: Int get() = sttPages + ttsPages + 4 // welcome, alarm permission, weather, review
    fun position(stage: Int, localPage: Int = 1): Int = when (stage) {
        0 -> 1
        1 -> 1 + localPage.coerceIn(1, sttPages)
        2 -> 1 + sttPages + localPage.coerceIn(1, ttsPages)
        3 -> 2 + sttPages + ttsPages
        4 -> 3 + sttPages + ttsPages
        else -> total
    }
    fun remaining(stage: Int, localPage: Int = 1) = total - position(stage, localPage)
}
