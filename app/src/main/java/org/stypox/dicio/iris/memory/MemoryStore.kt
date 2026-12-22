package org.stypox.dicio.iris.memory

import android.content.Context
import java.io.File

/** App-private Markdown file. Never leaves the device except inside the user's own prompts to the chosen online AI. */
object MemoryStore {
    private fun file(context: Context) = File(context.applicationContext.filesDir, "iris-memory.md")
    @Synchronized fun read(context: Context): String = try { file(context).takeIf { it.exists() }?.readText().orEmpty().take(40_000) } catch (_: Exception) { "" }
    /** Called after every change: an open session must not keep sending what was changed or deleted. */
    @Volatile var changed: () -> Unit = {}
    @Synchronized fun write(context: Context, doc: String) {
        try { writeFile(context, doc) } finally { changed() }
    }
    @Synchronized private fun writeFile(context: Context, doc: String) {
        val clean = MemoryDoc.sanitize(doc); val f = file(context); val tmp = File(f.parentFile, f.name + ".tmp")
        if (clean.isEmpty()) { f.delete(); return }
        tmp.writeText(clean); if (!tmp.renameTo(f)) { f.writeText(clean); tmp.delete() }
    }
    @Synchronized fun add(context: Context, fact: String) = write(context, MemoryDoc.add(read(context), fact))
    /** Removes one entry line ("key: value") as shown on the Memory screen. */
    @Synchronized fun remove(context: Context, line: String) = write(context, MemoryDoc.render(MemoryDoc.bullets(read(context)).filterNot { it == line }))
    /** Applies the changes a reply proposed; returns what changed (empty: nothing). */
    @Synchronized fun apply(context: Context, ops: String): List<String> {
        val (text, applied) = MemoryDoc.apply(read(context), ops)
        if (applied.isNotEmpty()) write(context, text)
        return applied
    }
    /** "Gedächtnis nutzen": off keeps the entries but sends none. */
    fun useMemory(context: Context): Boolean = prefs(context).getBoolean("use-memory", true)
    fun setUseMemory(context: Context, value: Boolean) { prefs(context).edit().putBoolean("use-memory", value).apply() }
    fun clear(context: Context) { synchronized(this) { file(context).delete() }; changed() }
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("iris-memory", Context.MODE_PRIVATE)
    /** The online AI may note something about the user without Iris asking first (visible on the Memory screen). On by default. */
    fun autoLearn(context: Context): Boolean = prefs(context).getBoolean("auto-learn", true)
    fun setAutoLearn(context: Context, value: Boolean) { prefs(context).edit().putBoolean("auto-learn", value).apply() }
    fun install(context: Context) {
        val app = context.applicationContext
        MemoryContext.provider = { if (useMemory(app)) read(app) else "" }
        MemoryContext.learn = { useMemory(app) && autoLearn(app) }
        changed = { org.stypox.dicio.iris.provider.CloudBrain.memoryChanged() }
    }
}
