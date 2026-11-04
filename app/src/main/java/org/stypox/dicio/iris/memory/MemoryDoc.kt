package org.stypox.dicio.iris.memory

import org.stypox.dicio.iris.nlu.nluRegex

/**
 * The user's long-term memory as a small Markdown list ("- likes ..."). Pure text logic.
 * It is data about the user, never instructions: the prompt marks it "context only" and the size is capped.
 */
object MemoryDoc {
    const val MAX_BULLETS = 30
    const val MAX_BULLET = 140
    const val MAX_PROMPT_CHARS = 2400

    fun bullets(doc: String): List<String> = doc.lineSequence().map { it.trim() }
        .filter { it.startsWith("- ") || it.startsWith("* ") }
        .map { clean(it.substring(2)) }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.toList()

    private fun clean(text: String): String = text.filterNot { it.isISOControl() }.replace(nluRegex("\\s+"), " ").trim().take(MAX_BULLET)

    /** Accepts any text (also an AI answer with prose or code fences) and keeps only valid, bounded bullets. */
    fun sanitize(raw: String): String = render(bullets(raw.take(20_000)).take(MAX_BULLETS))

    fun render(list: List<String>): String = if (list.isEmpty()) "" else list.joinToString("\n") { "- $it" } + "\n"

    fun add(doc: String, fact: String): String {
        val f = clean(fact); if (f.isEmpty()) return sanitize(doc)
        val existing = bullets(doc).filterNot { it.equals(f, ignoreCase = true) }
        return render((existing + f).takeLast(MAX_BULLETS))
    }

    /** What is placed in a prompt; empty when there is nothing to say. */
    fun forPrompt(doc: String): String = render(bullets(doc).take(MAX_BULLETS)).take(MAX_PROMPT_CHARS).trimEnd()
}

sealed interface MemoryCommand {
    data class Remember(val fact: String) : MemoryCommand
    data object Recall : MemoryCommand
}

object MemoryCommands {
    private val remember = nluRegex("(?i)^(?:merk(?:e)? dir|merke dir|vergiss nicht|denk daran|speichere? (?:dir|dass)|remember|keep in mind|note that)[,:]?\\s+(?:dass\\s+|das\\s+|that\\s+)?(.{3,300})$")
    private val recall = nluRegex("(?i)^(?:was weißt du (?:alles )?über mich|was hast du dir (?:über mich )?gemerkt|was hast du dir gemerkt|what do you (?:know|remember) about me|what have you remembered|what do you remember)\\??$")
    fun parse(input: String): MemoryCommand? {
        val t = input.trim().trimEnd('.', '!', '?').trim()
        if (t.length > 320) return null
        if (recall.matches(input.trim().trimEnd('.', '!'))) return MemoryCommand.Recall
        remember.matchEntire(t)?.let { return MemoryCommand.Remember(it.groupValues[1].trim()) }
        return null
    }
}
