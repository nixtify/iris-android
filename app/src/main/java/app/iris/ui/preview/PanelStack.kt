package app.iris.ui.preview

import app.iris.assistant.AgentQuestions

/**
 * Which of a window's questions the panel shows open, and which one waits beside it. There are at most two: a draft and one single action
 * (docs/DESIGN.md, section 6). The one Iris asked is open unless the user chose another ([Pick]); a ticked one
 * gives way. One that lapsed stays open until something new is said, because it has to say why.
 */
internal data class PanelStack(val open: PanelQuestion? = null, val beside: PanelQuestion? = null) {
    companion object {
        fun of(all: List<AgentQuestions.Asked>, window: Any, pick: Pick?): PanelStack {
            // a draft belongs to no window of its own until Iris asks about it in one
            val mine = all.filter { it.window === window || it.window == null && it.question.draft != null }
            val live = mine.filter { !it.question.confirmed && !it.expired }
            val asked = asked(all, window)
            val picked = pick?.takeIf { asked == null || asked == it.over || asked == it.id }?.id
            val open = live.firstOrNull { it.id == picked } ?: mine.lastOrNull { it.expired } ?: live.firstOrNull { it.id == asked } ?: live.lastOrNull() ?: mine.lastOrNull()
            return PanelStack(open?.panel(), live.lastOrNull { it.id != open?.id }?.panel())
        }

        /** The question in [window] that was the last thing Iris said. */
        fun asked(all: List<AgentQuestions.Asked>, window: Any): String? =
            all.lastOrNull { (it.window === window || it.window == null && it.question.draft != null) && it.question.asked && !it.question.confirmed && !it.expired }?.id

        private fun AgentQuestions.Asked.panel() = PanelQuestion(question, expired, conflicts)
    }

    /** The user chose to look at the question [id] while Iris asked [over]. What she asks after that comes first again. */
    data class Pick(val id: String, val over: String?)
}
