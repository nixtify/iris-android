package app.iris.persona

import android.content.Context
import java.io.File
import org.json.JSONObject

/** Files of invented characters as somebody would import them, and the storage of the app around them. */
internal object ImportedExamples {
    /** Juno in German and English, with one slider of [steps]. */
    fun juno(id: String = "juno", name: String = "Juno", german: String = "Du bist $name, eine muntere Assistentin.", steps: List<String> = listOf("Ruhig", "Munter", "Flott"), default: Int = 1) = """
        id = "$id"
        name = "$name"
        address = "informal"
        languages = ["de", "en"]
        [text]
        de = "$german"
        en = "You are $name, a lively assistant."
        [[dial]]
        id = "tempo"
        default = $default
        label = { de = "Tempo", en = "Pace" }
    """.trimIndent() + steps.joinToString("") { "\n" + """
        [[dial.step]]
        label = { de = "$it", en = "Step $it" }
        about = { de = "$it, von Anfang bis Ende.", en = "$it all the way." }
        text = { de = "Du sprichst $it.", en = "You speak $it." }
    """.trimIndent() } + "\nexample = { de = \"Halb sieben, Wecker sitzt, los geht's!\", en = \"Off we go!\" }\n"

    fun keep(context: Context, source: String) = ImportedPersonas.keep(context, ImportedPersonas.check(source) as PersonaCheck.Fine, source)

    /** The core of a later version no longer takes the stored character [id]. */
    fun spoil(context: Context, id: String) {
        val file = File(context.filesDir, "characters/$id.json")
        val stored = JSONObject(file.readText())
        file.writeText(stored.put("source", stored.getString("source").replace("address = \"informal\"", "address = \"royal\"")).toString())
        ImportedPersonas.restart()
    }

    /** The core belongs to all tests of the process. */
    fun clear(context: Context) {
        context.getSharedPreferences("iris-persona", Context.MODE_PRIVATE).edit().clear().commit()
        File(context.filesDir, "characters").deleteRecursively()
        ImportedPersonas.restart(); ImportedPersonas.ready(context)
    }
}
