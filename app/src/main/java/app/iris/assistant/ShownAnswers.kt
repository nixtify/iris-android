package app.iris.assistant

import org.stypox.dicio.iris.dialog.Entity
import org.stypox.dicio.iris.dialog.ListTalk
import org.stypox.dicio.iris.dialog.WeatherTalk

/**
 * Questions about what was just shown, answered from memory: the weather on screen ("do I need an umbrella?") and an item
 * of the list on screen ("and after that?", "which room?").
 */
internal class ShownAnswers(private val conv: Conversation, private val log: TurnLog) {

    /**
     * The network said "op_list" plus which item (nav) and what about it (attr).
     * Null when there is nothing on screen to refer to.
     */
    fun askShown(heads: Map<String, String>, text: String, de: Boolean): Reply? {
        val dialog = conv.dialog
        val attrName = heads["attr"].orEmpty()
        // The weather answer on screen: "do I need an umbrella?", "how warm is it?"
        dialog.recent("weather")?.takeIf { dialog.lastFrameFresh()?.label == "weather" && attrName in setOf("rain", "temp", "clothes", "condition") }?.let { w ->
            val a = when (attrName) {
                "rain" -> WeatherTalk.Attr.RAIN; "temp" -> WeatherTalk.Attr.TEMPERATURE
                "clothes" -> WeatherTalk.Attr.CLOTHES; else -> WeatherTalk.Attr.CONDITION
            }
            log.skill = "weather"
            return Reply(WeatherTalk.say(w, a, de))
        }
        val list = dialog.shownFresh() ?: return null
        val nav = ListTalk.navOf(heads["nav"].orEmpty(), text, list.items)
        val attr = ListTalk.attrOf(attrName)
        if (nav == null && attr == null) return null
        val ask = ListTalk.Ask(nav, attr)
        val idx = ListTalk.target(ask, list)
            ?: return if (nav == null) null else Reply(if (de) "Danach kommt in der Liste nichts mehr." else "Nothing more comes in that list.", ok = false)
        val e = list.items[idx]
        dialog.refocus(idx)
        val say = ListTalk.say(e, ask, de)
        log.skill = when (e.type) { "anime" -> "tracker"; else -> "untis" }
        return if (ask.attr == null && e.type == "lesson") Reply(say, card = lessonCard(e, ask.nav, de), spoken = say, quiet = true) else Reply(say)
    }

    /** A card for a lesson that was answered out of memory ("and after that?"). */
    private fun lessonCard(e: Entity, nav: ListTalk.Nav?, de: Boolean): ChatCard {
        val a = e.attrs
        val label = when (nav) { is ListTalk.Nav.After, is ListTalk.Nav.AfterSubject -> if (de) "Danach" else "After that"
            is ListTalk.Nav.Before -> if (de) "Davor" else "Before that"; else -> if (de) "Stunde" else "Lesson" }
        return ChatCard.Lesson(label, a["day"].orEmpty(), e.title, a["start"].orEmpty(), a["end"].orEmpty(), a["room"]?.takeIf { it.isNotBlank() }, a["teacher"]?.takeIf { it.isNotBlank() },
            runCatching { LessonMark.valueOf(a["mark"].orEmpty()) }.getOrDefault(LessonMark.REGULAR), a["info"]?.takeIf { it.isNotBlank() })
    }
}
