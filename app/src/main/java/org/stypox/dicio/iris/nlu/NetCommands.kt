package org.stypox.dicio.iris.nlu

/** Speech-to-text noise off a sentence: fillers ("uh"), polite openers ("can you"), end punctuation (the core's `iris_nlu::slots::clean`). */
object NetCommands {
    fun clean(text: String): String = uniffi.iris_ffi.nluClean(text)
}
