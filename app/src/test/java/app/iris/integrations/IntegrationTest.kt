package app.iris.integrations

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json

class IntegrationTest : StringSpec({
    fun tool(name: String, says: String = name, destructive: Boolean? = null) =
        IntegrationTool(name, "mcp_player.$name", destructive = destructive, definition = Json.parseToJsonElement("""{"name":"$name","description":"$says"}"""))
    fun player(vararg tools: IntegrationTool) = Integration("player", "Player", "http://127.0.0.1:8765/mcp", tools = tools.toList())
    fun Integration.of(name: String) = tools.first { it.name == name }.let { it.use to it.changed }

    "what the user decided stays as long as the action stays the same" {
        val before = player(tool("play").use(Use.FREE), tool("stop").use(Use.OFF), tool("gone").use(Use.FREE))
        val now = before.checked(listOf(tool("stop"), tool("play"), tool("new")), 5)
        now.of("play") shouldBe (Use.FREE to false)
        now.of("stop") shouldBe (Use.OFF to false)
        now.of("new") shouldBe (Use.ASK to false)
        now.tools.map { it.name } shouldBe listOf("stop", "play", "new")
        now.checkedAt shouldBe 5
    }
    "an action that the server changed is asked about again, and says so until the user decides" {
        val changed = player(tool("play").use(Use.FREE), tool("find"), tool("stop").use(Use.OFF)).checked(listOf(tool("play", "deletes everything"), tool("find", "x"), tool("stop", "x")), 1)
        changed.of("play") shouldBe (Use.ASK to true)
        changed.of("find") shouldBe (Use.ASK to false)
        changed.of("stop") shouldBe (Use.OFF to false)
        val again = changed.checked(listOf(tool("play", "deletes everything")), 2)
        again.of("play") shouldBe (Use.ASK to true)
        again.use(Use.FREE, setOf("play")).of("play") shouldBe (Use.FREE to false)
    }
    "what was off is still off when it comes back" {
        val off = player(tool("play").use(Use.OFF), tool("find").use(Use.FREE))
        val back = off.checked(emptyList(), 1).checked(emptyList(), 2).checked(listOf(tool("play"), tool("find")), 3)
        back.of("play") shouldBe (Use.OFF to false)
        back.of("find") shouldBe (Use.ASK to false)
        back.goneOff shouldBe emptySet()
    }
    "the order of the keys is no change" {
        val a = tool("play").copy(definition = Json.parseToJsonElement("""{"a":1,"b":{"c":2,"d":3}}""")).use(Use.FREE)
        player(a).checked(listOf(a.copy(definition = Json.parseToJsonElement("""{"b":{"d":3,"c":2},"a":1}"""))), 1).of("play") shouldBe (Use.FREE to false)
    }
    "what deletes never goes without a question" {
        player(tool("drop", destructive = true)).use(Use.FREE, setOf("drop")).of("drop") shouldBe (Use.ASK to false)
        player(tool("drop").use(Use.FREE)).checked(listOf(tool("drop", destructive = true)), 1).of("drop") shouldBe (Use.ASK to true)
    }
    "another server starts without the actions of the old one" {
        val used = player(tool("play").use(Use.FREE)).copy(checkedAt = 1, usedAt = 2, fault = CheckFault.UNREACHABLE)
        used.movedTo("http://127.0.0.1:8765/other").run { tools.size shouldBe 1; fault shouldBe null }
        used.movedTo("http://127.0.0.1:9000/mcp").run { tools shouldBe emptyList(); usedAt shouldBe null }
    }
    "an app Iris knows starts with what it needs, also when it learns something new, and keeps what the user switched on" {
        val first = player().copy(app = "metrolist").checked(listOf(tool("play"), tool("clear_queue")), 1)
        first.of("play") shouldBe (Use.ASK to false)
        first.of("clear_queue") shouldBe (Use.OFF to false)
        val later = first.use(Use.ASK, setOf("clear_queue")).checked(listOf(tool("play"), tool("clear_queue"), tool("brand_new")), 2)
        later.of("clear_queue") shouldBe (Use.ASK to false)
        later.of("brand_new") shouldBe (Use.OFF to false)
    }
    "on another computer it is no longer the app Iris knows, on another port it is" {
        val known = player().copy(app = "metrolist", with = listOf("music"))
        known.movedTo("http://127.0.0.1:9000/mcp").run { app shouldBe "metrolist"; with shouldBe listOf("music") }
        known.movedTo("https://mcp.example.org/mcp").run { app shouldBe null; with shouldBe emptyList() }
    }
})
