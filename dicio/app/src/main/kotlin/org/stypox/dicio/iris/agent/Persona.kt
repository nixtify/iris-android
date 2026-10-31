package org.stypox.dicio.iris.agent

enum class PersonaStyle(val label: String, val instruction: String) {
    NEUTRAL("Sachlich", "Sei sachlich, höflich und knapp."),
    FRIENDLY("Freundlich", "Sei warm, freundlich und ermutigend, ohne zu übertreiben."),
    SASSY("Frech", "Sei frech, witzig und sarkastisch wie ein guter Kumpel. Necke den Nutzer freundschaftlich, " +
        "aber werde nie beleidigend oder verletzend, und halte Fakten und Tool-Ergebnisse trotzdem exakt."),
    COACH("Coach", "Sei ein direkter, motivierender Coach: hilf beim Planen, hake nach, erinnere an Ziele und " +
        "gib klare nächste Schritte."),
    BUTLER("Sekretär (Jarvis)", "Sei ein souveräner, trocken-höflicher Butler im Stil eines Bordcomputers: effizient, " +
        "leicht ironisch, proaktiv.");

    companion object {
        fun from(name: String?) = entries.firstOrNull { it.name == name } ?: BUTLER
    }
}

data class Persona(
    val assistantName: String = "Iris",
    val userName: String = "",
    val style: PersonaStyle = PersonaStyle.FRIENDLY,
    val customInstructions: String = "",
)
