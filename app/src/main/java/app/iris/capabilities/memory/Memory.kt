package app.iris.capabilities.memory

import android.content.Context
import app.iris.capabilities.Aim
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.Prepared
import app.iris.capabilities.hit
import app.iris.capabilities.memoryTargets
import app.iris.skills.FuzzyTitle
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.memory.Remembered

/** What Iris remembers about the user, for the online AI only while the setting "Use memory" is on. */
internal abstract class Memory(protected val context: Context) : Capability {
    final override suspend fun prepare(args: HostArgs): Prepared = if (MemoryStore.useMemory(context)) look(args) else Prepared.Refused(OFF)
    final override suspend fun run(args: HostArgs): HostResult = if (MemoryStore.useMemory(context)) use(args) else OFF

    protected open fun look(args: HostArgs): Prepared = Prepared.Ready()
    protected abstract fun use(args: HostArgs): HostResult

    private companion object { val OFF = HostResult.Failed(HostResult.Code.UNAVAILABLE) }
}

/** A fact never replaces, shortens or pushes out another one; what cannot be kept is an error the model can act on. */
internal class MemoryRemember @Inject constructor(@ApplicationContext context: Context) : Memory(context) {
    override val action = "memory.remember"

    override fun use(args: HostArgs): HostResult = when (MemoryStore.remember(context, args.required("fact"))) {
        is Remembered.Kept -> HostResult.Ok()
        Remembered.TooLong -> HostResult.Failed(HostResult.Code.TOO_LONG, max = MemoryDoc.MAX_BULLET)
        Remembered.Full -> HostResult.Failed(HostResult.Code.FULL)
        Remembered.Refused -> HostResult.Failed(HostResult.Code.FAILED)
    }
}

/** Every fact, or those about something. */
internal class MemoryRecall @Inject constructor(@ApplicationContext context: Context) : Memory(context) {
    override val action = "memory.recall"
    override val endsWithTurn = true

    override fun use(args: HostArgs): HostResult {
        val doc = MemoryStore.read(context)
        val facts = args.text("about")?.let { MemoryDoc.recall(doc, it) } ?: MemoryDoc.bullets(doc).map { it.substringAfter(": ") }
        return HostResult.Ok(JSONObject().put("facts", JSONArray(facts)))
    }
}

/** Forgetting cannot be undone, so only the entry the user said yes to goes. The question has its own words; a similar one is offered. */
internal class MemoryForget @Inject constructor(@ApplicationContext context: Context) : Memory(context) {
    override val action = "memory.forget"

    override fun look(args: HostArgs): Prepared = Prepared.Ready(args = mapOf("fact" to entry(args, asking = true) { return Prepared.Refused(it) }.name))

    override fun use(args: HostArgs): HostResult {
        val (line, name) = entry(args, asking = false) { return it }
        MemoryStore.remove(context, line)
        return HostResult.Ok(JSONObject().put("fact", name))
    }

    private inline fun entry(args: HostArgs, asking: Boolean, refuse: (HostResult.Failed) -> Nothing): Aim.Hit<String> {
        val fact = args.required("fact")
        return memoryTargets(MemoryDoc.bullets(MemoryStore.read(context)))
            .aim(fact) { all -> all.filter { it.names.first().contains(fact, true) || FuzzyTitle.score(fact, it.names.first()) >= SIMILAR } }
            .hit(asking, refuse = refuse)
    }

    private companion object { const val SIMILAR = .75 }
}
