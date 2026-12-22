package app.iris.agent.host

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.log.IrisLog
import app.iris.skills.FuzzyTitle
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import com.anisync.android.R
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.provider.CloudBrain

/** What Iris looks up or remembers: the research AI, lyrics, and the memory on this phone. */
internal class KnowledgeActions(private val context: Context, private val offered: OfferedChoices) {
    val actions: Map<String, HostAction> = mapOf(
        "research.ask" to { research(it.required("question")) },
        "lyrics.show" to { lyrics(it.required("song")) },
        "memory.remember" to { a -> withMemory { MemoryStore.add(context, a.required("fact")); success() } },
        "memory.recall" to { a -> withMemory { recall(a.text("about")) } },
        "memory.forget" to { a -> withMemory { forget(a.required("fact")) } },
    )

    /** The title goes to an online service of its own: the first time the user is asked, and the question names the service. */
    fun lyricsAskFirst(): Boolean = !OnlineConsent.allowed(context, OnlineService.LYRICS)

    /** With "Remember without asking" off, nothing is noted about the user before they said yes to it. */
    fun rememberAsksFirst(): Boolean = !MemoryStore.autoLearn(context)

    /** The research AI gets the bare question, no memory and no conversation. */
    private suspend fun HostTurn.research(question: String): JSONObject {
        if (!CloudBrain.researchEnabled(context)) return failure("unavailable")
        status(R.string.agent_status_research)
        return try {
            success().put("answer", untilStopped { CloudBrain.research(context, question, lang) })
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) {
            IrisLog.w("Agent", "research failed: ${e.javaClass.simpleName}")
            failure("failed")
        }
    }

    private suspend fun HostTurn.lyrics(song: String): JSONObject {
        if (!OnlineConsent.allowed(context, OnlineService.LYRICS)) return failure("denied")
        status(R.string.agent_status_lyrics)
        val found = OnlineLookup.lyrics(context, song) ?: return success().put("found", false)
        show(ChatCard.Lyrics(found.title, found.artist, found.cover, found.text.take(8000)))
        return success().put("found", true).put("title", found.title).put("artist", found.artist)
    }

    private fun withMemory(use: () -> JSONObject): JSONObject = if (MemoryStore.useMemory(context)) use() else failure("unavailable")

    private fun values(): List<Pair<String, String>> = MemoryDoc.bullets(MemoryStore.read(context)).map { it to it.substringAfter(": ") }

    private fun recall(about: String?): JSONObject =
        success().put("facts", JSONArray(if (about == null) values().map { it.second } else MemoryDoc.recall(MemoryStore.read(context), about)))

    private fun forget(fact: String): JSONObject {
        val entries = values()
        val picked = offered.picked("memory", fact)
        val exact = entries.filter { (line, value) -> value.equals(picked ?: fact, true) || line.equals(fact, true) }
        val hits = exact.ifEmpty { entries.filter { (_, value) -> value.contains(fact, true) || FuzzyTitle.score(fact, value) >= SIMILAR } }
        if (hits.isEmpty()) return failure("not_found")
        if (hits.size > 1) return offered.ambiguous("memory", hits.map { it.second })
        MemoryStore.remove(context, hits.single().first)
        return success()
    }

    private companion object { const val SIMILAR = .75 }
}
