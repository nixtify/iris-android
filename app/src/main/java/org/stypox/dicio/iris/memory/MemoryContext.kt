package org.stypox.dicio.iris.memory

/**
 * Lets the prompt builders read the memory without depending on Android. Set once by the app.
 * The memory goes to the online AI once per conversation session: Lumo keeps its own chat and gets it in the setup
 * message of a new chat; stateless APIs (OpenRouter, a custom server, Venice) get it as one pinned context message
 * at the start of the session's history ([org.stypox.dicio.iris.provider.CloudBrain]), not inside every request text.
 */
object MemoryContext {
    @Volatile var provider: () -> String = { "" }
    /** Whether the AI may propose memory entries in its replies. */
    @Volatile var learn: () -> Boolean = { false }
    /** Whether the prompt being built should carry the memory itself (true only for the setup of a stateful chat). */
    @Volatile var inPrompt: Boolean = true
    fun current(): String = try { MemoryDoc.forPrompt(provider()) } catch (_: Exception) { "" }
    fun learning(): Boolean = try { learn() } catch (_: Exception) { false }
}
