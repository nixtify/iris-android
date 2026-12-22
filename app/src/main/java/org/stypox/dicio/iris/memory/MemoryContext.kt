package org.stypox.dicio.iris.memory

/** Lets what talks to the online AI read the memory without depending on Android. Set once by the app. */
object MemoryContext {
    @Volatile var provider: () -> String = { "" }
    fun current(): String = try { MemoryDoc.forPrompt(provider()) } catch (_: Exception) { "" }
}
