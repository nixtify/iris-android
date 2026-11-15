package app.iris.skills

/** Which language a sentence is in, by its words, when it differs from the phone's language (the core's `iris_nlu::language::detect`). */
object SpokenLanguage {
    fun detect(text: String, default: String): String = uniffi.iris_ffi.nluSpokenLanguage(text, default)
}

/**
 * Takes the politeness and the stumbling out of a spoken sentence before it is understood: "Please show me the um the
 * text ..." becomes "show me the the text ...". Also fixes the recogniser's most common slip, "whether" for "weather"
 * (the core's `iris_nlu::language::polite`).
 */
object Polite {
    fun clean(raw: String): String = uniffi.iris_ffi.nluPolite(raw)
}
