package app.iris.local

import android.app.Application
import app.iris.core.CoreBridge
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How a sequence of timers moves, against the cases the core is tested with too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TimerSequenceTest {
    private val shared = JSONObject(File("../core/specs/timer_sequence.json").readText())

    private fun timer(fields: JSONObject): LocalEntry {
        val o = JSONObject(fields.toString()).put("id", "t").put("kind", "TIMER").put("title", "Kochen").put("created_at", 1).put("zone", "Europe/Berlin")
        // built like an entry of the core, which leaves out what is not set
        return CoreBridge.entryOf(o).copy(atTime = "").also { assertTrue("no sequence: $fields", it.sequence != null) }
    }

    private fun JSONArray.objects() = List(length(), ::getJSONObject)

    /** Does what the case says and names what came of it, in the words of the file. */
    private fun carryOut(entry: LocalEntry, case: JSONObject): Pair<String, LocalEntry> {
        val now = case.getLong("now")
        fun changed(to: LocalEntry?) = (if (to == null) "unchanged" else "changed") to (to ?: entry)
        return when (val what = case.getString("do")) {
            "ring" -> entry.caughtUp(now).let { it.moved.name.lowercase() to it.entry }
            "pause" -> changed(entry.pausedAt(now))
            "resume" -> changed(entry.resumedAt(now))
            "skip" -> entry.skipped(now)?.let { "changed" to it } ?: ("ended" to entry)
            "extend" -> changed(entry.extended(case.getLong("more_ms"), now))
            "restart" -> changed(entry.fromTheTop(now))
            else -> error("unknown: $what")
        }
    }

    @Test fun theCasesSharedWithTheCore() {
        val cases = shared.getJSONArray("cases").objects()
        assertTrue(cases.size > 30)
        for (case in cases) {
            val (result, after) = carryOut(timer(case.getJSONObject("timer")), case)
            assertEquals(case.getString("name"), case.getString("result") to timer(case.getJSONObject("after")), result to after)
            // asked twice at the same time nothing more happens, so no step is signalled twice
            if (case.getString("do") == "ring" && result != "ended") assertEquals(Moved.NOT, after.caughtUp(case.getLong("now")).moved)
        }
    }

    @Test fun whatIsNoSequenceLeavesAPlainTimer() {
        val broken = shared.getJSONArray("unreadable")
        assertTrue(broken.length() > 5)
        for (i in 0 until broken.length()) {
            val o = JSONObject().put("id", "t").put("kind", "TIMER").put("title", "Kochen").put("due_at", 5000).put("duration_ms", 600_000).put("sequence", broken.get(i))
            val entry = CoreBridge.entryOf(o)
            assertNull("${broken.get(i)}", entry.sequence)
            assertEquals(5000L to 600_000L, entry.dueAt to entry.durationMs)
        }
        assertNull(TimerSequence.of("{\"steps\": ["))
    }

    @Test fun crossesToTheCoreAndBackUnchanged() {
        for (case in shared.getJSONArray("cases").objects()) {
            val entry = timer(case.getJSONObject("after"))
            assertEquals(entry, CoreBridge.entryOf(CoreBridge.json(entry)).copy(atTime = ""))
        }
        assertTrue("a plain timer looks as before", !CoreBridge.json(LocalEntry(kind = EntryKind.TIMER, title = "Tee")).has("sequence"))
    }
}
