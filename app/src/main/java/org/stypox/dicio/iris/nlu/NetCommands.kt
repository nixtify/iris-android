package org.stypox.dicio.iris.nlu

/**
 * Beta "network only" mode: the small intent model decides WHAT was asked, and this file turns that decision into a sentence
 * the existing functions (weather, Untis, timers, ...) can run. The old keyword routing therefore no longer decides anything;
 * it only executes. Where a function needs details (a place, a time, a name), the original sentence is kept so the usual
 * extractors can still read them.
 */
object NetCommands {

    /** A sentence the existing functions understand for [label], or null when nothing can be run for it (label "none"). */
    private val fillers = Regex("(?iu)\\b(?:uh|uhm|äh|ähm|hmm)\\b,?\\s*")
    private val politeLead = Regex("(?iu)^(?:(?:hey|hi|hallo)\\s+iris,?\\s+)?(?:(?:can|could|would|will) you(?: please)?\\s+|please\\s+|bitte\\s+|kannst du(?: mir)?(?: bitte)?\\s+|könntest du(?: mir)?(?: bitte)?\\s+)+")
    /** Speech-to-text noise off the sentence: fillers ("uh"), polite openers ("can you"), end punctuation. */
    fun clean(text: String): String = text.trim().replace(fillers, "").trim().replace(politeLead, "").trim().trimEnd('?', '.', '!').trim()
}
