package app.iris.ui.library

import androidx.compose.runtime.saveable.Saver

/**
 * A text of any length in the saved state of a page. Android ends an app whose saved state is too large (1 MB for all of it), so only
 * a short text goes along and comes back even after Android has ended Iris. A long one waits in memory under [slot], which is enough
 * for turning the phone.
 */
internal class LongText(private val slot: String) {
    val saver: Saver<String, String> = Saver(save = { write(it) }, restore = { read(it) })

    fun write(text: String): String {
        if (text.length <= SHORT) { held.remove(slot); return "=$text" }
        held[slot] = text
        return "#${mark(text)}"
    }

    /** Null when the long text is not in memory any more, or is another one by now. */
    fun read(saved: String): String? = if (saved.startsWith("=")) saved.substring(1) else held[slot]?.takeIf { "#${mark(it)}" == saved }

    private fun mark(text: String) = "${text.length}:${text.hashCode()}"

    companion object {
        /** In UTF-16 characters of two bytes. */
        const val SHORT = 50_000
        private val held = java.util.concurrent.ConcurrentHashMap<String, String>()
    }
}
