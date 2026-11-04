package org.stypox.dicio.iris.memory

/** Lets the prompt builders read the current memory text without depending on Android. Set once by the app. */
object MemoryContext {
    @Volatile var provider: () -> String = { "" }
    fun current(): String = try { MemoryDoc.forPrompt(provider()) } catch (_: Exception) { "" }
}
