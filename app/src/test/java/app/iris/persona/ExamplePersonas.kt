package app.iris.persona

import org.json.JSONArray
import org.json.JSONObject

/** Invented characters in the JSON of the core's `personas`, so that a test can bring what no shipped character has. */
internal object ExamplePersonas {
    fun step(label: String, about: String = "$label heißt $label.", example: String? = null, text: String = "Sprich $label.") =
        JSONObject().put("label", label).put("about", about).put("text", text).apply { example?.let { put("example", it) } }

    fun dial(id: String, label: String, default: Int, vararg steps: JSONObject) =
        JSONObject().put("id", id).put("label", label).put("default", default).put("steps", JSONArray(steps.toList()))

    fun persona(id: String, name: String, vararg dials: JSONObject, address: String = "informal", tokens: Int = 321) = JSONObject()
        .put("id", id).put("name", name).put("address", address).put("text", "Du bist $name.").put("tokens_max", tokens).put("dials", JSONArray(dials.toList()))

    /** The first of [all] is the standard. */
    fun of(vararg all: JSONObject): Personas = Personas.parse(
        JSONObject().put("standard", all.first().getString("id")).put("addresses", JSONObject().put("informal", "Sag Du.").put("formal", "Sag Sie.")).put("personas", JSONArray(all.toList())).toString(),
    )

    val speed = dial("speed", "Tempo", 1, step("Ruhig", "Spricht langsam."), step("Munter", "Kurze Sätze, viel Schwung.", "Halb sieben, Wecker sitzt, los geht's!"), step("Flott", "Höchstens zwei Sätze."))
    val warmth = dial("warmth", "Wärme", 0, step("Kühl", "Hält Abstand."), step("Herzlich", "Fragt nach, wenn du von dir erzählst.", "Schön, dass es geklappt hat. Wie war die Stimmung?"))

    /** One slider. */
    val juno = persona("juno", "Juno", speed)

    /** As many sliders as a character may bring, with two to five steps. */
    val mara = persona(
        "mara", "Mara", speed, warmth,
        dial("candour", "Direktheit", 1, step("Behutsam"), step("Offen", "Sagt klar, was nicht geht, und bleibt nett dabei."), step("Unverblümt")),
        dial("curiosity", "Neugier", 0, step("Zurückhaltend", "Fragt nur, wenn ihr etwas fehlt.", text = ""), step("Neugierig")),
        dial("jokes", "Wortspiele", 1, step("Aus"), step("Albern", "Wortspiele, wo es nur geht.", "Der Regen kommt um 14 Uhr. Das ist ja wohl die Höhe, also die Tropfhöhe.")),
        dial("jargon", "Fachsprache", 0, step("Alltagssprache"), step("Schlicht"), step("Gemischt"), step("Genau"), step("Fachlich")),
        address = "formal",
    )

    /** No slider at all. */
    val plain = persona("plain", "Odo")

    /** Every text as long as the core allows: 24, 100 and 120 characters. */
    val limits = persona("limits", "Juno", dial("limit", "Gefühlvolle Ausdrucksart", 1, step("Kurz", "Kurz."), step("Eher recht zurückhaltend",
        "Hält sich mit Gefühlen zurück und sagt in jeder Lage nur genau das, was du wirklich gerade brauchst.",
        "Dein Zahnarzttermin ist am Dienstag um 15 Uhr. Davor endet um 14 Uhr dein Kurs, dir bleibt also eine Stunde für den Weg.")))
}
