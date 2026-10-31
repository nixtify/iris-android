package org.stypox.dicio.iris.core

import android.content.Context
import org.stypox.dicio.iris.agent.PersonaPack
import java.io.File

/** Imported personality packs, one JSON file each in app-private storage. */
class PersonaStore(context: Context) {
    private val dir = File(context.filesDir, "iris-personas").apply { mkdirs() }

    fun all(): List<PersonaPack> = (dir.listFiles { f -> f.extension == "json" } ?: emptyArray()).sortedBy { it.name }
        .mapNotNull { f -> (PersonaPack.parse(f.readText()) as? PersonaPack.Parsed.Ok)?.pack }

    fun find(id: String?): PersonaPack? = id?.let { i -> all().firstOrNull { it.id == i } }

    /** Saves a validated pack; an existing pack with the same id is replaced. */
    fun save(pack: PersonaPack) { File(dir, "${pack.id}.json").writeText(pack.toJson().toString(2)) }

    fun delete(id: String) { File(dir, "$id.json").delete() }
}
