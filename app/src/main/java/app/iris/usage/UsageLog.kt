package app.iris.usage

import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.stypox.dicio.iris.provider.CloudProviderId

/** What an online AI was asked for. */
enum class Use { ASSISTANT, RESEARCH, TIDYING }

/** Whose sums they are. [model] is empty where the provider does not say which one answers (Lumo). */
data class Source(val use: Use, val provider: CloudProviderId, val model: String)

/**
 * Sums of some requests. [named] are dollars the provider named, [listed] dollars worked out from its price list. [noTokens] and [noCost]:
 * for how many of the [requests] a part of the numbers is missing, so that the sums are too low.
 */
data class Sums(
    val requests: Int = 0, val input: Long = 0, val output: Long = 0, val named: Double = 0.0, val listed: Double = 0.0, val noTokens: Int = 0, val noCost: Int = 0,
) {
    val tokens: Long get() = input + output
    /** Null: nobody named a price for any of it. */
    val cost: Double? get() = (named + listed).takeIf { it > 0 || noCost < requests }

    operator fun plus(more: Sums) = Sums(requests + more.requests, input + more.input, output + more.output, named + more.named, listed + more.listed, noTokens + more.noTokens, noCost + more.noCost)
}

/** The sums of some days, per [Source], the dearest in tokens first. */
data class Period(val lines: List<Pair<Source, Sums>> = emptyList()) {
    val total: Sums = lines.fold(Sums()) { all, (_, sums) -> all + sums }
}

/**
 * Sums per day and [Source] in [file], for [DAYS] days: no text, no single requests. A day is the phone's date when the answer came,
 * wherever the phone was then. A file that cannot be read counts as empty.
 */
internal class UsageLog(file: File) {
    private val file = AtomicFile(file)

    /** Adds [sums] to [day]. Where they are more of a request that was counted before, [Sums.requests] is 0; on a day that has none yet it counts there. */
    fun add(day: LocalDate, source: Source, sums: Sums) = synchronized(lock) {
        val days = kept(read(), day).toMutableMap()
        val before = days[day].orEmpty()
        val sum = (before[source] ?: Sums()) + sums
        val requests = sum.requests.coerceAtLeast(1)
        days[day] = before + (source to sum.copy(requests = requests, noTokens = sum.noTokens.coerceAtMost(requests), noCost = sum.noCost.coerceAtMost(requests)))
        write(days)
    }

    /** The last [days] days up to [today]. Tomorrow counts too: after a flight to the west the phone's date may be a day back. */
    fun period(today: LocalDate, days: Long): Period = synchronized(lock) {
        val sums = LinkedHashMap<Source, Sums>()
        val last = if (days > 1) today.plusDays(1) else today
        read().filterKeys { it > today.minusDays(days) && it <= last }.values.forEach { day -> day.forEach { (source, more) -> sums[source] = (sums[source] ?: Sums()) + more } }
        Period(sums.toList().sortedWith(compareBy<Pair<Source, Sums>> { it.first.use }.thenByDescending { it.second.tokens }))
    }

    /** Deletes the days that are over by [today], also when nothing is added any more. True when there are sums left, however old. */
    fun tidy(today: LocalDate): Boolean = synchronized(lock) {
        val days = read()
        val left = kept(days, today)
        if (left.size < days.size) try { if (left.isEmpty()) file.delete() else write(left) } catch (_: IOException) { } // the next visit tries again
        left.isNotEmpty()
    }

    private fun kept(days: Map<LocalDate, Map<Source, Sums>>, today: LocalDate) = days.filterKeys { it > today.minusDays(DAYS) }

    fun clear() = synchronized(lock) { file.delete() }

    private fun read(): Map<LocalDate, Map<Source, Sums>> = try {
        val days = JSONObject(String(file.readFully()))
        days.keys().asSequence().associate { day ->
            val rows = days.getJSONArray(day)
            LocalDate.parse(day) to List(rows.length()) { row(rows.getJSONObject(it)) }.filterNotNull().toMap()
        }
    } catch (_: IOException) { emptyMap() } catch (_: JSONException) { emptyMap() } catch (_: java.time.DateTimeException) { emptyMap() }

    private fun row(o: JSONObject): Pair<Source, Sums>? {
        val use = Use.entries.firstOrNull { it.name == o.optString("use") } ?: return null
        val provider = CloudProviderId.entries.firstOrNull { it.name == o.optString("provider") } ?: return null
        return Source(use, provider, o.optString("model")) to
            Sums(o.optInt("requests"), o.optLong("input"), o.optLong("output"), o.optDouble("named", 0.0), o.optDouble("listed", 0.0), o.optInt("no_tokens"), o.optInt("no_cost"))
    }

    private fun write(days: Map<LocalDate, Map<Source, Sums>>) {
        val json = JSONObject()
        days.toSortedMap().forEach { (day, rows) ->
            json.put(day.toString(), JSONArray(rows.map { (of, sums) ->
                JSONObject().put("use", of.use.name).put("provider", of.provider.name).put("model", of.model).put("requests", sums.requests).put("input", sums.input).put("output", sums.output)
                    .put("named", sums.named).put("listed", sums.listed).put("no_tokens", sums.noTokens).put("no_cost", sums.noCost)
            }))
        }
        val out = file.startWrite()
        try { out.write(json.toString().toByteArray()); file.finishWrite(out) } catch (e: IOException) { file.failWrite(out); throw e }
    }

    companion object {
        const val DAYS = 90L
        /** One for all: the chat, the window over other apps and the settings each open the same file. */
        private val lock = Any()
    }
}
