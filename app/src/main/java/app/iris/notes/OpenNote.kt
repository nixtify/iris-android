package app.iris.notes

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.iris.markdown.NoteText
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the person wrote: a title, empty when the text shall name the note, and the text. */
internal data class Draft(val title: String, val text: String) {
    val isBlank get() = title.isBlank() && text.isBlank()
    /** Null when there is nothing a title could be made of. */
    val name: String? get() = Note.usable(title).ifEmpty { Note.titleOf(text) }.ifEmpty { null }
}

/** What became of storing what is on the page. */
internal sealed interface Saving {
    data object Done : Saving
    data object Running : Saving
    /** [why] null: the store could not do it. */
    data class Failed(val why: Refusal? = null) : Saving
}

/** What somebody else, mostly Iris, did to the note while the person had it open. */
internal sealed interface Elsewhere {
    data class Changed(val now: Note) : Elsewhere
    data object Deleted : Elsewhere
}

/** One version took the place of another on the page, and [before] can come back. [isBack]: that has happened, and the other one can. */
internal class Swap(val before: Draft, val kind: Kind, val isBack: Boolean = false) { enum class Kind { Kept, Loaded } }

/** Where the way out of the page stands. */
internal enum class Exit {
    /** The rest is being stored. Nothing can be written meanwhile. */
    Leaving,
    /** Something is not stored: the person has to say what becomes of it. */
    Asked,
    Left,
    /** The same, and the note shall be deleted. */
    Deleted,
}

/**
 * A note on its page, between the person who writes and the store. What is typed is stored by itself a second later and when the writing
 * ends; all of one go is one step. Where the store has another version than the one that was written on, nothing is stored until the
 * person has chosen. It works in [scope], which outlives the page, so that nothing is lost when that closes.
 *
 * @param place the folder of a new note.
 */
@Stable
internal class OpenNote(
    val key: String, val place: String?, note: Note?, private val shelf: NoteShelf, private val scope: CoroutineScope, private val background: CoroutineContext,
    written: Draft? = null,
) {
    /** The note as the store had it last; null for a new one that is not in it yet. */
    var stored by mutableStateOf(note)
        private set
    val title = TextFieldState(written?.title ?: note?.ownTitle.orEmpty())
    val text = NoteText(written?.text ?: note?.text.orEmpty())
    var saving by mutableStateOf<Saving>(Saving.Done)
        private set
    var elsewhere by mutableStateOf<Elsewhere?>(null)
        private set
    var swap by mutableStateOf<Swap?>(null)
        private set
    var exit by mutableStateOf<Exit?>(null)
        private set

    /** What was on the page when it and the store last agreed. */
    private var agreed by mutableStateOf(note.draft())
    private var step: String? = null
    private val isNew = note == null
    /** It was written before Android ended the app, perhaps also into the store, but the answer was not heard any more. */
    private var mayBeStored = isNew && written != null
    private var isDropped = false
    private val queue = Mutex()

    private fun Note?.draft() = Draft(this?.ownTitle.orEmpty(), this?.text.orEmpty())
    fun draft() = Draft(title.text.toString(), text.latest())
    private val isUnsaved get() = draft().let { !isDropped && it != agreed && !(stored == null && it.isBlank) }
    /** Something waits to be stored. For the page: the last letter may be missing for the length of a frame. */
    val isWaiting get() = Draft(title.text.toString(), text.text) != agreed
    /** Nothing was ever written here. */
    val isBlank get() = stored == null && Draft(title.text.toString(), text.text).isBlank

    /** Stores what is typed after a pause, and everything else at once, as long as it is collected. */
    suspend fun follow() {
        var since = 0L
        snapshotFlow { Draft(title.text.toString(), text.text) to text.isWriting }.collectLatest { (written, isWriting) ->
            if (written == agreed) since = 0
            else if (isWriting) {
                val now = System.nanoTime() / 1_000_000
                if (since == 0L) since = now
                delay(minOf(PAUSE, since + LONGEST - now).coerceAtLeast(0))
                since = 0
            }
            if (isWriting) save() else finish()
        }
    }

    fun save(): Job = scope.launch { store() }
    /** The writing has ended: what comes next is another step. */
    private fun finish(): Job = scope.launch { if (store()) endStep() }

    /** Whether all that is on the page is in the store now. */
    private suspend fun store(): Boolean = queue.withLock { put() }

    private suspend fun put(): Boolean {
        if (!isUnsaved) { if (elsewhere == null) saving = Saving.Done; return true }
        if (elsewhere != null) return false
        saving = Saving.Running
        val now = draft()
        val before = stored
        val open = step
        val answer = try {
            withContext(background) {
                val there = if (before != null) shelf.note(before.id) else if (mayBeStored) twin(now) else null
                when {
                    before != null && there == null -> null to Elsewhere.Deleted
                    before != null && there != null && !there.sameAs(before) -> null to Elsewhere.Changed(there)
                    there == null -> shelf.begin(place, now.name ?: return@withContext Written.Refused(Refusal.TitleUnusable) to null, now.text) to null
                    else -> change(there, now, open) to null
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            saving = Saving.Failed()
            return false
        }
        mayBeStored = false
        when (val said = answer.first) {
            is Written.Done -> { stored = said.note; step = said.step.ifEmpty { null }; agreed = now; saving = Saving.Done }
            is Written.Refused -> saving = Saving.Failed(said.why)
            null -> {
                saving = Saving.Done
                val other = answer.second
                if (other is Elsewhere.Changed && meet(other.now)) return put()
                if (other == Elsewhere.Deleted) elsewhere = other
            }
        }
        return answer.first is Written.Done
    }

    /**
     * Takes over what others have changed where the person has not, as in a title that Iris gives while the text is written. False when
     * the person has to choose: both have changed the same, or the text is another one while they write in it.
     */
    private suspend fun meet(there: Note): Boolean {
        val before = stored ?: return true
        val now = draft()
        if (!there.says(now)) {
            val isTitleMine = now.title != agreed.title
            val isRetitled = there.title != before.title && there.ownTitle != now.title
            val isRewritten = there.text != before.text && there.text != now.text
            if (isRetitled && isTitleMine || isRewritten && (now.text != agreed.text || text.isWriting)) { elsewhere = Elsewhere.Changed(there); return false }
            if (!isTitleMine && there.ownTitle != now.title) title.setTextAndPlaceCursorAtEnd(there.ownTitle)
            // something was ticked or written while it was read
            if (isRewritten && !text.load(there.text, instead = now.text)) return meet(there)
        }
        // a step that others have written in between could not be taken back
        endStep()
        stored = there
        agreed = if (there.says(now)) now else there.draft()
        elsewhere = null
        return true
    }

    private fun change(there: Note, now: Draft, open: String?): Written {
        val name = now.name?.takeIf { it != there.title }
        val text = now.text.takeIf { it != agreed.text }
        return if (name == null && text == null) Written.Done(there, open.orEmpty()) else shelf.write(there.id, name, text, open)
    }

    /** A new note that says [now] and is in its folder already. */
    private fun twin(now: Draft): Note? = shelf.folder(place)?.notes.orEmpty().filter { it.name == now.name }.firstNotNullOfOrNull { line -> shelf.note(line.id)?.takeIf { it.text == now.text } }

    private fun Note.sameAs(other: Note) = title == other.title && text == other.text
    private fun Note.says(draft: Draft) = text == draft.text && title == (draft.name ?: title)

    private suspend fun endStep() {
        val open = step ?: return
        step = null
        // one that stays open can be taken back all the same
        try { withContext(background) { shelf.end(open) } } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { }
    }

    /** Something has changed in the store. Whoever only reads sees it at once; who writes, or has something unsaved, is asked. */
    fun look(): Job = scope.launch {
        queue.withLock {
            val before = stored ?: return@withLock
            val there = try { withContext(background) { shelf.note(before.id) } } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { return@withLock }
            when {
                isDropped -> Unit
                there == null -> elsewhere = Elsewhere.Deleted
                // taken back: what was held up meanwhile can go on
                there.sameAs(before) -> { stored = there; if (elsewhere != null) { elsewhere = null; put() } }
                else -> { val wasHeldUp = elsewhere != null; if (meet(there) && wasHeldUp) put() }
            }
        }
    }

    private suspend fun show(note: Note) {
        endStep()
        set(note.draft())
        stored = note
        agreed = draft()
        elsewhere = null
        saving = Saving.Done
    }

    private suspend fun set(draft: Draft) {
        text.load(draft.text)
        title.setTextAndPlaceCursorAtEnd(draft.title)
    }

    /** What is on the page takes the place of the other version. */
    fun keepMine(): Job = scope.launch { queue.withLock { replaceTheirs() } }
    private suspend fun replaceTheirs(): Boolean {
        val theirs = (elsewhere as? Elsewhere.Changed)?.now ?: return put()
        // a title that only the others have changed is theirs
        if (title.text.toString() == agreed.title && theirs.title != stored?.title) title.setTextAndPlaceCursorAtEnd(theirs.ownTitle)
        // a step that others have written in between could not be taken back
        endStep()
        stored = theirs
        agreed = theirs.draft()
        elsewhere = null
        swap = Swap(agreed, Swap.Kind.Kept)
        return put()
    }

    fun loadTheirs(): Job = scope.launch {
        queue.withLock {
            val theirs = (elsewhere as? Elsewhere.Changed)?.now ?: return@withLock
            val mine = draft()
            show(theirs)
            swap = Swap(mine, Swap.Kind.Loaded)
        }
    }

    /** Makes a deleted note again with what is on the page. */
    fun restore(): Job = scope.launch { queue.withLock { makeAgain() } }
    private suspend fun makeAgain(): Boolean {
        val gone = stored ?: return false
        // the second of two taps
        if (elsewhere != Elsewhere.Deleted) return put()
        val now = draft()
        endStep()
        val answer = try { withContext(background) { shelf.again(gone.copy(title = now.name ?: gone.title, text = now.text)) } } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
        if (answer !is Written.Done) { saving = Saving.Failed((answer as? Written.Refused)?.why); return false }
        stored = answer.note; step = answer.step; agreed = now; elsewhere = null; saving = Saving.Done
        return true
    }

    /** Puts back the version that [what] replaced. */
    fun undo(what: Swap): Job = scope.launch {
        queue.withLock { heard(what); val now = draft(); set(what.before); swap = Swap(now, what.kind, !what.isBack); put() }
    }
    fun heard(what: Swap) { if (swap === what) swap = null }

    /** On the way out: stores the rest and ends the step, and asks when that cannot be. */
    fun leave(): Job = going { exit = if (isSettled()) Exit.Left else Exit.Asked }
    /** The same with what is not stored, whatever stands in its way. */
    fun leaveWithMine(): Job = going {
        val isDone = when (elsewhere) { is Elsewhere.Changed -> replaceTheirs(); Elsewhere.Deleted -> makeAgain(); null -> true }
        exit = if (isDone && isSettled()) Exit.Left else Exit.Asked
    }
    /** The same without what is not stored. */
    fun leaveWithout(): Job = going { isDropped = true; endStep(); exit = Exit.Left }
    /** For good, also with what was typed last, so that it comes back with the note when that is undone. Stays when that cannot be stored. */
    fun delete(): Job = going {
        val isIn = put() || elsewhere is Elsewhere.Changed && replaceTheirs()
        if (!isIn && elsewhere != Elsewhere.Deleted) { exit = null; return@going }
        isDropped = true
        endStep()
        exit = if (elsewhere == Elsewhere.Deleted) Exit.Left else Exit.Deleted
    }
    fun stay() { exit = null }

    private fun going(way: suspend () -> Unit): Job = scope.launch {
        if (exit != null && exit != Exit.Asked) return@launch
        exit = Exit.Leaving
        queue.withLock { way() }
    }

    /** The menu is closed, and with it this page: nobody can be asked any more. */
    fun close(): Job = scope.launch { queue.withLock { if (!isSettled() && elsewhere != null) keepBoth() } }

    /** What is on the page becomes a note beside the other version. */
    private suspend fun keepBoth() {
        val theirs = stored ?: return
        if (elsewhere == Elsewhere.Deleted) { if (makeAgain()) endStep(); return }
        val now = draft()
        endStep()
        try {
            val made = withContext(background) { shelf.begin(theirs.folder, now.name ?: theirs.title, now.text) }
            if (made is Written.Done) { isDropped = true; step = made.step; endStep() }
        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { }
    }

    private suspend fun isSettled(): Boolean {
        // nothing of the person's is lost when the other version stays
        if (elsewhere != null && !isUnsaved) isDropped = true
        // again for what was typed while the store was busy
        do { if (!put()) return false } while (isUnsaved)
        endStep()
        // typed and all taken away again
        val empty = stored?.takeIf { isNew && !isDropped && draft().isBlank } ?: return true
        isDropped = true
        try { withContext(background) { shelf.delete(setOf(empty.id)) } } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { }
        return true
    }

    private companion object {
        /** In milliseconds: after the last letter, and after the first one that is not stored when the typing never pauses. */
        const val PAUSE = 1_000L
        const val LONGEST = 5_000L
    }
}
