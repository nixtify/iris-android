package app.iris.assistant

import android.content.Context
import app.iris.local.LocalStore
import kotlinx.coroutines.CancellationException
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * Tidying reminders, tasks and lists with the online AI ([EntryOrganizer]): a clean title and the right list for
 * what a sentence just created, or a proposal for all open entries of a kind. Depending on the setting a proposal waits for
 * the user's yes ([Pending.Organize]).
 */
internal class OrganizeAnswers(
    private val context: Context,
    private val organizer: EntryOrganizer,
    private val conv: Conversation,
    private val log: TurnLog,
    private val ai: OnlineAi,
) {
    fun enabled(): Boolean = organizer.enabled()

    fun knownIds(): Set<String> = LocalStore(context).all().map { it.id }.toSet()

    /** A reminder, task or list item was just created: the AI may propose a clean title and the right list. */
    suspend fun organizeNew(reply: Reply, before: Set<String>, askedAt: Long, sentence: String, lang: String): Reply {
        // what this sentence created: new since the question, and created by it (not something that arrived meanwhile)
        val created = LocalStore(context).all().filter { it.id !in before && it.createdAt >= askedAt - 1_000 }
        if (created.isEmpty()) return reply
        val de = lang == "de"
        val changes = try { organizer.propose(sentence, lang, created) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        if (changes.isEmpty()) return reply
        log.netPlan = "organize ${changes.size}"
        return if (IrisCloudPreferences.aiOrganizeConfirm(context)) {
            if (conv.pending != null) return reply  // something else is being asked meanwhile: leave the entry as said
            conv.pending = Pending.Organize(changes)
            val ask = if (de) "Soll ich es als ${organizer.summary(changes, true)} speichern?" else "Shall I save it as ${organizer.summary(changes, false)}?"
            reply.copy(text = reply.text + " " + ask, spoken = (reply.spoken ?: reply.text) + " " + ask)
        } else {
            val done = organizer.apply(changes)
            if (done.isEmpty()) return reply
            val told = if (de) "Gespeichert als ${organizer.summary(done, true)}." else "Saved as ${organizer.summary(done, false)}."
            reply.copy(text = reply.text + " " + told, spoken = (reply.spoken ?: reply.text) + " " + told)
        }
    }

    /** What of the user's [sentence] is to be tidied up as a whole. Notes are not: they are the model's own tools' business. */
    fun asked(sentence: String): String? = uniffi.iris_ffi.organizeRequest(sentence)?.takeIf { it != "note" }

    /** "Ordne meine Erinnerungen": a proposal for all open entries of that kind, applied only after a yes. */
    suspend fun organizeAll(what: String, sentence: String, lang: String): Reply {
        val de = lang == "de"
        log.skill = "organize"; log.netPath = "online AI (organize $what)"
        val entries = organizer.entriesFor(what)
        if (entries.isEmpty()) return Reply(if (de) "Da gibt es gerade nichts zu ordnen." else "There is nothing to tidy up right now.")
        val changes = try { organizer.propose(sentence, lang, entries) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { log.route = "ai_failed"; return Reply(if (de) "${ai.providerName()} hat nicht geantwortet. Es bleibt alles, wie es ist." else "${ai.providerName()} did not answer. Everything stays as it is.", ok = false) }
        log.route = "ai"
        if (changes.isEmpty()) return Reply(if (de) "Ich habe nichts gefunden, das besser benannt oder einsortiert werden müsste." else "I found nothing that needs a better name or list.")
        if (conv.pending != null) return Reply(if (de) "Das ordne ich gleich, beantworte erst meine Frage." else "I will sort that in a moment; answer my question first.", ok = false)
        conv.pending = Pending.Organize(changes)
        return Reply(if (de) "Mein Vorschlag (${changes.size}): ${organizer.summary(changes, true)}. Soll ich das so übernehmen?" else "My proposal (${changes.size}): ${organizer.summary(changes, false)}. Shall I apply it?")
    }

    /** The user's yes to a proposal: applied to the entries that still exist. */
    fun confirmed(open: Pending.Organize, de: Boolean): Reply {
        val done = organizer.apply(open.changes)
        log.skill = "organize"
        return Reply(if (done.isEmpty()) (if (de) "Die Einträge gibt es nicht mehr, ich habe nichts geändert." else "Those entries are gone, I changed nothing.")
            else if (de) "Erledigt: ${organizer.summary(done, true)}." else "Done: ${organizer.summary(done, false)}.")
    }
}
