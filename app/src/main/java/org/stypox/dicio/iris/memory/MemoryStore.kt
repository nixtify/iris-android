package org.stypox.dicio.iris.memory

import android.content.Context
import java.io.File

/** App-private Markdown file. Never leaves the device except inside the user's own prompts to the chosen online AI. */
object MemoryStore {
    private fun file(context: Context) = File(context.applicationContext.filesDir, "iris-memory.md")
    @Synchronized fun read(context: Context): String = try { file(context).takeIf { it.exists() }?.readText().orEmpty().take(40_000) } catch (_: Exception) { "" }
    @Synchronized fun write(context: Context, doc: String) {
        val clean = MemoryDoc.sanitize(doc); val f = file(context); val tmp = File(f.parentFile, f.name + ".tmp")
        if (clean.isEmpty()) { f.delete(); return }
        tmp.writeText(clean); if (!tmp.renameTo(f)) { f.writeText(clean); tmp.delete() }
    }
    fun add(context: Context, fact: String) = write(context, MemoryDoc.add(read(context), fact))
    fun clear(context: Context) { synchronized(this) { file(context).delete() } }
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("iris-memory", Context.MODE_PRIVATE)
    /** Off by default: the online AI may only rewrite the memory file after the user switched this on. */
    fun autoLearn(context: Context): Boolean = prefs(context).getBoolean("auto-learn", false)
    fun setAutoLearn(context: Context, value: Boolean) { prefs(context).edit().putBoolean("auto-learn", value).apply() }
    fun install(context: Context) { val app = context.applicationContext; MemoryContext.provider = { read(app) } }
}
