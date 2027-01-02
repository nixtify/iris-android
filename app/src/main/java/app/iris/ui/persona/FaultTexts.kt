package app.iris.ui.persona

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.iris.persona.PersonaFault
import com.anisync.android.R

/** Where a mistake is, in words: the slider by its name in the file and the step counted from 1, or the file as a whole. */
@Composable
internal fun faultPlace(fault: PersonaFault): String {
    val dial = fault.id ?: fault.dial?.let { (it + 1).toString() }
    val step = fault.step?.let { it + 1 }
    return when {
        fault.reason == "syntax" -> stringResource(R.string.persona_fault_at_line, fault.number("line"))
        dial == null -> stringResource(R.string.persona_fault_at_file)
        step == null -> stringResource(R.string.persona_fault_at_dial, dial)
        else -> stringResource(R.string.persona_fault_at_step, dial, step)
    }
}

/** What is wrong there, as a sentence. The reasons are those of the core (iris-core `persona/fault.rs`). */
@Composable
internal fun faultText(fault: PersonaFault): String {
    // as it is written in the file, so that it can be found there
    val field = listOfNotNull(fault.field, fault.lang).joinToString(".").ifEmpty { stringResource(R.string.persona_fault_at_file) }
    val max = fault.number("max")
    return when (fault.reason) {
        "syntax" -> stringResource(R.string.persona_fault_syntax, fault.value("detail"))
        "missing" -> stringResource(R.string.persona_fault_missing, field)
        "empty" -> stringResource(R.string.persona_fault_empty, field)
        "unknown" -> stringResource(R.string.persona_fault_unknown, field)
        "kind" -> stringResource(R.string.persona_fault_kind, field, stringResource(kindName(fault.value("expected"))))
        "address" -> stringResource(R.string.persona_fault_address, field)
        "language" -> stringResource(R.string.persona_fault_language, fault.lang.orEmpty())
        "unlisted" -> stringResource(R.string.persona_fault_unlisted, field)
        "id" -> stringResource(R.string.persona_fault_id, field)
        "twice" -> stringResource(R.string.persona_fault_twice, field)
        "too_long" -> stringResource(R.string.persona_fault_too_long, field, fault.number("len"), max)
        "range" -> stringResource(R.string.persona_fault_range, field, fault.number("value"), fault.number("min"), max)
        "lines" -> stringResource(R.string.persona_fault_lines, field)
        "hidden" -> stringResource(R.string.persona_fault_hidden, field, fault.value("code"))
        "gap" -> stringResource(R.string.persona_fault_gap, field)
        "budget" -> stringResource(R.string.persona_fault_budget, field, fault.number("tokens"), max)
        "taken" -> stringResource(R.string.persona_fault_taken)
        "too_big" -> stringResource(R.string.persona_fault_too_big, max / 1024)
        "too_many" -> stringResource(R.string.persona_fault_too_many, max)
        // a newer core may know more reasons than this app has words for
        else -> stringResource(R.string.persona_fault_other, field, fault.reason)
    }
}

private fun kindName(expected: String): Int = when (expected) {
    "number" -> R.string.persona_kind_number
    "switch" -> R.string.persona_kind_switch
    "list" -> R.string.persona_kind_list
    "table" -> R.string.persona_kind_table
    else -> R.string.persona_kind_text
}
