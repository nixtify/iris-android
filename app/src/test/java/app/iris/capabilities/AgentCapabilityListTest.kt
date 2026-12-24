package app.iris.capabilities

import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.HostActions
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app and the core's modules agree on what the phone carries out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentCapabilityListTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()

    /** The actions with `exec = "host"` in the core's modules, with their risk. */
    private val risks: Map<String, String> = File("../core/modules").walk().filter { it.name == "module.toml" }.flatMap { file ->
        fun String.field(name: String) = Regex("(?m)^$name\\s*=\\s*\"([a-z_.]+)\"").find(this)?.groupValues?.get(1)
        file.readText().split(Regex("(?m)^\\[\\[action]]")).drop(1).filter { it.field("exec") == "host" }.map { it.field("id")!! to it.field("risk")!! }
    }.toMap()
    private val core: Set<String> = risks.keys

    @Test fun everyPhoneActionOfTheCoreHasACapabilityOrIsStillForwarded() {
        assertTrue("read ${core.size} actions from the core", core.size >= 39)
        val here = Capabilities.of(context).actions
        assertEquals("carried out twice", emptySet<String>(), here intersect STILL_FORWARDED)
        assertEquals("without a capability: add one, do not extend the list", emptySet<String>(), core - here - STILL_FORWARDED)
        assertEquals("unknown to the core", emptySet<String>(), (here + STILL_FORWARDED) - core)
    }

    @Test fun theListIsWhatIsReallyForwarded() = assertEquals(STILL_FORWARDED.toSortedSet(), HostActions(context).forwarded.toSortedSet())

    /** A lookup ends when the user ends the turn, everything else is finished first. Only listening to a song stops at once too. */
    @Test fun whatOnlyReadsEndsWithTheTurnAndNothingElseDoes() {
        val capabilities = Capabilities.of(context)
        assertEquals(capabilities.actions.associateWith { risks[it] == "read" || it == "song.recognize" }, capabilities.actions.associateWith(capabilities::endsWithTurn))
    }

    private companion object {
        /**
         * What had no capability when the registry came (0.3). It only gets shorter: a new action of the core gets a capability, and whoever
         * moves an action deletes its line here. With the last one (0.4c) the list goes, and the forwarding with it.
         */
        val STILL_FORWARDED = setOf(
            // 0.4a
            "school.next_lesson",
            "school.timetable",
            "school.homework",
            "school.exams",
            "school.cancelled",
            "school.messages",
            "calendar.show",
            "calendar.next",
            "task.show",
            "day.overview",

            // 0.4b
            "weather.show",
            "weather.forecast",
            "weather.hourly",
            "music.control",
            "song.recognize",
            "lyrics.show",
            "navigation.start",
            "call.start",
            "settings.open",
            "settings.state",
            "favorite.list",
            "favorite.run",
            "joke.tell",

            // 0.4c
            "anime.airing",
            "anime.next",
            "anime.behind",
            "anime.changes",
            "anime.info",
            "anime.progress",
            "anime.status",
            "anime.refresh",
            "memory.remember",
            "memory.recall",
            "memory.forget",
            "research.ask",
        )
    }
}
