package org.stypox.dicio.iris.nlu

import java.time.Duration

/** "zehn Minuten", "1 Stunde 30 Minuten", at most a week (the core's `iris_nlu::duration`). */
object DurationExtractor {
    fun extract(text: String): Duration? = uniffi.iris_ffi.nluDuration(text)?.let(Duration::ofSeconds)
}
