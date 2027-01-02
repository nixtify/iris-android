package app.iris.work

import android.content.Context
import app.iris.assistant.Reply
import app.iris.ui.chat.Answers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * What Iris is at in one window goes on while the user is elsewhere: [WorkService] holds it meanwhile, and a notification says what came of
 * it. Everything here happens on the main thread.
 *
 * [word]: the step she is at. [stop]: the user stops the work, from the notification. [end]: Android does not let it go on.
 */
internal class AwayWork(context: Context, scope: CoroutineScope, private val word: StateFlow<String?>, private val stop: () -> Unit, private val end: () -> Unit) : Answers.Watch {
    private val context = context.applicationContext
    private val notices = WorkNotices(this.context)
    private var busy = false
    private var held: WorkService.Work? = null
    /** What she said last, and has not been told of yet. */
    private var last: Reply? = null

    /** An answer came while nobody was looking, and nobody has looked since. */
    var unseen = false
        private set

    init { scope.launch { combine(AppSight.inFront, AppSight.visible, ::Pair).collect { look() } } }

    /** She begins something, or is done with everything. */
    override fun busy(now: Boolean) {
        if (busy == now) return
        busy = now
        if (now) last = null
        look()
        if (!now) tell()
    }

    /** She answered. [stopped]: the user wanted her to stop, and knows. */
    override fun answered(reply: Reply, stopped: Boolean) {
        last = reply.takeUnless { stopped }
        if (!AppSight.visible.value) unseen = true
    }

    /** The user has the chat before them. */
    fun seen() { unseen = false; notices.dropOver() }

    /** The window is gone for good. */
    fun close() { busy = false; last = null; look() }

    private fun look() {
        val holds = held
        if (busy && !AppSight.inFront.value) {
            if (holds == null) WorkService.Work(word, stop, end).let { work -> held = work; if (!WorkService.begin(context, work)) { held = null; end() } }
        } else if (holds != null) { held = null; WorkService.over(holds) }
    }

    private fun tell() {
        val reply = last ?: return
        last = null
        // on "open the gallery" the gallery is the answer
        if (AppSight.visible.value || AppSight.coveredByOwnDoing && AppSight.hiddenFor < SOON_MS && reply.asks == null) return
        notices.showOver(when { !reply.ok -> WorkNotices.End.FAILED; reply.asks != null || reply.expectsReply -> WorkNotices.End.ASKS; else -> WorkNotices.End.DONE }, reply.told)
    }

    private companion object { const val SOON_MS = 10_000L }
}
