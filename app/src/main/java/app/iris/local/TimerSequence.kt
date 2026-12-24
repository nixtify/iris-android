package app.iris.local

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One step of a [TimerSequence]. [name] is empty when the user gave it none. With [wait] the sequence holds when this step is over. */
data class SequenceStep(val name: String, val durationMs: Long, val wait: Boolean = false)

/**
 * Several timers one after the other as one entry ("ten minutes pasta, then five minutes rest", or eight rounds of twenty seconds on
 * and ten off). [LocalEntry.dueAt], [LocalEntry.durationMs] and [LocalEntry.remainingMs] are those of the step that runs. [at] counts
 * the steps from 0 over all rounds.
 *
 * The app moves a sequence on when it rings, without loading the core. The core has the same rules, and both are tested against the
 * same cases (`core/specs/timer_sequence.json`).
 */
data class TimerSequence(val steps: List<SequenceStep>, val rounds: Int = 1, val at: Int = 0) {
    /** Steps over all rounds. */
    val played: Int get() = steps.size * rounds
    val step: SequenceStep get() = steps[at % steps.size]
    /** The step that runs within its round, and the round, both from 1. */
    val stepNumber: Int get() = at % steps.size + 1
    val round: Int get() = at / steps.size + 1
    val isLast: Boolean get() = at + 1 >= played
    /** What comes after the step that runs, null after the last one. */
    val next: SequenceStep? get() = if (isLast) null else steps[(at + 1) % steps.size]
    /** The step at [position], counted from 0 over all rounds. */
    fun stepAt(position: Int): SequenceStep = steps[position % steps.size]
    /** The positions after the step that runs. */
    val ahead: IntRange get() = at + 1 until played
    /** The length of all steps of all rounds, without the time it waits. */
    val lengthMs: Long get() = steps.sumOf { it.durationMs } * rounds

    /** The limits of the core. What is outside them is no sequence, wherever it comes from. */
    private val valid: Boolean get() = steps.size in 2..MAX_STEPS && rounds in 1..MAX_ROUNDS && played <= MAX_PLAYED &&
        at in 0 until played && steps.all { it.durationMs in MIN_STEP_MS..MAX_LENGTH_MS } && lengthMs <= MAX_LENGTH_MS

    fun json(): JSONObject = JSONObject().put("rounds", rounds).put("at", at)
        .put("steps", JSONArray(steps.map { JSONObject().put("name", it.name).put("duration_ms", it.durationMs).put("wait", it.wait) }))

    companion object {
        const val MAX_STEPS = 20
        const val MAX_ROUNDS = 20
        const val MAX_PLAYED = 100
        const val MIN_STEP_MS = 10_000L
        const val MAX_LENGTH_MS = 24 * 3_600_000L

        /** The stored form, or null when it is no sequence: the entry is then a plain timer of the step that ran. */
        fun of(json: JSONObject): TimerSequence? = try {
            val steps = json.getJSONArray("steps")
            TimerSequence(
                List(steps.length()) { i -> steps.getJSONObject(i).run { SequenceStep(optString("name"), getLong("duration_ms"), optBoolean("wait")) } },
                json.getInt("rounds"), json.getInt("at"),
            ).takeIf { it.valid }
        } catch (_: JSONException) { null }

        fun of(text: String): TimerSequence? = try { of(JSONObject(text)) } catch (_: JSONException) { null }
    }
}

/** What a sequence came to when its time ran. */
enum class Moved {
    /** The step still runs, or the sequence is paused or waits already. */
    NOT,
    /** Another step runs. */
    STEP,
    /** The step is over, and the sequence waits for the user. */
    WAITS,
    /** The last step is over. The entry is left at that step, its `dueAt` is when it ended. */
    ENDED,
}

/** [entry] as it stands now, what happened on the way, and [since] when: the time the step that runs began, or the last one ended. */
data class Progress(val entry: LocalEntry, val moved: Moved, val since: Long)

/**
 * Where a sequence stands at [now]. A step begins when the one before was to end, however late this is asked, so nothing drifts. A step
 * that waits is never passed. An entry without a sequence stays as it is.
 */
fun LocalEntry.caughtUp(now: Long): Progress {
    var entry = this
    var moved = Moved.NOT
    var since = now
    while (true) {
        val sequence = entry.sequence ?: break
        val due = entry.dueAt?.takeIf { entry.remainingMs == 0L && it <= now } ?: break
        since = due
        if (sequence.isLast) return Progress(entry, Moved.ENDED, due)
        if (sequence.step.wait) return Progress(entry.copy(dueAt = null), Moved.WAITS, due)
        entry = entry.playing(sequence.at + 1, due)
        moved = Moved.STEP
    }
    return Progress(entry, moved, since)
}

/** The step at position [at] begins at [start]. */
private fun LocalEntry.playing(at: Int, start: Long): LocalEntry {
    val begun = sequence?.copy(at = at) ?: return this
    return copy(sequence = begun, durationMs = begun.step.durationMs, remainingMs = 0, dueAt = start + begun.step.durationMs)
}

/** The next step begins now, whether the sequence runs, is paused or waits. Null when this was the last one: it is over then. */
fun LocalEntry.skipped(now: Long): LocalEntry? = sequence?.takeUnless { it.isLast }?.let { playing(it.at + 1, now) }

/** When a timer is over, for a sequence with all its steps, if nobody pauses it and it waits for nobody. */
fun LocalEntry.endsAt(now: Long = System.currentTimeMillis()): Long =
    now + leftAt(now) + (sequence?.let { it.ahead.sumOf { at -> it.stepAt(at).durationMs } } ?: 0L)

/** Stopped where it is, or null when nothing runs: it is paused already, or its sequence waits. */
fun LocalEntry.pausedAt(now: Long): LocalEntry? = if (remainingMs > 0 || waits) null else copy(remainingMs = leftAt(now).coerceAtLeast(1))

/** Runs on from a pause, or begins the next step of a sequence that waits. Null when it runs already. */
fun LocalEntry.resumedAt(now: Long): LocalEntry? = when {
    waits -> skipped(now)
    remainingMs > 0 -> copy(dueAt = now + remainingMs, remainingMs = 0)
    else -> null
}

/** The first step begins again now. */
fun LocalEntry.fromTheTop(now: Long): LocalEntry = playing(0, now)

/** [millis] more for the step that runs or is paused. One that is over and waits runs again for that long. */
fun LocalEntry.extended(millis: Long, now: Long): LocalEntry =
    if (remainingMs > 0) copy(remainingMs = (remainingMs + millis).coerceAtLeast(1000))
    else copy(dueAt = ((dueAt ?: now) + millis).coerceAtLeast(now + 1000))
