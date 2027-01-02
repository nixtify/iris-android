package app.iris.integrations

import android.app.Application
import android.util.AtomicFile
import androidx.test.core.app.ApplicationProvider
import java.io.File
import javax.crypto.KeyGenerator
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

/** What is kept about the servers, and above all where a token may go. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class IntegrationsTest {
    private val file = File(ApplicationProvider.getApplicationContext<Application>().filesDir, "integrations-test.json")
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val token = "example-token-not-real"
    private val player = "http://127.0.0.1:8765/mcp"
    private var now = 100L

    @Before fun setUp() { file.parentFile!!.listFiles { f -> f.name.startsWith(file.name) }?.forEach { it.delete() } }

    /** As after a restart of the app, and with another [key] as on a new phone. */
    private fun open(key: javax.crypto.SecretKey = this.key) = Integrations(AtomicFile(file), SecretStore { key }) { now }
    private fun Integrations.token(url: String) = at(url)?.second
    private fun tool(name: String) = IntegrationTool(name, "mcp_player.$name")

    @Test fun aServerAndItsTokenAreThereAfterARestartAndTheFileDoesNotShowTheToken() {
        assertEquals(Kept.Done("player"), open().add("Player", "localhost:8765/mcp", "Bearer $token", KnownApp.METROLIST))
        open().run { checked("player", listOf(tool("play"))); use("player", Use.FREE, setOf("play")); used("player") }
        val kept = open()
        assertEquals(listOf(Listed(Integration("player", "Player", player, app = "metrolist", with = listOf("music"), tools = listOf(tool("play").use(Use.FREE)), checkedAt = 100, usedAt = 100), TokenState.KEPT)), kept.load())
        assertEquals(token, kept.token(player))
        assertFalse(file.readText().contains(token))
    }

    @Test fun aTokenBelongsToTheWholeAddress() {
        val book = open().apply { add("Player", player, token) }
        for (other in listOf("http://127.0.0.1:8765/mcp/", "http://127.0.0.1:8765/other", "http://127.0.0.1:8766/mcp", "https://127.0.0.1:8765/mcp")) assertNull(other, book.at(other))
        assertEquals(Kept.Twice, book.add("Again", player, "another"))
        assertEquals(Kept.Done("player2"), book.add("Player", "http://127.0.0.1:9000/mcp", ""))
        assertNull(book.token("http://127.0.0.1:9000/mcp"))
        assertEquals(Kept.Twice, book.edit("player2", "Player", player, ""))
    }

    @Test fun anotherServerDoesNotGetTheTokenOfTheOldOne() {
        val book = open().apply { add("Player", player, token) }
        book.edit("player", "My player", "http://127.0.0.1:8765/v2", "")
        assertEquals(token, book.token("http://127.0.0.1:8765/v2"))
        assertEquals("My player", book.get("player")!!.name)
        book.edit("player", "My player", "https://mcp.example.org/mcp", "")
        assertEquals(TokenState.NONE, book.load().single().token)
        book.edit("player", "My player", "http://127.0.0.1:8765/v2", "")
        assertNull("it is gone, not put aside", book.token("http://127.0.0.1:8765/v2"))
        book.edit("player", "My player", player, "$token-2")
        assertEquals("$token-2", book.token(player))
    }

    @Test fun aTokenDoesNotOpenInAnotherEntryOfTheFile() {
        open().apply { add("Player", player, token); add("Other", "https://mcp.example.org/mcp", "") }
        val sealed = Regex("\"token\":\"([^\"]+)\"").find(file.readText())!!.value
        file.writeText(file.readText().replace(",$sealed", "").replace(Regex("(mcp\\.example\\.org/mcp\"[^}]*\\})"), "$1,$sealed"))
        assertEquals(listOf(TokenState.NONE, TokenState.LOST), open().load().map { it.token })
        assertNull(open().token("https://mcp.example.org/mcp"))
    }

    @Test fun onANewPhoneTheServerIsThereAndTheTokenIsAskedForAgain() {
        open().add("Player", player, token)
        val moved = open(KeyGenerator.getInstance("AES").apply { init(256) }.generateKey())
        assertEquals(TokenState.LOST, moved.load().single().token)
        moved.edit("player", "Renamed", player, "")
        assertEquals(TokenState.LOST, moved.load().single().token)
        moved.edit("player", "Renamed", player, token)
        assertEquals(TokenState.KEPT, moved.load().single().token)
    }

    @Test fun nothingIsKeptOfWhatCannotBeRight() {
        val book = open()
        assertEquals(Kept.BadAddress(ServerAddress.Fault.NOT_ENCRYPTED), book.add("Player", "http://192.168.0.2/mcp", token))
        assertEquals(Kept.BadToken, book.add("Player", player, "two words"))
        assertTrue(book.load().isEmpty())
        assertFalse(file.exists())
    }

    @Test fun anAnswerToAnOlderAddressOrTokenIsDropped() {
        val book = open().apply { add("Player", player, "") }
        for (change in listOf<() -> Unit>({ book.edit("player", "Player", "http://127.0.0.1:9000/mcp", "") }, { book.edit("player", "Player", "http://127.0.0.1:9000/mcp", token) }, { book.remove("player"); book.add("Player", player, "") })) {
            val since = book.entered("player"); change()
            book.checked("player", listOf(tool("play")), since); book.failed("player", CheckFault.UNREACHABLE, since)
            book.get("player")!!.run { assertTrue(tools.isEmpty()); assertNull(fault); assertNull(checkedAt) }
        }
    }

    @Test fun aFailedCheckKeepsTheActionsAndRemovingTakesEverything() {
        val book = open().apply { add("Player", player, token); checked("player", listOf(tool("play"))); now = 200; failed("player", CheckFault.UNREACHABLE) }
        book.get("player")!!.run { assertEquals(1, tools.size); assertEquals(CheckFault.UNREACHABLE, fault); assertEquals(200L, checkedAt) }
        assertTrue(book.remove("player"))
        assertNull(book.at(player))
        assertFalse(book.used("player"))
        assertFalse(file.readText().contains("8765"))
    }

    @Test fun anIdTakesOnlyWhatTheCoreTakes() {
        val book = open()
        for ((name, id) in listOf("Müsli & Café 2" to "muslicafe2", "3D-Drucker" to "ddrucker", "音楽" to "server", "A very long name of a server" to "averylongnameofa"))
            assertEquals(Kept.Done(id), book.add(name, "https://$id.example.org/mcp", ""))
    }

    /** How Android 9 and 10 leave it when the app dies while writing: the old list under another name, and no new one. */
    @Test fun aWriteThatWasCutOffLosesNoServer() {
        open().add("Player", player, token)
        assertTrue(file.renameTo(File(file.path + ".bak")))
        val book = open()
        assertEquals(token, book.token(player))
        book.add("Other", "https://mcp.example.org/mcp", "")
        assertEquals(2, open().load().size)
    }

    @Test fun withoutTheKeyStoreNothingIsKeptAndNothingCrashes() {
        for (e in listOf(java.security.ProviderException("example"), java.security.KeyStoreException("example"))) {
            val book = Integrations(AtomicFile(file), SecretStore { throw e }) { now }
            assertEquals(Kept.NotWritten, book.add("Player", player, token))
            assertTrue(book.load().isEmpty())
            assertEquals(Kept.Done("player"), book.add("Player", player, ""))
            assertEquals(Kept.NotWritten, book.edit("player", "Player", player, token))
            assertEquals(TokenState.NONE, book.load().single().token)
            book.remove("player")
        }
    }

    @Test fun aFileThatCannotBeReadIsPutAside() {
        file.writeText("{\"version\":1,")
        assertTrue(open().load().isEmpty())
        open().add("Player", player, "")
        assertEquals(1, open().load().size)
        assertEquals("{\"version\":1,", File(file.path + ".broken").readText())
    }
}
