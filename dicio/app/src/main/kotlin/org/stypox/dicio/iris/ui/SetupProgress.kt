package org.stypox.dicio.iris.ui

/** Counts only Iris microphone/model/voice pages, welcome and review. */
data class SetupProgress(val sttPages: Int, val ttsPages: Int) {
    init { require(sttPages > 0 && ttsPages > 0) }
    val total: Int get() = sttPages + ttsPages + 2 // welcome and review
    fun position(stage: Int, localPage: Int = 1): Int = when (stage) {
        0 -> 1
        1 -> 1 + localPage.coerceIn(1, sttPages)
        2 -> 1 + sttPages + localPage.coerceIn(1, ttsPages)
        else -> total
    }
    fun remaining(stage: Int, localPage: Int = 1) = total - position(stage, localPage)
}
