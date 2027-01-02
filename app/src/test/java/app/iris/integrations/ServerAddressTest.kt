package app.iris.integrations

import app.iris.integrations.ServerAddress.Fault
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class ServerAddressTest : StringSpec({
    fun fine(typed: String) = (ServerAddress.read(typed) as? ServerAddress.Fine)?.url
    fun fault(typed: String) = (ServerAddress.read(typed) as? ServerAddress.Faulty)?.fault

    "an address is written one way, however it was typed" {
        fine(" http://127.0.0.1:8765/mcp ") shouldBe "http://127.0.0.1:8765/mcp"
        fine("http://localhost:8765/mcp") shouldBe "http://127.0.0.1:8765/mcp"
        fine("127.0.0.1:8765/mcp") shouldBe "http://127.0.0.1:8765/mcp"
        fine("HTTPS://MCP.example.org:443/a") shouldBe "https://mcp.example.org/a"
        fine("mcp.example.org/a") shouldBe "https://mcp.example.org/a"
    }
    "plain http is for this phone only" {
        listOf("http://mcp.example.org/mcp", "http://192.168.0.2:8765/mcp", "http://10.0.0.1/mcp", "http://127.0.0.1.example.org/mcp", "http://127.0.0.2/mcp", "http://[::1]:8765/mcp", "http://0.0.0.0/mcp")
            .forEach { fault(it) shouldBe Fault.NOT_ENCRYPTED }
    }
    "Android lets nothing but this phone be reached unencrypted" {
        val config = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(java.io.File("src/main/res/xml/network_security_config.xml")).documentElement
        fun all(tag: String) = config.getElementsByTagName(tag).let { found -> (0 until found.length).map { found.item(it) as org.w3c.dom.Element } }
        all("domain").map { it.textContent.trim() to it.getAttribute("includeSubdomains") } shouldBe listOf(ServerAddress.LOOPBACK to "false")
        all("base-config").single().getAttribute("cleartextTrafficPermitted") shouldBe "false"
    }
    "nothing secret stands in an address" {
        listOf("https://alex:secret@mcp.example.org/a", "https://mcp.example.org/a?key=secret", "https://mcp.example.org/a#key", "http://127.0.0.1@example.org/mcp").forEach { fault(it) shouldBe Fault.EXTRAS }
    }
    "what is no address is said" { listOf("", "  ", "my server", "ftp://example.org/a", "https://").forEach { fault(it) shouldBe Fault.NO_ADDRESS } }
    "another port or scheme is another server, another path is not" {
        ServerAddress.sameServer("http://127.0.0.1:8765/mcp", "http://127.0.0.1:8765/other") shouldBe true
        ServerAddress.sameServer("http://127.0.0.1:8765/mcp", "http://127.0.0.1:8766/mcp") shouldBe false
        ServerAddress.sameServer("https://127.0.0.1:8765/mcp", "http://127.0.0.1:8765/mcp") shouldBe false
    }
    "a token is taken the way it was copied" {
        readToken(" abc-123 \n") shouldBe "abc-123"
        readToken("Bearer abc-123") shouldBe "abc-123"
        listOf("", "Bearer ", "two words", "schlüssel", "a\nb").forEach { readToken(it) shouldBe null }
    }
})
