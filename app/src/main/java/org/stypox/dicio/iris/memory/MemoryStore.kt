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
    /** What the user typed on the Memory screen ([MemoryDoc.add]). */
    @Synchronized fun add(context: Context, typed: String): Remembered = keep(context, MemoryDoc.add(read(context), typed))
    /** What Iris was told to remember ([MemoryDoc.remember]). */
    @Synchronized fun remember(context: Context, fact: String): Remembered = keep(context, MemoryDoc.remember(read(context), fact))
    /** Only [Remembered.Kept] changes the file. */
    private fun keep(context: Context, result: Remembered) = result.also { if (it is Remembered.Kept) write(context, it.doc) }
    /** Removes one entry line ("key: value") as shown on the Memory screen. */
    @Synchronized fun remove(context: Context, line: String) = write(context, MemoryDoc.render(MemoryDoc.bullets(read(context)).filterNot { it == line }))
    /** "Gedächtnis nutzen": off keeps the entries but sends none. */
    fun useMemory(context: Context): Boolean = prefs(context).getBoolean("use-memory", true)
    fun setUseMemory(context: Context, value: Boolean) { prefs(context).edit().putBoolean("use-memory", value).apply() }
    fun clear(context: Context) { synchronized(this) { file(context).delete() }; changed() }
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("iris-memory", Context.MODE_PRIVATE)
    fun install(context: Context) {
        val app = context.applicationContext
        MemoryContext.provider = { if (useMemory(app)) read(app) else "" }
        changed = { org.stypox.dicio.iris.provider.CloudBrain.memoryChanged() }
    }
}
