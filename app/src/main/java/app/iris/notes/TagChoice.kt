package app.iris.notes

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.state.ToggleableState

/** The ticks in the window for tags, for [notes] notes at once. Nothing is stored before the person says so. */
@Stable
class TagChoice internal constructor(known: List<TagUse>, private val notes: Int) {
    private val before = known.associate { it.name to if (it.carriers == 0) ToggleableState.Off else if (it.carriers < notes) ToggleableState.Indeterminate else ToggleableState.On }
    /** By name what the tag is now, new ones first. */
    var tags by mutableStateOf(before.toList())
        private set
    /** Holds the name of a new tag. */
    val field = TextFieldState()

    val added get() = tags.filter { (name, state) -> state == ToggleableState.On && before[name] != state }.map { it.first }.toSet()
    val removed get() = tags.filter { (name, state) -> state == ToggleableState.Off && before[name] != null && before[name] != state }.map { it.first }.toSet()

    fun toggle(name: String) = set(name) { if (it == ToggleableState.On) ToggleableState.Off else ToggleableState.On }

    /** Ticks what is in the field, as a new tag unless there is one with that name. */
    fun take() {
        val name = field.text.trim().toString()
        val there = tags.firstOrNull { it.first.equals(name, ignoreCase = true) }?.first
        if (there != null) set(there) { ToggleableState.On } else if (name.isNotEmpty()) tags = listOf(name to ToggleableState.On) + tags
        field.clearText()
    }

    /** A new name that was refused goes back into the field, where it can be corrected. */
    internal fun putBack(why: Refusal) {
        val name = when (why) { is Refusal.NameTooLong -> why.name; is Refusal.NameUnusable -> why.name; else -> return }
        if (name in before) return
        tags = tags.filterNot { it.first == name }
        field.setTextAndPlaceCursorAtEnd(name)
    }

    private fun set(name: String, to: (ToggleableState) -> ToggleableState) { tags = tags.map { if (it.first == name) name to to(it.second) else it } }
}
