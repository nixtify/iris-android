package app.iris.notes

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import uniffi.iris_ffi.Workspace
import uniffi.iris_ffi.WorkspaceListener

/** Run on a device: what a hundred additions to a long note cost there. In a place of its own, no note of the user is touched. */
@RunWith(AndroidJUnit4::class)
class NoteSizeDeviceTest {
    @Test fun aLongNoteThatGrowsOften() {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "note-size").apply { deleteRecursively(); mkdirs() }
        try {
            val workspace = Workspace.open(dir.path, object : WorkspaceListener { override fun changed(tables: List<String>) = Unit })
            fun apply(what: JSONObject) = JSONObject(workspace.apply(JSONObject().put("changes", JSONArray(listOf(what))).toString())).also { check(it.getBoolean("ok")) { it.toString() } }
            var text = "Ein Satz mit Wörtern, wie er in einer Notiz steht. ".repeat(1000)
            val id = apply(JSONObject().put("do", "note.create").put("folder_id", JSONObject.NULL).put("title", "Lang").put("body", text)).getJSONArray("ids").getString(0)
            val times = List(100) { i ->
                text += "\nZeile $i"
                val start = System.nanoTime()
                apply(JSONObject().put("do", "note.update").put("id", id).put("body", text))
                (System.nanoTime() - start) / 1_000_000
            }
            val size = dir.walk().filter { it.isFile }.sumOf { it.length() } / 1024
            Log.i("NoteSize", "100 additions: ${times.sum()} ms, the slowest ${times.max()} ms, $size KB")
            assertTrue("$size KB", size < 20 * 1024)
        } finally { dir.deleteRecursively() }
    }
}
