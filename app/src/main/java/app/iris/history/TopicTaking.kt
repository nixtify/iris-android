package app.iris.history

import app.iris.log.IrisLog
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.home.TopicTaken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * Says in the chat which topic Iris has taken up, whoever took it up, so that it is always visible what she knows about: a notice among the
 * [lines], with a way back as long as the topic goes on. Belongs to the main thread.
 */
class TopicTaking(private val topics: Topics, private val scope: CoroutineScope, private val lines: MutableList<Line>, private val nextId: () -> Long) {
    private var shown: Line? = null
    /** Which time a topic was taken up [shown] is about. */
    private var taken: String? = null
    private val problems = Channel<Unit>(Channel.CONFLATED)
    /** Something the user wanted did not work. */
    val failed: Flow<Unit> = problems.receiveAsFlow()
    private val answers = Channel<Unit>(Channel.CONFLATED)
    /** The user took a topic up and wants to see the notice, which stands below everything else. Nobody is sent there when Iris did it. */
    val asked: Flow<Unit> = answers.receiveAsFlow()
    private var going: Job? = null

    init { scope.launch { topics.goesOn.collect(::show) } }

    /** A second tap does nothing more, and neither does one on the topic that goes on already. */
    fun goOn(topic: String) {
        if (going?.isActive == true) return
        if (topics.goesOn.value?.topic == topic) { answers.trySend(Unit); return }
        going = attempt { topics.goOn(topic) }
    }

    private fun show(now: GoesOn?) {
        val said = shown
        // the topic has another title now
        if (now != null && said != null && now.id == taken) { said.taken = TopicTaken(now.title); return }
        taken = now?.id
        // it was so when it was said; only the way back is gone
        said?.takeBack = null
        shown = null
        if (now == null) return
        val line = Line(nextId(), Speaker.IRIS, "", fresh = true, notice = true).also { it.taken = TopicTaken(now.title) }
        line.takeBack = { giveBack(line) }
        shown = line
        lines += line
        if (now.byUser) answers.trySend(Unit)
    }

    private fun giveBack(line: Line) {
        // a second tap has nothing to take back
        val back = line.takeBack ?: return
        line.takeBack = null
        scope.launch {
            try { topics.takeBack(); lines.remove(line) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (shown === line) line.takeBack = back
                report(e)
            }
        }
    }

    private fun attempt(what: suspend () -> Unit) =
        scope.launch { try { what() } catch (e: CancellationException) { throw e } catch (e: Exception) { report(e) } }

    private fun report(e: Exception) { IrisLog.w("History", "topic: ${e.javaClass.simpleName}"); problems.trySend(Unit) }
}
