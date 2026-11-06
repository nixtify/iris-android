package org.stypox.dicio.iris.chat

import org.stypox.dicio.iris.agent.Situation
import java.time.LocalDate

enum class ChatKind(val situation: Situation) {
    GREETING(Situation.SMALLTALK_GREETING), HOW_ARE_YOU(Situation.SMALLTALK_HOW_ARE_YOU), HOW_WAS_DAY(Situation.SMALLTALK_HOW_WAS_DAY),
    THANKS(Situation.SMALLTALK_THANKS), FAREWELL(Situation.SMALLTALK_FAREWELL), INTRO(Situation.SMALLTALK_INTRO),
    MOOD_GOOD(Situation.SMALLTALK_MOOD_GOOD), MOOD_BAD(Situation.SMALLTALK_MOOD_BAD), MOOD_NEUTRAL(Situation.SMALLTALK_MOOD_NEUTRAL), COMPLIMENT(Situation.SMALLTALK_COMPLIMENT), INSULT(Situation.SMALLTALK_INSULT), LOVE(Situation.SMALLTALK_LOVE), TIRED(Situation.SMALLTALK_TIRED), BORED(Situation.SMALLTALK_BORED), SAD(Situation.SMALLTALK_SAD), RUDE(Situation.SMALLTALK_RUDE), JOKE(Situation.SMALLTALK_JOKE), HAPPY(Situation.SMALLTALK_HAPPY), AGE(Situation.SMALLTALK_AGE), ROBOT(Situation.SMALLTALK_ROBOT), CREATOR(Situation.SMALLTALK_CREATOR), DOING(Situation.SMALLTALK_DOING), SORRY(Situation.SMALLTALK_SORRY), HELP(Situation.SMALLTALK_HELP), ACK(Situation.SMALLTALK_ACK), SUGGEST(Situation.SMALLTALK_SUGGEST);

    /** Iris asked the user a question back, so a short mood answer may follow. */
    val asksBack get() = this == HOW_ARE_YOU || this == HOW_WAS_DAY
}

/** What the user wants from a daily overview: today or tomorrow. */
data class OverviewRequest(val tomorrow: Boolean) { fun day(today: LocalDate): LocalDate = if (tomorrow) today.plusDays(1) else today }

