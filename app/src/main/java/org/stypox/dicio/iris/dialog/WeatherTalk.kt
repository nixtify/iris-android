package org.stypox.dicio.iris.dialog

import java.time.LocalDate
import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.Normalizer

/** Questions about the weather answer just given ("do I need an umbrella?", "how warm is it?"), answered from what was shown, without asking again. */
object WeatherTalk {
    enum class Attr { RAIN, TEMPERATURE, CLOTHES, CONDITION }

    private val rain = Regex("(?iu)\\b(?:regen\\w*|regnet|rain\\w*|schirm|umbrella|nass|wet|niederschlag)\\b")
    private val temp = Regex("(?iu)\\b(?:warm|kalt|heiß|heiss|grad|temperatur|temperature|cold|hot|degrees|wie warm|how warm|how cold)\\b")
    private val clothes = Regex("(?iu)\\b(?:jacke|jacket|mantel|coat|pullover|pulli|sweater|mütze|schal|scarf|anziehen|wear|dress)\\b")
    private val cond = Regex("(?iu)\\b(?:sonne|sonnig|sunny|sun|wolken|bewölkt|cloud\\w*|wind\\w*|sturm|storm\\w*|schnee|snow\\w*|nebel|fog\\w*|gewitter)\\b")
    private val pointer = Regex("(?iu)\\b(?:dort|da|there|das|it|heute abend|tonight)\\b|^(?:und|and)\\b")

    /** Null unless the sentence asks about the weather just shown: no new day, no new place, short, and one clear attribute. */
    fun detect(text: String, today: LocalDate = LocalDate.now()): Attr? {
        val t = text.trim().trimEnd('?', '.', '!', ' ')
        if (t.isEmpty() || t.split(Regex("\\s+")).size > 9) return null
        if (DateExtractor.extract(Normalizer.normalize(t), today).slot != null) return null
        if (Regex("(?iu)\\b(?:in|im|bei|nach|for|at)\\s+\\p{Lu}").containsMatchIn(t)) return null
        return when {
            rain.containsMatchIn(t) -> Attr.RAIN
            clothes.containsMatchIn(t) -> Attr.CLOTHES
            temp.containsMatchIn(t) -> Attr.TEMPERATURE
            cond.containsMatchIn(t) && pointer.containsMatchIn(t) -> Attr.CONDITION
            else -> null
        }
    }

    fun say(e: Entity, attr: Attr, de: Boolean): String {
        val a = e.attrs
        val where = e.title; val period = a["period"].orEmpty()
        val chance = a["rain"]?.toIntOrNull()
        val temperature = a["temperature"].orEmpty(); val condition = a["condition"].orEmpty()
        return when (attr) {
            Attr.RAIN -> when {
                chance == null -> if (de) "Zu Regen habe ich in $where $period keine Angabe." else "I have no rain figure for $where $period."
                chance >= 60 -> if (de) "Ja, in $where $period nimm einen Schirm mit: $chance % Regenwahrscheinlichkeit." else "Yes, take an umbrella in $where $period: $chance % chance of rain."
                chance >= 30 -> if (de) "Vielleicht: $chance % Regenwahrscheinlichkeit in $where $period. Ein Schirm schadet nicht." else "Maybe: $chance % chance of rain in $where $period. An umbrella does not hurt."
                else -> if (de) "Eher nicht: nur $chance % Regenwahrscheinlichkeit in $where $period." else "Probably not: only $chance % chance of rain in $where $period."
            }
            Attr.TEMPERATURE -> if (de) "In $where $period sind es $temperature${a["range"]?.let { " ($it)" }.orEmpty()}." else "In $where $period it is $temperature${a["range"]?.let { " ($it)" }.orEmpty()}."
            Attr.CLOTHES -> {
                val deg = Regex("-?\\d+").find(temperature)?.value?.toIntOrNull()
                val warm = when { deg == null -> null; deg < 5 -> if (de) "dicke Jacke" else "a thick jacket"; deg < 14 -> if (de) "eine Jacke" else "a jacket"; deg < 22 -> if (de) "eine leichte Jacke" else "a light jacket"; else -> null }
                val umb = (chance ?: 0) >= 40
                when {
                    warm != null && umb -> if (de) "In $where $period: $warm und einen Schirm ($temperature, $chance % Regen)." else "In $where $period: $warm and an umbrella ($temperature, $chance % rain)."
                    warm != null -> if (de) "In $where $period: $warm ($temperature)." else "In $where $period: $warm ($temperature)."
                    umb -> if (de) "Keine Jacke nötig bei $temperature, aber einen Schirm ($chance % Regen)." else "No jacket needed at $temperature, but take an umbrella ($chance % rain)."
                    else -> if (de) "Keine Jacke nötig: $temperature in $where $period." else "No jacket needed: $temperature in $where $period."
                }
            }
            Attr.CONDITION -> if (de) "In $where $period: $condition." else "In $where $period: $condition."
        }
    }
}

/** Date and place words that point back to the turn before ("what is on my calendar then?", "the weather there?") so a new request keeps them. */
object Carry {
    private val dateDeictic = Regex("(?iu)\\b(?:dann|an dem tag|an diesem tag|am selben tag|zur selben zeit|then|that day|on that day|same day)\\b")
    private val placeDeictic = Regex("(?iu)\\b(?:dort|dorthin|dahin|there)\\b")

    fun apply(frame: Frame, text: String, state: DialogState, today: LocalDate = LocalDate.now()): Frame {
        val last = state.lastFrameFresh() ?: return frame
        val n = Normalizer.normalize(text)
        val hasOwnDate = DateExtractor.extract(n, today).slot != null
        var out = frame
        if (!hasOwnDate && dateDeictic.containsMatchIn(text)) {
            val lastDate = last.routed?.date
            val lastUntis = last.untis
            out = when {
                out.routed != null && lastDate != null -> out.copy(routed = out.routed!!.copy(date = lastDate))
                out.untis != null && lastDate != null -> out.copy(untis = org.stypox.dicio.iris.untis.UntisCommands.forView(out.untis!!.view, "", lastDate.date).copy(alternatives = out.untis!!.alternatives))
                out.routed != null && lastUntis != null -> out.copy(routed = out.routed!!.copy(date = org.stypox.dicio.iris.nlu.DateSlot(lastUntis.from)))
                out.untis != null && lastUntis != null -> out.copy(untis = out.untis!!.copy(from = lastUntis.from, to = lastUntis.to, explicit = true))
                else -> out
            }
        }
        if (placeDeictic.containsMatchIn(text) && out.routed != null && out.routed!!.place == null) {
            (last.routed?.place ?: state.recent("place")?.title)?.let { out = out.copy(routed = out.routed!!.copy(place = it, clarification = null)) }
        }
        return out
    }
}
