package org.stypox.dicio.iris.classic

import org.stypox.dicio.iris.agent.PersonaStyle
import kotlin.random.Random

/**
 * Built-in short confirmations, used when no imported personality is selected. Spoken only AFTER an
 * action really succeeded, so they never claim something that did not happen.
 */
object PersonaPhrases {
    private val builtIn: Map<PersonaStyle, List<String>> = mapOf(
        PersonaStyle.NEUTRAL to listOf("Erledigt.", "In Ordnung.", "Okay."),
        PersonaStyle.FRIENDLY to listOf("Klar, gerne.", "Mach ich.", "Sehr gern."),
        PersonaStyle.SASSY to listOf("Ja, wie du willst, Chef.", "Na, wenn du so lieb fragst.", "Bitte sehr, Majestät.", "Schon passiert, du Faulpelz."),
        PersonaStyle.COACH to listOf("Läuft. Weiter so.", "Erledigt, du hast das im Griff.", "Gut, nächster Schritt."),
        PersonaStyle.BUTLER to listOf("Sehr wohl.", "Selbstverständlich.", "Wird erledigt.", "Verstanden."),
    )

    fun done(style: PersonaStyle, random: Random = Random.Default): String =
        builtIn.getValue(style).let { it[random.nextInt(it.size)] }
}
