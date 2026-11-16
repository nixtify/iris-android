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

    /** What is placed in a session's context; empty when there is nothing to say. */
    fun forPrompt(doc: String): String = uniffi.iris_ffi.memoryForPrompt(doc)

    /** The entries a question is about ("wie heiße ich?" finds name: ...), as values. */
    fun recall(doc: String, question: String): List<String> = org.json.JSONArray(uniffi.iris_ffi.memoryRecall(doc, question)).let { a ->
        List(a.length()) { a.getJSONObject(it).getString("value") }
    }

    /** Applies the changes a reply proposed ("set name: Ada; forget job"). Returns the new text and what changed. */
    fun apply(doc: String, ops: String): Pair<String, List<String>> = org.json.JSONObject(uniffi.iris_ffi.memoryApply(doc, ops)).let { o ->
        val a = o.getJSONArray("applied")
        o.getString("text") to List(a.length()) { i -> a.getJSONObject(i).let { (if (it.getString("op") == "forget") "−" else "") + it.getString("value") } }
    }
}
