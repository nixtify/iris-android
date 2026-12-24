package app.iris.history

import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** What one comes back to with Iris: talks about the same thing. [title]: null when nobody has given it one. [lastAt]: when something was last said. */
data class Topic(val id: String, val title: String?, val lastAt: Instant, val pinned: Boolean = false)

/** A talk that belongs to no topic. The user knows it by its first [words]. */
data class LooseTalk(val id: String, val words: String, val lastAt: Instant)

/** The topic whose talks Iris knows about now, because the user ([byUser]) or she herself took it up. Each time it is taken up has its own [id]. */
data class GoesOn(val id: String, val topic: String, val title: String?, val byUser: Boolean = false)

/** What to read again. */
sealed interface Reading {
    data class OfTopic(val id: String) : Reading
    data class OfTalk(val id: String) : Reading
}

/**
 * The topics of the history. Reading them sends nothing to the model; only [goOn] gives it what was said. Every call may throw when
 * the history cannot be read or written, and may be made from any thread. Deleting may take seconds.
 */
interface Topics {
    /** Whether talks are kept and sorted into topics. Without it the app shows nothing of them. */
    val keeps: Boolean

    /** Something about them is different now, whoever did it. */
    val changes: Flow<Unit>

    /** Pinned ones first, then the one last talked about. */
    suspend fun all(): List<Topic>
    /** Talks without a topic, the last one first. */
    suspend fun loose(): List<LooseTalk>
    /** The talks of a topic, the first one first. */
    suspend fun talks(topic: String): List<PastTalk>
    /** Everything said in it, and nothing else. */
    fun read(what: Reading): ChatHistory

    /** The user gives the title, and from now on nobody else changes it. */
    suspend fun rename(topic: String, title: String)
    suspend fun pin(topic: String, pinned: Boolean)
    /** Moves a talk to a topic. */
    suspend fun file(talk: String, topic: String)
    /** Moves a talk to a new topic with this [title]. When it fails there is no new topic either. */
    suspend fun fileInNew(talk: String, title: String)
    /** Deletes the topic with all its talks and what was summed up of them. */
    suspend fun delete(topic: String)
    suspend fun deleteTalk(talk: String)

    /** Null once the talk that took a topic up is over, and after [takeBack]. */
    val goesOn: StateFlow<GoesOn?>
    /** The next thing said belongs to [topic], and the model gets to know what was said about it. */
    suspend fun goOn(topic: String)
    /** The talk belongs to where it did before, and the model gets nothing of the topic any more. */
    suspend fun takeBack()

    companion object { const val LONGEST_TITLE = 80 }
}

/** Until the core sorts the talks into topics (package J6a3), there are none, and nothing leads to them. */
object NoTopics : Topics {
    override val keeps get() = false
    override val changes = emptyFlow<Unit>()
    override suspend fun all() = emptyList<Topic>()
    override suspend fun loose() = emptyList<LooseTalk>()
    override suspend fun talks(topic: String) = emptyList<PastTalk>()
    override fun read(what: Reading): ChatHistory = NoHistory
    override suspend fun rename(topic: String, title: String) = Unit
    override suspend fun pin(topic: String, pinned: Boolean) = Unit
    override suspend fun file(talk: String, topic: String) = Unit
    override suspend fun fileInNew(talk: String, title: String) = Unit
    override suspend fun delete(topic: String) = Unit
    override suspend fun deleteTalk(talk: String) = Unit
    override val goesOn = MutableStateFlow<GoesOn?>(null)
    override suspend fun goOn(topic: String) = Unit
    override suspend fun takeBack() = Unit
}
