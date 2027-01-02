package app.iris.ui.markdown

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.iris.markdown.NoteText
import app.iris.markdown.Part
import app.iris.markdown.Row
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** [note] on the screen. It keeps the words in their place when the page changes between its two states. */
@Stable
class NoteTextState internal constructor(val note: NoteText, internal val list: LazyListState, inHeader: MutableState<Boolean>) {
    internal var layout by mutableStateOf<TextLayoutResult?>(null)
    /** Where the last finger came down, from the top of the page. */
    internal var touched = 0f
    /** The cursor shall go into the text. Not when something in the header is written first. */
    internal var takesCursor = !inHeader.value
        private set
    internal val cursor = FocusRequester()
    /** From the header on into the text. */
    fun goToText() { cursor.requestFocus() }
    /** The person types in the header: what the bar does would not be seen. */
    var isInHeader by inHeader
    private var startsInHeader = inHeader.value
    /** Whether the cursor shall go into the header now: once after the writing began there, or went on after a turn of the phone. */
    fun takeHeader() = startsInHeader.also { startsInHeader = false }

    /** Begins to write at [place] of the text, or at its end; or in the header, with the page where it is. */
    suspend fun write(place: Int = Int.MAX_VALUE, inHeader: Boolean = false) {
        layout = null
        takesCursor = !inHeader
        isInHeader = inHeader
        startsInHeader = inHeader
        if (inHeader) return note.write(0)
        note.write(place)
        // the field is only laid out when it is on the screen
        note.part?.let { list.requestScrollToItem(partItem(it)) }
    }

    /** The header comes first, then the blocks before the field. */
    internal fun partItem(part: Part) = note.rowsBefore(part.start).size + 1

    /** Shows the text rendered again, with the words around the cursor where they were. */
    suspend fun finish() {
        val part = note.part ?: return
        val place = part.start + part.cursor()
        val seen = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == PartKey }?.let { it.offset + (layout?.getCursorRect(part.field.selection.max.coerceAtMost(layout!!.layoutInput.text.length))?.top ?: 0f) }
        note.finish()
        layout = null
        isInHeader = false
        val rows = note.read?.rows ?: return
        val row = rows.indexOfLast { it.start <= place }
        if (row >= 0 && seen != null && list.canMove) list.requestScrollToItem(row + 1, -seen.toInt().coerceAtLeast(0))
    }

    private val LazyListState.canMove get() = canScrollForward || canScrollBackward
}

@Composable
fun rememberNoteTextState(note: NoteText, list: LazyListState = rememberLazyListState()): NoteTextState {
    val inHeader = rememberSaveable(note) { mutableStateOf(false) }
    return remember(note, list) { NoteTextState(note, list, inHeader) }
}

private const val PartKey = "part"

/**
 * The text of a note, below [header]: rendered, and while it is written a field with the bar for formats under it. A tap on words begins
 * to write there, one on a box ticks it, one on a link opens it. Back ends the writing. Saving is up to the page, which has [NoteText.text].
 * When it is not [changeable], only links do something.
 */
@Composable
fun NoteTextView(state: NoteTextState, modifier: Modifier = Modifier, changeable: Boolean = true, header: @Composable () -> Unit = {}) {
    val note = state.note
    val scope = rememberCoroutineScope()
    val looks = rememberMarkdownLooks()
    val open = rememberLinkOpener()
    LaunchedEffect(note) { note.follow() }
    BackHandler(enabled = note.isWriting) { scope.launch { state.finish() } }

    val part = note.part
    // `placed`: the field stands where the words were that were tapped
    var placed by remember(part) { mutableStateOf(false) }
    LaunchedEffect(part) {
        if (part == null) return@LaunchedEffect
        if (!state.takesCursor) { placed = true; return@LaunchedEffect }
        val layout = snapshotFlow { state.layout }.filterNotNull().first()
        val cursor = layout.getCursorRect(part.field.selection.max.coerceAtMost(layout.layoutInput.text.length))
        state.list.scrollToItem(state.partItem(part), (cursor.center.y - state.touched).toInt())
        placed = true
        state.cursor.requestFocus()
    }

    Column(modifier) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().testTag("note-text").pointerInput(state) {
                awaitEachGesture { state.touched = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position.y }
            },
            state.list,
        ) {
            item(key = "header") { header() }
            fun rows(rows: List<Row>, name: String, moved: Int) {
                val taps = RowTaps({ if (changeable) scope.launch { note.tick(it) } }, open, if (changeable) { place -> scope.launch { state.write(place + moved) } } else null)
                itemsIndexed(rows, { i, _ -> name + i }, { _, row -> row.body::class }) { i, row -> MarkdownRow(row, rows.getOrNull(i - 1), looks, taps) }
            }
            val all = note.read?.rows.orEmpty()
            if (part == null) rows(all, "row", 0) else {
                rows(note.rowsBefore(part.start), "before", 0)
                item(key = PartKey) { MarkdownField(part, looks, state.cursor, { state.layout = it() }, Modifier.alpha(if (placed) 1f else 0f)) }
                rows(all.filter { it.start >= part.end }, "after", part.typed.length - (part.end - part.start))
            }
            // the empty room below the last words: whoever taps there wants to go on writing
            item(key = "end") { Spacer(Modifier.fillMaxWidth().height(160.dp).testTag("note-end").pointerInput(state, changeable) { if (changeable) detectTapGestures { scope.launch { state.write() } } }) }
        }
        if (part != null && !state.isInHeader) FormatBar(part)
    }
}

private fun NoteText.rowsBefore(place: Int) = read?.rows.orEmpty().filter { it.start < place }
