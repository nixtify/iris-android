package app.iris.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.iris_ffi.Workspace
import uniffi.iris_ffi.WorkspaceException
import uniffi.iris_ffi.WorkspaceListener

/** The core's notes through the generated bindings: they open, tell what changed, and go back. What they do is tested in the core. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WorkspaceBindingTest {
    @get:Rule val dir = TemporaryFolder()
    private val heard = mutableListOf<List<String>>()

    private fun open(path: String = dir.root.path) = Workspace.open(path, object : WorkspaceListener {
        override fun changed(tables: List<String>) { heard += tables }
    })

    private fun ok(answer: String) = JSONObject(answer).also { assertTrue(answer, it.getBoolean("ok")) }

    private fun titles(workspace: Workspace): List<String> {
        val notes = ok(workspace.query("""{"get":"notes"}""")).getJSONArray("notes")
        return (0 until notes.length()).map { notes.getJSONObject(it).getString("title") }
    }

    @Test fun aNoteIsKeptToldAndTakenBack() {
        val change = JSONObject().put("do", "note.create").put("folder_id", JSONObject.NULL).put("body", "Milch\nholen")
        val made = open().use { workspace ->
            ok(workspace.apply(JSONObject().put("changes", JSONArray().put(change)).toString()))
        }
        assertEquals(listOf(listOf("note")), heard)
        open().use { workspace ->
            assertEquals(listOf("Milch"), titles(workspace))
            assertEquals(true, ok(workspace.undo(made.getString("step"))).getBoolean("changed"))
            assertEquals(emptyList<String>(), titles(workspace))
        }
    }

    @Test fun aDirectoryThatCannotBeOneIsAnErrorAndNoCrash() {
        val file = dir.newFile("notes").path
        val error = assertThrows(WorkspaceException.Failed::class.java) { open(file) }
        assertEquals("failed", error.code)
    }

    /** NOTICE.md and Settings, Open source licenses name this version. */
    @Test fun theSqliteIsTheOneThatIsNamedInTheLicences() =
        open().use { assertEquals("3.46.0", ok(it.query("""{"get":"about"}""")).getString("sqlite")) }
}
