package org.stypox.dicio.iris.memory

import app.iris.undo.Deleted
import app.iris.undo.withBack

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

    private val NAME_IN_FRONT = Regex("^([a-z][a-z0-9_]{0,39}):(.*)$")

    /** As the core stores a value: one line, single spaces, no control characters. */
    private fun oneLine(s: String) = s.map { if (it.isWhitespace()) ' ' else it }.filterNot(Char::isISOControl).joinToString("").split(' ').filter(String::isNotEmpty).joinToString(" ")

    /**
     * [doc] with what the user typed on the Memory screen: "name: Ada" is the entry `name` and corrects the one that is there,
     * anything else is a fact as in [remember]. A new entry in a full memory is refused like there; a correction needs no room.
     */
    fun add(doc: String, typed: String): Remembered {
        val (key, value) = NAME_IN_FRONT.find(oneLine(typed))?.destructured ?: return remember(doc, typed)
        return withEntry(bullets(doc).filterNot { it.substringBefore(':') == key }, key, value.trim())
    }

    private fun withEntry(others: List<String>, key: String, value: String): Remembered {
        if (value.codePointCount(0, value.length) > MAX_BULLET) return Remembered.TooLong
        if (others.size >= MAX_BULLETS) return Remembered.Full
        val after = render(others + "$key: $value")
        return if (bullets(after) == others + "$key: $value") Remembered.Kept(after) else Remembered.Refused
    }

    /**
     * [doc] with [fact] as a numbered entry of its own, whatever stands in it: "name: Ada" is then a fact with these words and does
     * not take the place of the entry `name`. For what Iris is told to remember; what the user types on the Memory screen goes
     * through [add], where a name in front corrects the entry of that name. Nothing is cut short or pushed out: what does not fit
     * is not kept, and the answer says so.
     */
    fun remember(doc: String, fact: String): Remembered {
        val f = oneLine(fact)
        val entries = bullets(doc)
        if (entries.say(f)) return Remembered.Kept(render(entries))
        val taken = entries.mapTo(mutableSetOf()) { it.substringBefore(':') }
        return withEntry(entries, freeNumber(taken), f)
    }

    /**
     * [doc] with what was [deleted] from it again, each entry with its name, its words and its place, and how many found none: their name
     * belongs to something else by now, or the memory is full. Nothing that came in since then is touched. A fact without a name of
     * its own ("fact_3") takes the next free number instead, and stays away when the same words were remembered again meanwhile.
     */
    fun putBack(doc: String, deleted: Deleted<String>): Pair<String, Int> {
        var entries = bullets(doc)
        val before = deleted.before.toMutableList()
        var lost = 0
        for (line in deleted.gone) {
            if (line in entries) continue
            val (key, value) = line.split(": ", limit = 2)
            if (NUMBERED.matches(key) && entries.say(value)) continue
            val taken = entries.mapTo(mutableSetOf()) { it.substringBefore(':') }
            val name = if (key in taken && NUMBERED.matches(key)) freeNumber(taken) else key
            val again = "$name: $value"
            before[before.indexOf(line)] = again
            val more = entries.withBack(again, before)
            if (name !in taken && more.size <= MAX_BULLETS && bullets(render(more)) == more) entries = more else lost++
        }
        return render(entries) to lost
    }

    /** Whether one of these entries has the words [value], under whatever name. */
    private fun List<String>.say(value: String) = any { it.substringAfter(": ").equals(value, ignoreCase = true) }

    private val NUMBERED = Regex("fact_\\d+")
    private fun freeNumber(taken: Set<String>) = generateSequence(1) { it + 1 }.map { "fact_$it" }.first { it !in taken }

    /** What is placed in a session's context; empty when there is nothing to say. */
    fun forPrompt(doc: String): String = uniffi.iris_ffi.memoryForPrompt(doc)

    /** The entries a question is about ("wie heiße ich?" finds name: ...), as values. */
    fun recall(doc: String, question: String): List<String> = org.json.JSONArray(uniffi.iris_ffi.memoryRecall(doc, question)).let { a ->
        List(a.length()) { a.getJSONObject(it).getString("value") }
    }
}

/** What became of an entry for the memory. */
sealed interface Remembered {
    /** It stands in [doc], now or already before. */
    data class Kept(val doc: String) : Remembered
    /** Longer than [MemoryDoc.MAX_BULLET] characters. */
    data object TooLong : Remembered
    /** There are [MemoryDoc.MAX_BULLETS] entries; the user decides which one goes. */
    data object Full : Remembered
    /** The core does not take it as an entry, for example a text without a letter or digit. */
    data object Refused : Remembered
}
