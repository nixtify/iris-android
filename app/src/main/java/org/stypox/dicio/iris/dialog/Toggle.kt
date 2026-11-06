package org.stypox.dicio.iris.dialog

import org.stypox.dicio.iris.nlu.Normalizer

/**
 * "And off again", "mach es wieder an", "switch it back": a switch command without an object refers to the switch used last. Works for every function that
 * declares INVERSE in [FeatureSpecs]; the opposite comes from the spec, so a new switch needs no code here.
 */
object Toggle {
    private val on = Regex("(?iu)\\b(?:an|ein|einschalten|anmachen|auf|on|enable|start)\\b")
    private val off = Regex("(?iu)\\b(?:aus|ausschalten|ausmachen|ab|off|disable|stop)\\b")
    private val back = Regex("(?iu)\\b(?:zurück|zurueck|umgekehrt|umschalten|toggle|back|reverse|andersrum|flip)\\b")
    private val again = Regex("(?iu)\\b(?:wieder|nochmal|noch einmal|again|once more)\\b")
    // Words that name something: then it is an ordinary command with an object, handled by the network.
    private val object_ = Regex("(?iu)\\b(?:taschenlampe|lampe|licht|blitz|flashlight|torch|light|wlan|wifi|bluetooth|musik|music|lied|song|timer|wecker|alarm|daten|data|ton|sound|lautsprecher|flugmodus|standort|gps)\\b")

    /** The label to run, or null if the sentence is not an object-less switch command or the last request was not a switch. */
    fun resolve(text: String, lastLabel: String?): String? {
        val last = lastLabel?.let { FeatureSpecs.of(it) } ?: return null
        val inverse = last.inverse ?: return null
        val t = Normalizer.normalize(text).trim()
        if (t.isEmpty() || t.split(' ').size > 6 || object_.containsMatchIn(t)) return null
        val wantsOn = on.containsMatchIn(t); val wantsOff = off.containsMatchIn(t)
        return when {
            back.containsMatchIn(t) && !(wantsOn xor wantsOff) -> inverse
            wantsOn && !wantsOff -> if (isOn(last.label)) last.label else inverse
            wantsOff && !wantsOn -> if (isOn(last.label)) inverse else last.label
            // "wieder" alone means: do it again -> handled by AGAIN, not here
            again.containsMatchIn(t) && !wantsOn && !wantsOff -> null
            else -> null
        }
    }

    private fun isOn(label: String) = label == "flashlight_on" || label == "music_play"
}
