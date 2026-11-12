package org.stypox.dicio.iris.dialog


/** Answers to questions about the weather answer just given ("do I need an umbrella?", "how warm is it?"), answered from what was shown, without asking again. */
object WeatherTalk {
    enum class Attr { RAIN, TEMPERATURE, CLOTHES, CONDITION }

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

/**
 * Values that point back to the turn before ("what is on then?", "the weather there"): the network says per value where it comes from (src_date / src_place / src_person = ctx);
 * here the value is taken from the last request. No word lists.
 */
object Carry {
    fun apply(frame: Frame, state: DialogState): Frame {
        val last = state.lastFrameFresh() ?: return frame
        var out = frame
        if (frame.heads["src_date"] == "ctx") {
            val lastDate = last.routed?.date
            val lastUntis = last.untis
            out = when {
                out.routed != null && lastDate != null -> out.copy(routed = out.routed!!.copy(date = lastDate))
                out.untis != null && lastDate != null -> out.copy(untis = org.stypox.dicio.iris.untis.UntisCommands.forView(out.untis!!.view, "", lastDate.date).copy(alternatives = out.untis!!.alternatives, single = out.untis!!.single))
                out.routed != null && lastUntis != null -> out.copy(routed = out.routed!!.copy(date = org.stypox.dicio.iris.nlu.DateSlot(lastUntis.from)))
                out.untis != null && lastUntis != null -> out.copy(untis = out.untis!!.copy(from = lastUntis.from, to = lastUntis.to, explicit = true))
                last.slots["from"] != null && out.label == "anime_airing" -> out.copy(slots = out.slots + ("from" to last.slots.getValue("from")) + ("to" to (last.slots["to"] ?: last.slots.getValue("from"))))
                else -> out
            }
        }
        if (frame.heads["src_place"] == "ctx" && out.routed != null && out.routed!!.place == null) {
            (last.routed?.place ?: state.recent("place")?.title)?.let { out = out.copy(routed = out.routed!!.copy(place = it, clarification = null)) }
        }
        if (frame.heads["src_person"] == "ctx") state.recent("contact")?.let { out = out.copy(slots = out.slots + ("person" to it.title)) }
        return out
    }
}
