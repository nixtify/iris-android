package org.stypox.dicio.iris.nlu

/** A sentence as the readers see it: NFC, lower case, number words as digits (the core's `iris_nlu::normalize`). */
object Normalizer {
    fun normalize(input: String): String = uniffi.iris_ffi.nluNormalize(input)
}
