package app.iris.ui.preview

import app.iris.assistant.AgentQuestions

/**
 * Which of a window's questions the panel shows open, and which one waits beside it. There are at most two: a draft and one single action
 * (docs/DESIGN.md, section 6). The one Iris asked is open unless the user chose the [picked] one; a ticked or lapsed one gives way.
 */
internal data class PanelStack(val open: PanelQuestion? = null, val beside: PanelQuestion? = null) {
    companion object {
        fun of(all: List<AgentQuestions.Asked>, window: Any, picked: String?): PanelStack {
            // a draft belongs to no window of its own until Iris asks about it in one
            val mine = all.filter { it.window === window || it.window == null && it.question.draft != null }
            val live = mine.filter { !it.question.confirmed && !it.expired }
            val open = live.firstOrNull { it.id == picked } ?: live.lastOrNull { it.question.asked } ?: live.lastOrNull()
                ?: mine.lastOrNull { !it.expired } ?: mine.lastOrNull()
            return PanelStack(open?.panel(), live.lastOrNull { it.id != open?.id }?.panel())
        }

        private fun AgentQuestions.Asked.panel() = PanelQuestion(question, expired, conflicts)
    }
}
