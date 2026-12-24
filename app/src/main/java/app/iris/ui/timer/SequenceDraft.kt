package app.iris.ui.timer

import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.SequenceStep
import app.iris.local.TimerSequence
import com.anisync.android.R

/** The fields of one step in the editor. [id] stays with it when it moves. */
@Stable
internal class StepDraft(val id: Int, minutes: String = "5") {
    var name by mutableStateOf("")
    var minutes by mutableStateOf(minutes)
    var seconds by mutableStateOf("0")
    var wait by mutableStateOf(false)

    val lengthMs: Long get() = ((minutes.toLongOrNull() ?: 0) * 60 + (seconds.toLongOrNull() ?: 0)) * 1000
}

/** A sequence of timers while it is written: always at least two steps, and never more than fit into the rounds. */
@Stable
internal class SequenceDraft {
    private var made = 0
    val steps = mutableStateListOf(StepDraft(made++), StepDraft(made++))
    var rounds by mutableIntStateOf(1)
        private set

    /** The rounds, then the four fields of each step, as text: what outlives a turn of the phone. */
    fun written(): List<String> = listOf(rounds.toString()) + steps.flatMap { listOf(it.name, it.minutes, it.seconds, it.wait.toString()) }

    val canAdd: Boolean get() = steps.size < TimerSequence.MAX_STEPS && (steps.size + 1) * rounds <= TimerSequence.MAX_PLAYED
    val canRemove: Boolean get() = steps.size > 2
    val canRepeat: Boolean get() = rounds < TimerSequence.MAX_ROUNDS && steps.size * (rounds + 1) <= TimerSequence.MAX_PLAYED

    fun add() { if (canAdd) steps += StepDraft(made++) }
    fun remove(step: StepDraft) { if (canRemove) steps -= step }
    fun moreRounds() { if (canRepeat) rounds++ }
    fun fewerRounds() { if (rounds > 1) rounds-- }

    /** Moves [step] by [by] places. False when there is no place. */
    fun move(step: StepDraft, by: Int): Boolean {
        val from = steps.indexOf(step)
        val to = from + by
        if (from < 0 || to !in steps.indices || by == 0) return false
        steps.add(to, steps.removeAt(from))
        return true
    }

    /** What is wrong with it, null when it can start. */
    @get:StringRes val error: Int? get() = when {
        steps.any { it.lengthMs < TimerSequence.MIN_STEP_MS } -> R.string.sequence_step_too_short
        steps.sumOf { it.lengthMs } * rounds > TimerSequence.MAX_LENGTH_MS -> R.string.sequence_too_long
        else -> null
    }

    /** The timer that starts [now], named [title]. Only without an [error]. */
    fun entry(title: String, now: Long): LocalEntry {
        val sequence = TimerSequence(steps.map { SequenceStep(it.name.trim(), it.lengthMs, it.wait) }, rounds)
        val first = sequence.step.durationMs
        return LocalEntry(kind = EntryKind.TIMER, title = title, dueAt = now + first, createdAt = now, durationMs = first, sequence = sequence)
    }

    companion object {
        /** The draft that [written] gave. */
        fun read(from: List<String>) = SequenceDraft().apply {
            rounds = from.first().toInt()
            steps.clear()
            from.drop(1).chunked(4).forEach { (name, minutes, seconds, wait) ->
                steps += StepDraft(made++, minutes).also { it.name = name; it.seconds = seconds; it.wait = wait.toBoolean() }
            }
        }
    }
}
