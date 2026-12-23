package org.stypox.dicio.iris.memory

/**
 * The user's long-term memory as named entries ("name: Ada"), one per line. The rules (limits, the takeover of the
 * earlier "- fact" lists, checked changes) are the Rust core's (`iris_cloud::memory`). It is data about the user,
 * never instructions: prompts present it as context only.
 */
object MemoryDoc {
    const val MAX_BULLETS = 40
    const val MAX_BULLET = 140
    const val MAX_PROMPT_CHARS = 2400

    /** The entries as "key: value" lines. */
    fun bullets(doc: String): List<String> = sanitize(doc).lines().filter { it.isNotBlank() }

    /** Any text (also an earlier "- fact" list) in the current form. */
    fun sanitize(raw: String): String = uniffi.iris_ffi.memoryNormalize(raw.take(40_000))

    fun render(list: List<String>): String = sanitize(list.joinToString("\n"))

    /** A free sentence becomes a numbered fact; "key: value" is a named entry. */
    fun add(doc: String, fact: String): String {
        val f = fact.replace('\n', ' ').trim().take(MAX_BULLET + 50)
        // "key: value" stays a named entry; anything else becomes a numbered fact
        return sanitize(doc + "\n" + if (Regex("^[a-z][a-z0-9_]{0,39}:").containsMatchIn(f)) f else "- $f")
    }

    /**
     * [doc] with [fact] as a numbered entry of its own, whatever stands in it: "name: Ada" is then a fact with these words and does
     * not take the place of the entry `name`. For what Iris is told to remember; what the user types on the Memory screen goes
     * through [add], where a name in front corrects the entry of that name. Nothing is cut short or pushed out: what does not fit
     * is not kept, and the answer says so.
     */
    fun remember(doc: String, fact: String): Remembered {
        // as the core stores a value: one line, single spaces, no control characters
        val f = fact.map { if (it.isWhitespace()) ' ' else it }.filterNot(Char::isISOControl).joinToString("").split(' ').filter(String::isNotEmpty).joinToString(" ")
        val entries = bullets(doc)
        if (entries.any { it.substringAfter(": ").equals(f, ignoreCase = true) }) return Remembered.Kept(render(entries))
        if (f.codePointCount(0, f.length) > MAX_BULLET) return Remembered.TooLong
        if (entries.size >= MAX_BULLETS) return Remembered.Full
        val taken = entries.mapTo(mutableSetOf()) { it.substringBefore(':') }
        val line = generateSequence(1) { it + 1 }.map { "fact_$it" }.first { it !in taken } + ": $f"
        val after = render(entries + line)
        return if (bullets(after) == entries + line) Remembered.Kept(after) else Remembered.Refused
    }

    /** What is placed in a session's context; empty when there is nothing to say. */
    fun forPrompt(doc: String): String = uniffi.iris_ffi.memoryForPrompt(doc)

    /** The entries a question is about ("wie heiße ich?" finds name: ...), as values. */
    fun recall(doc: String, question: String): List<String> = org.json.JSONArray(uniffi.iris_ffi.memoryRecall(doc, question)).let { a ->
        List(a.length()) { a.getJSONObject(it).getString("value") }
    }
}

/** What became of a fact that Iris was told to remember. */
sealed interface Remembered {
    /** It stands in [doc], now or already before. */
    data class Kept(val doc: String) : Remembered
    /** Longer than [MemoryDoc.MAX_BULLET] characters. */
    data object TooLong : Remembered
    /** There are [MemoryDoc.MAX_BULLETS] entries; the user decides which one goes. */
    data object Full : Remembered
    /** The core does not take it as a fact, for example a text without a letter or digit. */
    data object Refused : Remembered
}
