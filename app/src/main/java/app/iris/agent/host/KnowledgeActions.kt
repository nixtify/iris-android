package app.iris.agent.host

import android.content.Context
import app.iris.capabilities.Aim
import app.iris.capabilities.Prepared
import app.iris.capabilities.memoryTargets
import app.iris.log.IrisLog
import app.iris.skills.FuzzyTitle
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.memory.Remembered
import org.stypox.dicio.iris.provider.CloudBrain

/** What Iris looks up or remembers: the research AI and the memory on this phone. */
internal class KnowledgeActions(private val context: Context) {
    val actions: Map<String, HostAction> = mapOf(
        "research.ask" to { research(it.required("question")) },
        "memory.remember" to { a -> withMemory { remember(a.required("fact")) } },
        "memory.recall" to { a -> withMemory { recall(a.text("about")) } },
        "memory.forget" to { forget(it.required("fact")) },
    )

    val preparations: Map<String, HostPreparation> = mapOf("memory.forget" to { prepareForget(it.required("fact")) })

    /** The research AI gets the bare question, no memory and no conversation. */
    private suspend fun HostTurn.research(question: String): JSONObject {
        if (!CloudBrain.researchEnabled(context)) return failure("unavailable")
        return try {
            success().put("answer", untilStopped { CloudBrain.research(context, question, lang) })
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) {
            IrisLog.w("Agent", "research failed: ${e.javaClass.simpleName}")
            failure("failed")
        }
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

    /** The one entry [fact] stands for, for the question before it is forgotten ([asking]) or for that itself; [refuse] gets the reason when there is none, or several. */
    private inline fun entry(fact: String, asking: Boolean, refuse: (JSONObject) -> Nothing): Aim.Hit<String> {
        if (!MemoryStore.useMemory(context)) refuse(failure("unavailable"))
        val entries = memoryTargets(MemoryDoc.bullets(MemoryStore.read(context)))
        val aim = entries.aim(fact) { all -> all.filter { it.names.first().contains(fact, true) || FuzzyTitle.score(fact, it.names.first()) >= SIMILAR } }
        return when (val one = aim.onlyOne(asking)) {
            is Aim.Unknown -> refuse(failure("not_found"))
            is Aim.Offer -> refuse(ambiguous(one.choices))
            is Aim.Hit -> one
        }
    }

    private fun prepareForget(fact: String): Prepared = Prepared.Ready(args = mapOf("fact" to entry(fact, asking = true) { return Prepared.Refused(it) }.name))

    /** Forgetting cannot be undone, so only the entry the user said yes to goes. */
    private fun forget(fact: String): JSONObject {
        val (line, name) = entry(fact, asking = false) { return it }
        MemoryStore.remove(context, line)
        return success().put("fact", name)
    }

    private companion object { const val SIMILAR = .75 }
}
