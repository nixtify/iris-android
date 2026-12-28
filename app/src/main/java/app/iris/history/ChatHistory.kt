package app.iris.history

import android.content.Context
import app.iris.assistant.ChatCard
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Instant

/** One sitting with Iris, as the history keeps it. [title]: of its [topic], null until that has one. */
data class PastTalk(val id: String, val startedAt: Instant, val title: String? = null, val topic: String? = null)

/**
 * A message as the chat shows it again. [place] is its place in everything that was ever said: later ones have a higher one, and the
 * first has 1. [card] is built from the result that was kept.
 */
data class PastMessage(val place: Long, val byUser: Boolean, val text: String, val at: Instant, val card: ChatCard? = null)

/** [messages], the oldest first. [earlier]: the talk has more before them. */
data class PastPage(val messages: List<PastMessage>, val earlier: Boolean)

/**
 * What was said before, for the chat to show again. Only what the chat showed then is in it. Every call may throw when the history
 * cannot be read, and may be made from any thread. A page ends at a place and not at a number, so nothing is missing or there twice
 * when something is added meanwhile.
 */
interface ChatHistory {
    /** Whether anything is kept. Without it the chat has no way back to what it no longer shows, and so never puts anything away. */
    val keeps: Boolean

    /** The last talk with a message before [place], or the last of all; null when there is none. */
    suspend fun talkBefore(place: Long?): PastTalk?

    /** The talk [id] as it is now, with the title it has now; null when it was deleted. */
    suspend fun talk(id: String): PastTalk?

    /** The last [count] messages of the talk [id] before [place], or its last ones. */
    suspend fun page(id: String, place: Long?, count: Int): PastPage
}

/** Nothing is kept: for a window that has no history, such as in previews. */
object NoHistory : ChatHistory {
    override val keeps get() = false
    override suspend fun talkBefore(place: Long?): PastTalk? = null
    override suspend fun talk(id: String): PastTalk? = null
    override suspend fun page(id: String, place: Long?, count: Int) = PastPage(emptyList(), earlier = false)
}

@Module
@InstallIn(SingletonComponent::class)
object HistoryBindings {
    @Provides fun history(@ApplicationContext context: Context): ChatHistory = KeptHistory.of(context)
    @Provides fun topics(): Topics = NoTopics
}
