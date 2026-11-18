package app.iris.assistant

import android.content.Context
import app.iris.skills.ContactsService
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.weather.WeatherStore

/**
 * What the online AI is sent to plan an order, and nothing more. There is no setting that adds to it: the planner gets the tools of
 * the request, the clock and **the current sentence**, never stored entries, contacts, calendar, notifications, memory or earlier turns,
 * and never what a step returned (the results of reading actions stay on the phone).
 *
 * Inside the sentence, what the phone knows to be private is replaced by a neutral word before it leaves (names of contacts, saved
 * places, the values in the memory, phone numbers, e-mail addresses, account numbers) and put back into the checked actions after
 * the core validated them, so the order still works. The AI never learns who "Kontakt1" is.
 */
class PlannerPrivacy(private val context: Context) {
    companion object {
        /** Tests give the names of contacts here instead of a contacts provider. */
        @androidx.annotation.VisibleForTesting
        var contactNamesForTests: (() -> List<String>)? = null
    }

    /** [text] as it may be sent, and the words that must be put back. */
    class Masked(val text: String, private val back: Map<String, String>) {
        fun restore(s: String): String = back.entries.fold(s) { acc, (token, original) -> Regex("\\b" + Regex.escape(token) + "\\b").replace(acc) { original } }
        /** Every text value of the checked actions gets its words back (the core's own values are never touched). */
        fun restore(actions: JSONArray): JSONArray {
            fun walk(v: Any?): Any? = when (v) {
                is String -> restore(v)
                is JSONObject -> JSONObject().also { o -> v.keys().forEach { k -> o.put(k, walk(v.get(k))) } }
                is JSONArray -> JSONArray().also { a -> for (i in 0 until v.length()) a.put(walk(v.get(i))) }
                else -> v
            }
            return walk(actions) as JSONArray
        }
        val replaced: Int get() = back.size
    }

    fun mask(text: String): Masked {
        var out = text
        val back = linkedMapOf<String, String>()
        fun swap(kind: String, regex: Regex, keep: (String) -> Boolean = { false }) {
            var n = back.keys.count { it.startsWith(kind) }
            out = regex.replace(out) { m -> val original = m.value; if (keep(original)) return@replace original; val token = back.entries.firstOrNull { it.value == original && it.key.startsWith(kind) }?.key ?: run { n++; "$kind$n".also { back[it] = original } }; token }
        }
        // identifiers first, so that a number inside a name or a place is not cut up
        swap("Konto", Regex("\\b[A-Z]{2}\\d{2}(?: ?[A-Z0-9]{4}){2,7}(?: ?[A-Z0-9]{1,4})?\\b"))
        swap("Mail", Regex("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+"))
        swap("Nummer", Regex("(?<![\\d:.,])\\+?\\d[\\d ()/-]{6,}\\d(?![\\d:])")) { Regex("^\\d{1,4}[-/]\\d{1,2}[-/]\\d{1,4}$").matches(it) }
        for ((kind, names) in listOf("Kontakt" to contactNames(), "Ort" to placeNames(), "Angabe" to memoryValues())) {
            names.sortedByDescending { it.length }.forEach { name ->
                swap(kind, Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(name) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE))
            }
        }
        return Masked(out, back)
    }

    /** Full names and the single words of names ("Anna Müller" and "Anna"), without short words. */
    private fun contactNames(): List<String> = try {
        (contactNamesForTests?.invoke() ?: ContactsService(context).names()).flatMap { n -> listOf(n) + n.split(' ', '-').filter { it.length >= 3 } }.distinct()
    } catch (_: Exception) { emptyList() }

    private fun placeNames(): List<String> = try {
        if (WeatherStore.enabled(context)) WeatherStore.places(context).map { it.name }.filter { it.length >= 3 } else emptyList()
    } catch (_: Exception) { emptyList() }

    private fun memoryValues(): List<String> = try {
        MemoryDoc.bullets(MemoryStore.read(context)).mapNotNull { line -> line.substringAfter(": ", "").trim().takeIf { it.length >= 3 } }
    } catch (_: Exception) { emptyList() }
}
