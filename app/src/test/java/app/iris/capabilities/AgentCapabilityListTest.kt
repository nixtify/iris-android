package app.iris.capabilities

import androidx.test.core.app.ApplicationProvider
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

    @Test fun everyPhoneActionOfTheCoreHasACapability() {
        assertTrue("read ${core.size} actions from the core", core.size >= 39)
        val here = Capabilities.of(context).actions
        assertEquals("without a capability", emptySet<String>(), core - here)
        assertEquals("unknown to the core", emptySet<String>(), here - core)
    }

    /** A lookup ends when the user ends the turn, everything else is finished first. Only listening to a song stops at once too. */
    @Test fun whatOnlyReadsEndsWithTheTurnAndNothingElseDoes() {
        val capabilities = Capabilities.of(context)
        assertEquals(capabilities.actions.associateWith { risks[it] == "read" || it == "song.recognize" }, capabilities.actions.associateWith(capabilities::endsWithTurn))
    }

    /** The core counts these when the model calls them, and the app reports them when it answers without it: "undo" means the same in both. */
    @Test fun whatDoesMoreThanReadCountsForUndo() {
        val capabilities = Capabilities.of(context)
        assertEquals(capabilities.actions.associateWith { risks[it] != "read" }, capabilities.actions.associateWith(capabilities::acts))
    }
}
