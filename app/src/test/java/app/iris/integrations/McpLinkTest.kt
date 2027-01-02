package app.iris.integrations

import android.app.Application
import android.util.AtomicFile
import androidx.test.core.app.ApplicationProvider
import app.iris.integrations.FakeMcp.Action
import java.io.File
import java.util.concurrent.CountDownLatch
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.provider.SecretStore

/** What the core is told and what of its answers is kept, by the words the two agreed on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class McpLinkTest {
    private val file = File(ApplicationProvider.getApplicationContext<Application>().filesDir, "mcp-link-test.json")
    private val book = Integrations(AtomicFile(file), SecretStore { SecretKeySpec(ByteArray(32), "AES") }) { 7 }
    private val core = FakeMcp()
    private val link = McpLink(book, core)
    private val url = "http://127.0.0.1:8765/mcp"

    @Before fun setUp() { file.delete() }
    private fun add() { book.add("Player", url, "example-token") }
    private fun uses() = book.get("player")!!.tools.associate { it.name to it.use }

    @Test fun aCheckBringsTheActionsAndOffersThem() {
        add(); core.answer = FakeMcp.found("player", Action("play", readOnly = false), Action("drop", destructive = true), Action("find", "Find a song", readOnly = true))
        assertNull(link.check("player"))
        assertEquals("""{"id":"player","url":"$url"}""", core.checked.single().toString().replace("\\/", "/"))
        val found = book.get("player")!!
        assertEquals(listOf("play", "drop", "find"), found.tools.map { it.name })
        assertEquals(listOf("play", "drop", "Find a song"), found.tools.map { it.label })
        assertEquals("mcp_player.play", found.tools.first().action)
        assertEquals(listOf(false, null, true), found.tools.map { it.readOnly })
        assertEquals(mapOf("play" to "ask", "drop" to "ask", "find" to "ask"), core.offer("player"))
        val offer = core.offered.last().getJSONObject(0)
        assertEquals("[]", offer.getJSONArray("with").toString())
        assertEquals("object", offer.getJSONArray("tools").getJSONObject(0).getJSONObject("definition").getJSONObject("inputSchema").getString("type"))
        assertFalse("a token never reaches the core", (core.checked.toString() + core.offered).contains("example-token"))
    }

    @Test fun anAppIrisKnowsStartsWithWhatMattersAndGoesAlongWithItsModule() {
        book.add("Metrolist", url, "example-token", KnownApp.METROLIST); core.answer = FakeMcp.found("metrolist", Action("play"), Action("clear_queue")); link.check("metrolist")
        assertEquals(mapOf("play" to "ask"), core.offer("metrolist"))
        assertEquals("""["music"]""", core.offered.last().getJSONObject(0).getJSONArray("with").toString())
    }

    @Test fun onlyWhatIsOnIsOffered() {
        add(); core.answer = FakeMcp.found("player", Action("play"), Action("find")); link.check("player")
        book.use("player", Use.OFF, setOf("play")); book.use("player", Use.FREE, setOf("find")); link.offer()
        assertEquals(mapOf("find" to "free"), core.offer("player"))
        book.switch("player", false); link.offer()
        assertNull(core.offer("player"))
    }

    @Test fun whatFindsNoRoomIsKnownByServer() {
        add(); core.answer = FakeMcp.found("player", Action("play"), Action("find")); core.noRoom = listOf("player" to "find")
        link.check("player")
        assertEquals(mapOf("player" to setOf("find")), link.noRoom.value)
        core.noRoom = emptyList(); link.offer()
        assertTrue(link.noRoom.value.isEmpty())
    }

    @Test fun everyWayToFailHasItsReason() {
        add()
        for (fault in CheckFault.entries) { core.answer = FakeMcp.fault(fault.code); assertEquals(fault, link.check("player")); assertEquals(fault, book.get("player")!!.fault) }
        for (answer in listOf("", "null", "[]", "not json", "{}", """{"ok":false}""", FakeMcp.fault("a_new_one"), """{"ok":true,"tools":[{"title":"no name"}]}""")) { core.answer = answer; assertEquals(answer, CheckFault.OTHER, link.check("player")) }
        core.answer = FakeMcp.found("player"); assertNull(link.check("player")); assertNull(book.get("player")!!.fault)
    }

    @Test fun whatTheUserDecidesDuringACheckStays() {
        add(); core.answer = FakeMcp.found("player", Action("play"), Action("find")); link.check("player")
        val hold = CountDownLatch(1); core.hold = hold
        val check = thread { link.check("player") }
        while (core.checked.size < 2) Thread.sleep(5)
        book.use("player", Use.FREE, setOf("play")); book.switch("player", false)
        hold.countDown(); check.join()
        assertEquals(mapOf("play" to Use.FREE, "find" to Use.ASK), uses())
        assertFalse(book.get("player")!!.on)
    }

    @Test fun aServerRemovedDuringACheckDoesNotComeBack() {
        add(); core.answer = FakeMcp.found("player", Action("play")); val hold = CountDownLatch(1); core.hold = hold
        val check = thread { link.check("player") }
        while (core.checked.isEmpty()) Thread.sleep(5)
        book.remove("player"); hold.countDown(); check.join()
        assertTrue(book.load().isEmpty())
        assertEquals(0, core.offered.last().length())
    }
}
