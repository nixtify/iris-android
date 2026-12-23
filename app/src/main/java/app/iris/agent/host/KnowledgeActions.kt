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
import org.stypox.dicio.iris.memory.Remembered
import org.stypox.dicio.iris.provider.CloudBrain

/** What Iris looks up or remembers: the research AI, lyrics, and the memory on this phone. */
internal class KnowledgeActions(private val context: Context) {
    val actions: Map<String, HostAction> = mapOf(
        "research.ask" to { research(it.required("question")) },
        "lyrics.show" to { lyrics(it.required("song")) },
        "memory.remember" to { a -> withMemory { remember(a.required("fact")) } },
        "memory.recall" to { a -> withMemory { recall(a.text("about")) } },
        "memory.forget" to { a -> withMemory { forget(a.required("fact")) } },
    )

    /** The title goes to an online service of its own: the first time the user is asked, and the question names the service. */
    fun lyricsAskFirst(): Boolean = !OnlineConsent.allowed(context, OnlineService.LYRICS)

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

    /** A fact never replaces, shortens or pushes out another one; what cannot be kept is an error the model can act on. */
    private fun remember(fact: String): JSONObject = when (MemoryStore.remember(context, fact)) {
        is Remembered.Kept -> success()
        Remembered.TooLong -> failure("too_long").put("max", MemoryDoc.MAX_BULLET)
        Remembered.Full -> failure("full")
        Remembered.Refused -> failure("failed")
    }

    private fun recall(about: String?): JSONObject =
        success().put("facts", JSONArray(MemoryStore.read(context).let { doc -> if (about == null) MemoryDoc.bullets(doc).map { it.substringAfter(": ") } else MemoryDoc.recall(doc, about) }))

    /** Forgetting cannot be undone, so only the entry the user said yes to goes. */
    private fun forget(fact: String): JSONObject {
        val entries = memoryTargets(MemoryDoc.bullets(MemoryStore.read(context)))
        return when (val aim = entries.aim(fact) { all -> all.filter { it.names.first().contains(fact, true) || FuzzyTitle.score(fact, it.names.first()) >= SIMILAR } }) {
            is Aim.Unknown -> failure("not_found")
            is Aim.Offer -> ambiguous(aim.choices)
            is Aim.Hit -> { MemoryStore.remove(context, aim.value); success().put("fact", aim.name) }
        }
    }

    private companion object { const val SIMILAR = .75 }
}
