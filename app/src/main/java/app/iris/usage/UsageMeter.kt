package app.iris.usage

import android.content.Context
import androidx.annotation.VisibleForTesting
import app.iris.log.IrisLog
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.stypox.dicio.iris.provider.CloudProviderId

/** The last request to the assistant's model, with what was asked again after the user's tick. [open]: the question it ended with. */
data class LastRequest(val source: Source, val spent: Spent, val sums: Sums, internal val open: String? = null)

/** What the settings show. [stored]: there are sums to delete, which may be older than the [month]. */
data class UsageOverview(val today: Period = Period(), val month: Period = Period(), val last: LastRequest? = null, val stored: Boolean = month.lines.isNotEmpty() || today.lines.isNotEmpty()) {
    val empty: Boolean get() = !stored && last == null
}

/**
 * Counts what the online AIs took: the core's turns and the requests the app sends without it. Counting runs beside the answers and never
 * holds one up. Only sums per day are written down ([UsageLog]); the last request is known until the app ends.
 */
object UsageMeter {
    private const val MONTH = 30L
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inOrder = Mutex()
    @Volatile private var last: LastRequest? = null
    private val _changes = MutableStateFlow(0)
    /** Another number whenever there is something new to read. */
    val changes: StateFlow<Int> = _changes

    private fun log(context: Context) = UsageLog(File(context.noBackupFilesDir, "iris-usage.json"))

    /** [answer]: a result of the core. [tick]: the question it goes on from, which belongs to a request that was counted when it was asked. */
    internal fun turn(context: Context, answer: JSONObject, tick: String?) {
        val spent = answer.optJSONObject("usage")?.let(Spent::ofTurn) ?: return
        val provider = when (answer.optJSONObject("provider")?.optString("kind")) {
            "venice" -> CloudProviderId.VENICE; "open_router" -> CloudProviderId.OPENROUTER; "custom" -> CloudProviderId.CUSTOM; else -> return
        }
        count(context, Source(Use.ASSISTANT, provider, answer.optString("model")), spent, tick, answer.optString("id").takeIf { answer.optString("kind") == "confirm" })
    }

    /** A request without the core's agent; [body] is the provider's whole answer, null when none came. */
    internal fun request(context: Context, use: Use, provider: CloudProviderId, model: String, body: String?) = count(context, Source(use, provider, model), Spent.ofAnswer(body))

    private fun count(context: Context, source: Source, spent: Spent, tick: String? = null, open: String? = null) {
        val day = LocalDate.now()
        work.launch {
            inOrder.withLock {
                try { add(context, day, source, spent, tick, open) } catch (e: Exception) { IrisLog.w("Usage", "not counted: ${e.javaClass.simpleName}") }
            }
        }
    }

    private suspend fun add(context: Context, day: LocalDate, source: Source, spent: Spent, tick: String?, open: String?) {
        val listed = if (spent.costUsd == null && spent.input != null) ModelPrices.current(context, source.provider, source.model)?.of(spent) else null
        val noTokens = spent.unknownRounds > 0
        val sums = Sums(1, spent.input ?: 0, spent.output ?: 0, spent.costUsd ?: 0.0, listed ?: 0.0, noTokens.toInt(), (noTokens || spent.costUsd == null && listed == null).toInt())
        val before = last?.takeIf { tick != null && it.open == tick && it.source == source }
        // what is missing in a request is said once, however often it went on
        log(context).add(day, source, if (tick == null) sums else sums.copy(requests = 0,
            noTokens = if (before?.sums?.noTokens == 1) 0 else sums.noTokens, noCost = if (before?.sums?.noCost == 1) 0 else sums.noCost))
        if (source.use == Use.ASSISTANT) last = if (before == null) LastRequest(source, spent, sums, open) else LastRequest(source, before.spent + spent,
            (before.sums + sums).copy(requests = 1, noTokens = maxOf(before.sums.noTokens, sums.noTokens), noCost = maxOf(before.sums.noCost, sums.noCost)), open)
        _changes.update { it + 1 }
    }

    private fun Boolean.toInt() = if (this) 1 else 0

    private operator fun Spent.plus(more: Spent): Spent {
        fun sum(a: Long?, b: Long?) = if (a == null) b else a + (b ?: 0)
        return Spent(rounds + more.rounds, sum(input, more.input), sum(output, more.output), if (cached == null || more.cached == null) null else cached + more.cached,
            if (costUsd == null || more.costUsd == null) null else costUsd + more.costUsd, unknownRounds + more.unknownRounds,
            Part.entries.associateWith { (parts[it] ?: 0) + (more.parts[it] ?: 0) }.filterValues { it > 0 })
    }

    /** Reads the file and deletes what is over in it, so not on the screen's thread. */
    fun overview(context: Context, today: LocalDate = LocalDate.now()): UsageOverview = log(context).let {
        val stored = it.tidy(today)
        UsageOverview(it.period(today, 1), it.period(today, MONTH), last, stored)
    }

    /** Deletes every sum, also of what is being counted at this moment. */
    suspend fun clear(context: Context) = inOrder.withLock { log(context).clear(); last = null; _changes.update { it + 1 } }

    /** Waits until everything so far is counted. */
    @VisibleForTesting internal suspend fun settled() = work.coroutineContext[Job]!!.children.toList().joinAll()
}
