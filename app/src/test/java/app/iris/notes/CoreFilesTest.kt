package app.iris.notes

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import java.io.File

class CoreFilesTest : StringSpec({
    /** The notes have one owner. A second hand on its files would not know its locks, its undo or its versions. */
    "only the bridge to the core knows where the core keeps its files" {
        val sources = File("src/main/java").walk().filter { it.extension == "kt" }.toList()
        check(sources.size > 100) { "looked in the wrong place" }
        sources.filter { file -> file.name != "CoreWorkspace.kt" && !file.path.contains("uniffi") && Regex("""workspace\.db|filesDir, ?"core""").containsMatchIn(file.readText()) }.map { it.path }.shouldBeEmpty()
    }
})
