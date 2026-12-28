package app.iris.assistant

import android.content.Context
import app.iris.agent.AiConsent
import app.iris.agent.HiddenNames
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.ReminderScheduler
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * The online AI tidies up reminders: a clean title ("ich muss noch um 16:30 mit dem Hund raus" becomes "Mit dem Hund rausgehen"). The prompt
 * and the checking are the Rust core's (`iris_cloud::organize`): the AI can only propose a title; dates, times, repetitions and deletions stay
 * untouched. Nothing is lost when the AI fails: the entry already exists as it was said. Notes and lists are the model's own tools' business.
 */
class EntryOrganizer(private val context: Context) {
    private val store = LocalStore(context)

    /** One proposed change, with the entry as it is now. */
    data class Change(val before: LocalEntry, val title: String)

    /** Not while names are replaced: this asks the model without the core, so it would read them. "Ordne meine Erinnerungen" then goes to the core's agent. */
    fun enabled(): Boolean = AiConsent.given(context) && IrisCloudPreferences.aiOrganize(context) && !HiddenNames.active(context)

    /** Open reminders to tidy up together ("Ordne meine Erinnerungen"), at most 60. */
    fun entries(): List<LocalEntry> = store.all(EntryKind.REMINDER).filter { it.pending }.take(60)

    /** The AI's checked proposal for these entries; empty when it has none or cannot be reached. */
    suspend fun propose(sentence: String, language: String, entries: List<LocalEntry>): List<Change> {
        val relevant = entries.filter { it.kind == EntryKind.REMINDER }
        if (relevant.isEmpty()) return emptyList()
        val drafts = JSONArray(relevant.map { JSONObject().put("id", it.id).put("kind", "reminder").put("title", it.title) }).toString()
        val prompt = JSONObject(uniffi.iris_ffi.organizePrompt(language, sentence, drafts, emptyList(), "", false))
        // Lumo answers through its web page and thinks first (measured: about 18 s); the APIs answer within a few seconds.
        val limit = if (IrisCloudPreferences.provider(context) == org.stypox.dicio.iris.provider.CloudProviderId.LUMO) 40_000L else 12_000L
        val answer = kotlinx.coroutines.withTimeoutOrNull(limit) { CloudBrain.completeText(context, prompt.getString("system"), prompt.getString("user")) } ?: return emptyList()
        val changes = JSONArray(uniffi.iris_ffi.organizeApply(answer, sentence, drafts, emptyList(), false))
        return List(changes.length()) { i -> changes.getJSONObject(i) }.mapNotNull { c ->
            relevant.firstOrNull { it.id == c.getString("id") }?.let { Change(it, c.getString("title")) }
        }
    }

    /** Takes the changes over; reminders keep their alert, now with the new title. Returns the changes actually applied. */
    fun apply(changes: List<Change>): List<Change> = synchronized(EntryOrganizer::class) {
        val done = ArrayList<Change>()
        for (c in changes) {
            val now = store.get(c.before.id) ?: continue  // deleted meanwhile: nothing to change
            val updated = now.copy(title = c.title)
            store.put(updated)
            // only a reminder still to come is planned again (with its new title); one that already rang must not ring twice
            if (updated.pending && (updated.dueAt ?: 0L) > System.currentTimeMillis()) ReminderScheduler(context).schedule(updated)
            done += c
        }
        done
    }

    fun summary(changes: List<Change>, de: Boolean): String {
        val shown = changes.take(5).joinToString("; ") { if (de) "„${it.title}“" else "“${it.title}”" }
        val more = changes.size - 5
        return shown + if (more > 0) (if (de) " und $more weitere" else " and $more more") else ""
    }
}
