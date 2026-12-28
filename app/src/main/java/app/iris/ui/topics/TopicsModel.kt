package app.iris.ui.topics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import app.iris.history.ChatHistory
import app.iris.history.EarlierChat
import app.iris.history.LooseTalk
import app.iris.history.PastTalk
import app.iris.history.Reading
import app.iris.history.Topic
import app.iris.history.Topics
import app.iris.log.IrisLog
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the page of the topics shows and does. Belongs to the main thread. */
internal class TopicsModel(private val topics: Topics, private val scope: CoroutineScope) {
    enum class Phase { LOADING, READY, FAILED }

    /** What the user is asked before it happens. */
    sealed interface Ask {
        /** A new title for a topic, or the first one of a topic to move [filing] to. */
        data class Title(val topic: Topic?, val filing: String? = null) : Ask
        /** Where a talk goes. */
        data class Place(val talk: LooseTalk) : Ask
        /** [talks] go with [topic], from the first to the last one. */
        data class DeleteTopic(val topic: Topic, val talks: List<PastTalk>) : Ask
        data class DeleteTalk(val talk: LooseTalk) : Ask
    }

    /** Something that is being read again: a topic, or a talk without one. */
    class Opened(val what: Reading, val chat: EarlierChat)

    var phase by mutableStateOf(Phase.LOADING)
        private set
    var all by mutableStateOf<List<Topic>>(emptyList())
        private set
    var loose by mutableStateOf<List<LooseTalk>>(emptyList())
        private set
    var ask by mutableStateOf<Ask?>(null)
        private set
    var opened by mutableStateOf<Opened?>(null)
        private set
    /** Being deleted, which can take seconds. */
    val going: Set<String> get() = leaving
    private val leaving = mutableStateSetOf<String>()
    /** Deleted. A list that was read just before may still name them. */
    private val gone = mutableSetOf<String>()
    /** Something the user wanted did not work, until it was said. */
    var failed by mutableStateOf(false)
    private var reading: Job? = null
    private var takingUp: Job? = null

    init {
        load()
        scope.launch { topics.changes.collect { load() } }
    }

    fun load() {
        reading?.cancel()
        reading = scope.launch {
            try {
                val all = topics.all().filterNot { it.id in gone }
                loose = topics.loose().filterNot { it.id in gone }
                this@TopicsModel.all = all
                phase = Phase.READY
                closeWhatIsGone()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                note(e)
                // what was read before is still better than nothing
                if (phase != Phase.READY) phase = Phase.FAILED
            }
        }
    }

    fun again() { phase = Phase.LOADING; load() }

    fun topic(id: String): Topic? = all.firstOrNull { it.id == id }

    fun open(what: Reading) {
        val history = topics.read(what)
        // the title stands at the top of the page, so the dividers say only when a talk was
        val untitled = object : ChatHistory by history {
            override suspend fun talkBefore(place: Long?) = history.talkBefore(place)?.copy(title = "")
        }
        opened = Opened(what, EarlierChat(untitled, scope, all = true).also { it.look() })
    }
    fun close() { opened = null }

    fun askTitle(topic: Topic) { ask = Ask.Title(topic) }
    fun askPlace(talk: LooseTalk) { ask = Ask.Place(talk) }
    fun askNewTopic(talk: LooseTalk) { ask = Ask.Title(null, filing = talk.id) }
    fun askDelete(topic: Topic) = attempt { ask = Ask.DeleteTopic(topic, topics.talks(topic.id)) }
    fun askDelete(talk: LooseTalk) { ask = Ask.DeleteTalk(talk) }
    fun dismiss() { ask = null }

    fun pin(topic: Topic) = change { topics.pin(topic.id, !topic.pinned) }

    /** The title the user gave, as an answer to [Ask.Title]. */
    fun name(title: String) {
        val asked = ask as? Ask.Title ?: return
        val clean = cleaned(title) ?: return
        ask = null
        change {
            val known = asked.topic?.id
            if (known != null) topics.rename(known, clean)
            else if (asked.filing != null) topics.fileInNew(asked.filing, clean)
        }
    }

    fun file(talk: LooseTalk, topic: Topic) { ask = null; change { topics.file(talk.id, topic.id) } }

    /** The user said yes to what [ask] names. */
    fun delete() {
        val asked = ask
        ask = null
        when (asked) {
            is Ask.DeleteTopic -> go(asked.topic.id) { topics.delete(asked.topic.id) }
            is Ask.DeleteTalk -> go(asked.talk.id) { topics.deleteTalk(asked.talk.id) }
            else -> Unit
        }
    }

    private fun go(id: String, what: suspend () -> Unit) {
        if (!leaving.add(id)) return
        change {
            try { what(); gone += id } finally { leaving.remove(id) }
            all = all.filterNot { it.id in gone }
            loose = loose.filterNot { it.id in gone }
        }
    }

    /** Goes on with [topic], unless it does already, and [then] back to the chat, which says so. */
    fun goOn(topic: String, then: () -> Unit) {
        if (takingUp?.isActive == true) return
        takingUp = attempt {
            if (topics.goesOn.value?.topic != topic) topics.goOn(topic)
            then()
        }
    }

    private fun change(what: suspend () -> Unit) = attempt { what(); load() }

    private fun attempt(what: suspend () -> Unit) = scope.launch {
        try { what() } catch (e: CancellationException) { throw e } catch (e: Exception) { note(e); failed = true }
    }

    /** What the user reads may be deleted, or have got a topic. */
    private fun closeWhatIsGone() {
        val closes = when (val what = opened?.what) {
            null -> false
            is Reading.OfTopic -> all.none { it.id == what.id }
            is Reading.OfTalk -> loose.none { it.id == what.id }
        }
        if (closes) opened = null
    }

    private fun note(e: Exception) = IrisLog.w("History", "topics: ${e.javaClass.simpleName}")

    companion object {
        /** A title in one line, as the core takes it; null when nothing is left of it. */
        fun cleaned(title: String): String? = title.trim().replace(Whitespace, " ").takeIf { it.isNotEmpty() && it.length <= Topics.LONGEST_TITLE }

        /** What was typed as far as a title may go, without half a character at its end. */
        fun shortened(title: String): String = title.take(Topics.LONGEST_TITLE).let { if (it.length < title.length && it.last().isHighSurrogate()) it.dropLast(1) else it }

        private val Whitespace = Regex("\\s+")
    }
}

/** From the first to the last of [this]. */
internal fun List<PastTalk>.span(): Pair<Instant, Instant>? = if (isEmpty()) null else minOf { it.startedAt } to maxOf { it.startedAt }
