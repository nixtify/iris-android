package app.iris.persona

import android.content.Context
import android.util.AtomicFile
import androidx.annotation.VisibleForTesting
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** An imported character as the app keeps it: its file, and the name to show when the core no longer takes it. */
data class StoredPersona(val id: String, val name: String, val source: String)

/** An imported character the core does not take, for example since an update, and why. */
data class BrokenPersona(val stored: StoredPersona, val faults: List<PersonaFault>)

/** What the core says about the text of a character. */
sealed interface PersonaCheck {
    /** The character in every language it has ([languages], by code): what it says in one may be nothing like what it says in another. */
    data class Fine(val id: String, val languages: Map<String, Persona>) : PersonaCheck {
        val name: String get() = languages.values.first().name
        val tokensMax: Int get() = languages.values.maxOf { it.tokensMax }
    }
    data class Faulty(val faults: List<PersonaFault>) : PersonaCheck
}

/**
 * The characters the user imported (iris-core personas/README.md, "Importing"). Their files are private to the app, one per character, and
 * the core gets them from here: before the first request that may need one ([ready]) and after every change. Nothing here is for the main
 * thread.
 */
object ImportedPersonas {
    /** As many as the core takes (`max_packs`). */
    const val MAX = 20
    private const val DIRECTORY = "characters"
    private const val ENDING = ".json"

    /** What the core did not take when it was given the files last; null as long as it was given none in this process. */
    private var broken: List<BrokenPersona>? = null

    /** Checks the text of a character; nothing is kept. */
    fun check(source: String): PersonaCheck = parse(uniffi.iris_ffi.personaCheck(source))

    /** Gives the core the characters once per start of the app. Returns those it does not take. */
    @Synchronized
    fun ready(context: Context): List<BrokenPersona> = broken ?: load(context)

    fun all(context: Context): List<StoredPersona> =
        directory(context).listFiles { file -> file.name.endsWith(ENDING) }.orEmpty().sortedBy { it.name }.map(::read)

    fun get(context: Context, id: String): StoredPersona? = all(context).firstOrNull { it.id == id }

    /** Keeps the checked [character] with its file [source], in place of the one with the same id. */
    @Synchronized
    fun keep(context: Context, character: PersonaCheck.Fine, source: String) {
        val before = get(context, character.id)?.let { check(it.source) as? PersonaCheck.Fine }
        write(file(context, character.id), JSONObject().put("id", character.id).put("name", character.name).put("source", source).toString())
        PersonaChoice.replaced(context, before?.languages?.values?.first(), character.languages.values.first())
        load(context)
    }

    @Synchronized
    fun delete(context: Context, id: String) {
        file(context, id).delete()
        load(context)
        PersonaChoice.forget(context, id, Personas.load(context, "").standard)
    }

    /** The app starts anew: the core has to be given the characters again. */
    @VisibleForTesting
    @Synchronized
    internal fun restart() { broken = null }

    private fun load(context: Context): List<BrokenPersona> {
        val stored = all(context)
        val answers = JSONArray(uniffi.iris_ffi.personasLoad(stored.map { it.source })).map { it }
        return stored.zip(answers).mapNotNull { (one, answer) -> answer.optJSONArray("faults")?.let { BrokenPersona(one, it.map(PersonaFault::parse)) } }.also { broken = it }
    }

    internal fun parse(text: String): PersonaCheck {
        val json = JSONObject(text)
        json.optJSONArray("faults")?.let { return PersonaCheck.Faulty(it.map(PersonaFault::parse)) }
        val languages = json.getJSONObject("languages")
        return PersonaCheck.Fine(json.getString("id"), languages.keys().asSequence().associateWith { Personas.persona(languages.getJSONObject(it)) })
    }

    private fun directory(context: Context) = File(context.applicationContext.filesDir, DIRECTORY)

    /** An id has only letters, digits and dashes, the core sees to that. */
    private fun file(context: Context, id: String) = File(directory(context), id + ENDING)

    /** Through a file beside it, so that an interruption leaves the old one whole. */
    private fun write(file: File, text: String) {
        file.parentFile!!.mkdirs()
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try { out.write(text.encodeToByteArray()); atomic.finishWrite(out) } catch (e: IOException) { atomic.failWrite(out); throw e }
    }

    /** A file that cannot be read stays in the list with what is known of it, so that the user can delete it. */
    private fun read(file: File): StoredPersona = file.name.removeSuffix(ENDING).let { id ->
        try {
            JSONObject(AtomicFile(file).readFully().decodeToString()).let { StoredPersona(id, it.getString("name"), it.getString("source")) }
        } catch (_: JSONException) { StoredPersona(id, id, "") } catch (_: IOException) { StoredPersona(id, id, "") }
    }
}
