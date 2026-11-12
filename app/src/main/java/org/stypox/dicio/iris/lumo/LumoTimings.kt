package org.stypox.dicio.iris.lumo

/**
 * Where the time of one cloud request went. Only durations in milliseconds: never conversation text,
 * never account data. -1 means "not measured in this request".
 *  - prepareMs: the one-time rules preparation of the chat (when it ran during this request)
 *  - waitForPreparationMs: how long the question waited for a preparation that was already running
 *  - sendMs: readiness of the page until the message was handed to the web client
 *  - answerMs: from handing over until the final answer was read
 */
data class LumoTimings(
    val prepareMs: Long = -1,
    val waitForPreparationMs: Long = -1,
    val sendMs: Long = -1,
    val answerMs: Long = -1,
) {
    val measured: Boolean get() = prepareMs >= 0 || waitForPreparationMs >= 0 || sendMs >= 0 || answerMs >= 0

    fun summary(): String = listOf("prepare" to prepareMs, "wait" to waitForPreparationMs, "send" to sendMs, "answer" to answerMs)
        .filter { it.second >= 0 }.joinToString(", ") { it.first + " " + it.second + " ms" }
}
