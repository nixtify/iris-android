package app.iris.markdown

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.forEachChangeReversed
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/**
 * The text of a note in its two states: read as Markdown, or written ([isWriting]). [text] is always the note as it has to be saved. It is
 * never made from what was read: a change replaces its own place and nothing else.
 */
@Stable
class NoteText(text: String = "", private val reader: CoroutineDispatcher = Dispatchers.Default) {
    private var settled by mutableStateOf(text)
    /** The note as it was read last. While a part is written, what stands around that part. */
    internal var read by mutableStateOf<Markdown?>(null)
        private set
    internal var part by mutableStateOf<Part?>(null)
        private set

    val isWriting get() = part != null
    val text: String get() = part?.let { settled.replaceRange(it.start, it.end, it.typed) } ?: settled

    /** [text] with the very last character typed, which it otherwise gets with the next frame: to save when the page is left. */
    fun latest(): String { part?.takeOver(); return text }

    /**
     * Shows [text] in place of what is there, for example after the note was changed elsewhere. Writing ends. With [instead], only when
     * the note still is that by then and nobody has begun to write; otherwise nothing changes and it is false.
     */
    suspend fun load(text: String, instead: String? = null): Boolean {
        val writing = part
        val new = readAside(text)
        if (instead != null && (part !== writing || latest() != instead)) return false
        settled = text
        read = new
        part = null
        return true
    }

    /** Reads [settled] once more. Writing that began meanwhile goes on: it has read the note itself. */
    private suspend fun reread() {
        while (part == null) {
            val now = settled
            val new = readAside(now)
            if (part == null && settled == now) { read = new; return }
        }
    }

    private suspend fun readAside(text: String) = withContext(reader) { readMarkdown(text) { ensureActive() } }

    /** Begins to write at [place], a position in [text]; at the end without one. */
    suspend fun write(place: Int = Int.MAX_VALUE) {
        while (true) {
            finish()
            val note = read ?: readAside(settled).also { read = it }
            val range = Part.around(note, place.coerceIn(0, note.text.length))
            val at = place.coerceIn(range.first, range.last + 1)
            val typed = note.text.substring(range.first, range.last + 1)
            val marks = readAside(typed.replace("\r\n", "\n"))
            // a tick, or a second tap, while it was read
            if (part != null || read !== note) continue
            part = Part(range.first, range.last + 1, typed, at - range.first, marks, note.text.usesWindowsBreaks())
            return
        }
    }

    /** Shows the note rendered again. Until it has been read, the field stays, and what is typed meanwhile is read once more. */
    suspend fun finish() {
        val writing = part ?: return
        while (true) {
            val now = latest()
            val new = readAside(now)
            if (part !== writing) return
            if (latest() != now) continue
            settled = now
            read = new
            part = null
            return
        }
    }

    /** Ticks the box at [check], outside of what is being written. When the line is another one by now, the note is read anew instead. */
    internal suspend fun tick(check: Marker.Check) {
        val before = settled
        val change = Checks.toggle(before, check.line, check.content) ?: return reread()
        settled = change.applyTo(before)
        val start = lineStart(before, change.start)
        val line = check.content.replaceRange(change.start - start, change.end - start, change.text)
        // One character within the box: nothing else can read differently.
        read = read?.let { note -> Markdown(settled, note.rows.map { if (it.marker == check) it.copy(marker = Marker.Check(!check.done, check.line, line)) else it }, note.marks) }
    }

    private fun lineStart(text: String, at: Int) = text.lastIndexOfAny(charArrayOf('\n', '\r'), at - 1) + 1

    /** Keeps what is shown in step with what is written, as long as it is collected. */
    internal suspend fun follow() {
        if (read == null) reread()
        snapshotFlow { part?.let { it to it.field.text.toString() } }.collectLatest { now ->
            val (part, written) = now ?: return@collectLatest
            part.takeOver()
            if (part.read.text != written) part.read = readAside(written)
        }
    }
}

private fun String.usesWindowsBreaks() = indexOf('\n').let { it > 0 && this[it - 1] == '\r' }

/** What was typed or pasted has \n as its only line break; lists go on with Enter, and one Backspace takes the whole sign of a line. */
@OptIn(ExperimentalFoundationApi::class)
internal fun TextFieldBuffer.whileWriting() {
    changes.forEachChangeReversed { range, _ ->
        val new = asCharSequence().substring(range.min, range.max)
        if ('\r' in new) replace(range.min, range.max, new.replace("\r\n", "\n").replace('\r', '\n'))
    }
    if (changes.changeCount != 1) return
    val old = originalText.toString()
    val now = changes.getRange(0)
    val before = changes.getOriginalRange(0)
    val written = asCharSequence().substring(now.min, now.max)
    val change = when {
        // a keyboard may hand over the word before the line break with it
        written.endsWith('\n') && written.count { it == '\n' } == 1 -> {
            val base = old.replaceRange(before.min, before.max, written.dropLast(1))
            LineFormat.enter(base, before.min + written.length - 1)?.let { Change.between(old, it.applyTo(base), it.selection) }
        }
        written.isEmpty() && before.length == 1 && originalSelection == TextRange(before.max) -> LineFormat.backspace(old, before.max)
        else -> null
    } ?: return
    revertAllChanges()
    replace(change.start, change.end, change.text)
    selection = change.selection
}
