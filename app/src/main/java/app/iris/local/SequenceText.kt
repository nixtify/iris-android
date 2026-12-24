package app.iris.local

import android.content.Context
import com.anisync.android.R

/** How a sequence of timers is named: in its notifications, on the ring page and on the card. */
internal object SequenceText {
    /** The name of a timer; of a sequence with the step it is at: "Kochen: Nudeln (Schritt 1 von 2)". */
    fun name(context: Context, entry: LocalEntry): String {
        val sequence = entry.sequence ?: return entry.title
        val step = sequence.step.name
        val place = place(context, sequence)
        return if (step.isBlank()) context.getString(R.string.sequence_at, entry.title, place)
        else context.getString(R.string.sequence_at_named, entry.title, step, place)
    }

    /** "Schritt 2 von 5", or with several rounds "Runde 3 von 8". */
    fun place(context: Context, sequence: TimerSequence): String =
        if (sequence.rounds > 1) context.getString(R.string.sequence_round, sequence.round, sequence.rounds)
        else context.getString(R.string.sequence_step, sequence.stepNumber, sequence.steps.size)

    /** The name of the step it is at, or its place when it has none. */
    fun step(context: Context, sequence: TimerSequence): String = sequence.step.name.ifBlank { place(context, sequence) }
}
