package org.stypox.dicio.iris.agent

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain as listShouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.time.ZoneId
import java.time.ZonedDateTime

/** Scripted raw model output; runs through the real text-protocol parsing and stream gating. */
private class FakeLlm(private val replies: ArrayDeque<String>) : TextProtocolBackend() {
    val prompts = ArrayList<List<ChatMessage>>()
    override val label = "fake"
    override val isCloud = false
    override val template = ChatTemplate.CHATML
    override suspend fun rawGenerate(messages: List<ChatMessage>, onChunk: (String) -> Unit): String {
        prompts.add(messages)
        val r = replies.removeFirst()
        r.chunked(3).forEach(onChunk) // simulate token streaming
        return r
    }
}

private class WeatherTool(var result: ToolResult) : Tool {
    var calls = 0
    override val name = "get_weather"
    override val description = "Aktuelles Wetter"
    override val params = listOf(ToolParam("city", ParamType.STRING, "Stadt", required = false))
    override val keywords = listOf("wetter")
    override suspend fun execute(args: JSONObject): ToolResult { calls++; return result }
}

private class AlarmTool : Tool {
    override val name = "set_alarm"
    override val description = "Wecker"
    override val params = listOf(
        ToolParam("hour", ParamType.INT, "Stunde", min = 0, max = 23),
        ToolParam("minute", ParamType.INT, "Minute", min = 0, max = 59),
    )
    override val changesState = true
    override val keywords = listOf("wecker", "weck")
    // same rule as the production tool (see the test "the production alarm and timer tools ..." below)
    override fun precheck(userText: String) =
        if (SpokenNumbers.containsNumber(userText)) null else "Der Nutzer hat keine Uhrzeit genannt. Frage ihn, für wann der Wecker sein soll."
    var last: JSONObject? = null
    override suspend fun execute(args: JSONObject): ToolResult { last = args; return ToolResult(true, "Wecker ${args.getInt("hour")}:${args.getInt("minute")} gesetzt") }
}

private class Sink : AgentListener {
    val spoken = ArrayList<String>()
    override fun onSpeakable(sentence: String) { spoken.add(sentence) }
}

private fun agent(llm: LlmBackend, vararg tools: Tool, persona: Persona = Persona()) = Agent(
    backend = { llm }, registry = ToolRegistry(tools.toList()), persona = { persona },
    clock = { ZonedDateTime.of(2026, 10, 31, 9, 5, 0, 0, ZoneId.of("Europe/Berlin")) },
)

class AgentTest : StringSpec({
    "plain conversation streams sentences without tools" {
        val llm = FakeLlm(ArrayDeque(listOf("Mir geht es gut. Und dir? Ich habe 3 Ideen.")))
        val sink = Sink()
        val reply = runBlocking { agent(llm).respond("Wie geht's?", sink) }
        sink.spoken shouldContainExactly listOf("Mir geht es gut.", "Und dir?", "Ich habe 3 Ideen.")
        reply.toolsUsed.size shouldBe 0
    }

    "weather request runs the tool and the answer may use its numbers" {
        val weather = WeatherTool(ToolResult(true, "Köln: Leichter Regen, 12 Grad, Wind 4 Meter pro Sekunde"))
        val llm = FakeLlm(ArrayDeque(listOf(
            "Ich schaue nach.\n<tool_call>\n{\"name\": \"get_weather\", \"arguments\": {\"city\": \"Köln\"}}\n</tool_call>",
            "In Köln regnet es leicht bei 12 Grad.",
        )))
        val sink = Sink()
        val reply = runBlocking { agent(llm, weather).respond("Wie wird das Wetter in Köln?", sink) }
        weather.calls shouldBe 1
        sink.spoken shouldContainExactly listOf("Ich schaue nach.", "In Köln regnet es leicht bei 12 Grad.")
        sink.spoken.joinToString() shouldNotContain "tool_call"
        reply.replacedByGuard shouldBe false
        // the second model call must have seen the tool result
        llm.prompts[1].last().content shouldContain "12 Grad"
    }

    "invented numbers are never spoken, the tool text is used instead" {
        val weather = WeatherTool(ToolResult(true, "Köln: Regen, 12 Grad"))
        val llm = FakeLlm(ArrayDeque(listOf(
            "<tool_call>{\"name\":\"get_weather\",\"arguments\":{\"city\":\"Köln\"}}</tool_call>",
            "Es sind 25 Grad und sonnig.",
        )))
        val sink = Sink()
        val reply = runBlocking { agent(llm, weather).respond("Wetter Köln", sink) }
        sink.spoken.joinToString(" ") shouldNotContain "25"
        sink.spoken.last() shouldBe "Köln: Regen, 12 Grad"
        reply.replacedByGuard shouldBe true
    }

    "failed tool is reported, not turned into success" {
        val weather = WeatherTool(ToolResult(false, "Keine Verbindung"))
        val llm = FakeLlm(ArrayDeque(listOf(
            "<tool_call>{\"name\":\"get_weather\",\"arguments\":{}}</tool_call>",
            "",
        )))
        val sink = Sink()
        val reply = runBlocking { agent(llm, weather).respond("Wetter?", sink) }
        sink.spoken shouldContainExactly listOf("Keine Verbindung")
        reply.toolsUsed[0].second.ok shouldBe false
    }

    "alarm arguments are validated before execution" {
        val alarm = AlarmTool()
        val llm = FakeLlm(ArrayDeque(listOf(
            "<tool_call>{\"name\":\"set_alarm\",\"arguments\":{\"hour\":27,\"minute\":0}}</tool_call>",
            "Das ist keine gültige Uhrzeit. Welche Stunde meinst du?",
        )))
        val sink = Sink()
        val reply = runBlocking { agent(llm, alarm).respond("Wecker auf 27 Uhr", sink) }
        alarm.last shouldBe null
        reply.toolsUsed[0].second.ok shouldBe false
        reply.toolsUsed[0].second.text shouldContain "höchstens 23"
    }

    "string numbers and valid alarm run" {
        val alarm = AlarmTool()
        val llm = FakeLlm(ArrayDeque(listOf(
            "<tool_call>{\"name\":\"set_alarm\",\"arguments\":{\"hour\":\"7\",\"minute\":30}}</tool_call>",
            "Erledigt, Wecker 7:30 ist gesetzt.",
        )))
        runBlocking { agent(llm, alarm).respond("Weck mich um halb acht", Sink()) }
        alarm.last!!.getInt("hour") shouldBe 7
    }

    "unknown tools and extra arguments are rejected" {
        val registry = ToolRegistry(listOf(AlarmTool()))
        runBlocking {
            registry.run(ToolCall("rm_rf", JSONObject())).ok shouldBe false
            registry.run(ToolCall("set_alarm", JSONObject("""{"hour":1,"minute":2,"evil":"x"}"""))).ok shouldBe false
        }
    }

    "tool loop is bounded" {
        val weather = WeatherTool(ToolResult(true, "ok"))
        val call = { n: Int -> "<tool_call>{\"name\":\"get_weather\",\"arguments\":{\"city\":\"Stadt$n\"}}</tool_call>" }
        val llm = FakeLlm(ArrayDeque((1..10).map(call)))
        val sink = Sink()
        runBlocking { agent(llm, weather).respond("Wetter?", sink) }
        weather.calls shouldBe 3
        sink.spoken.last() shouldContain "zu viele Schritte"
    }

    "conversation history is passed on the next turn" {
        val llm = FakeLlm(ArrayDeque(listOf("Hallo Max.", "Du heißt Max.")))
        val a = agent(llm)
        runBlocking { a.respond("Ich heiße Max", Sink()); a.respond("Wie heiße ich?", Sink()) }
        llm.prompts[1].map { it.content }.listShouldContain("Hallo Max.")
    }

    "persona style and custom wishes reach the system prompt but not the rules" {
        val llm = FakeLlm(ArrayDeque(listOf("Na toll.")))
        val p = Persona("Jarvis", "Tony", PersonaStyle.SASSY, "Nenn mich Boss.")
        runBlocking { agent(llm, persona = p).respond("Hi", Sink()) }
        val sys = llm.prompts[0][0].content
        sys shouldContain "Jarvis"; sys shouldContain "Tony"; sys shouldContain "frech"; sys shouldContain "Nenn mich Boss."
        sys shouldContain "Behaupte nie, dass etwas erledigt ist"
        sys shouldContain "Samstag, 31. Oktober 2026, 09:05"
    }

    "a claimed action without any tool call is never spoken, the model gets one retry" {
        val alarm = AlarmTool()
        val llm = FakeLlm(ArrayDeque(listOf(
            "Okay, der Wecker ist gestellt.",
            "<tool_call>{\"name\":\"set_alarm\",\"arguments\":{\"hour\":6,\"minute\":0}}</tool_call>",
            "Dein Wecker für sechs Uhr ist gesetzt.",
        )))
        val sink = Sink()
        runBlocking { agent(llm, alarm).respond("Stell einen Wecker auf 6 Uhr", sink) }
        sink.spoken.joinToString(" ") shouldNotContain "ist gestellt"
        alarm.last!!.getInt("hour") shouldBe 6
        llm.prompts[1].last().content shouldContain "keine aufgerufen"
    }

    "if the model keeps claiming without a tool the user gets an honest message" {
        val alarm = AlarmTool()
        val llm = FakeLlm(ArrayDeque(listOf("Wecker gestellt.", "Ja, Wecker ist gesetzt.")))
        val sink = Sink()
        val reply = runBlocking { agent(llm, alarm).respond("Wecker auf 6", sink) }
        sink.spoken.single() shouldContain "nicht ausführen"
        reply.replacedByGuard shouldBe true
    }

    "claims are fine after a tool reported ok, and a failed tool cannot back a claim" {
        val failing = object : Tool {
            override val name = "set_alarm"; override val description = "x"
            override val params = emptyList<ToolParam>(); override val keywords = listOf("wecker")
            override suspend fun execute(args: JSONObject) = ToolResult(false, "Keine Uhr-App installiert.")
        }
        val llm = FakeLlm(ArrayDeque(listOf(
            "<tool_call>{\"name\":\"set_alarm\",\"arguments\":{}}</tool_call>",
            "Der Wecker ist gestellt.",
        )))
        val sink = Sink()
        runBlocking { agent(llm, failing).respond("Wecker bitte", sink) }
        sink.spoken shouldContainExactly listOf("Keine Uhr-App installiert.")
    }

    "only tools matching the request are offered, unrelated chat gets none" {
        val weather = WeatherTool(ToolResult(true, "x")); val alarm = AlarmTool()
        val llm = FakeLlm(ArrayDeque(listOf("Mir geht es gut.", "Es wird sonnig.")))
        val a = agent(llm, weather, alarm)
        val r1 = runBlocking { a.respond("Wie geht es dir?", Sink()) }
        r1.offered shouldBe emptyList()
        llm.prompts[0][0].content shouldNotContain "<tools>"
        val r2 = runBlocking { a.respond("Wie ist das Wetter?", Sink()) }
        r2.offered shouldBe listOf("get_weather")
        llm.prompts[1][0].content shouldContain "get_weather"
        llm.prompts[1][0].content shouldNotContain "set_alarm"
    }

    "a tool that was not offered cannot be executed" {
        val weather = WeatherTool(ToolResult(true, "Sonne")); val alarm = AlarmTool()
        val llm = FakeLlm(ArrayDeque(listOf(
            "<tool_call>{\"name\":\"set_alarm\",\"arguments\":{\"hour\":1,\"minute\":0}}</tool_call>",
            "Das geht nicht.",
        )))
        val reply = runBlocking { agent(llm, weather, alarm).respond("Wie ist das Wetter?", Sink()) }
        alarm.last shouldBe null
        reply.toolsUsed.single().second.text shouldContain "Verfügbar: get_weather"
    }

    "a refusal while a matching tool is offered is not spoken, the model gets one retry" {
        val weather = WeatherTool(ToolResult(true, "Köln: Sonne, 14 Grad"))
        val llm = FakeLlm(ArrayDeque(listOf(
            "Ich kann leider nicht sagen, ob es regnet, da ich keine Daten habe.",
            "<tool_call>{\"name\":\"get_weather\",\"arguments\":{\"city\":\"Köln\"}}</tool_call>",
            "In Köln ist es sonnig bei 14 Grad.",
        )))
        val sink = Sink()
        runBlocking { agent(llm, weather).respond("Brauche ich einen Regenschirm? Wetter Köln", sink) }
        sink.spoken.joinToString(" ") shouldNotContain "leider nicht"
        sink.spoken.last() shouldBe "In Köln ist es sonnig bei 14 Grad."
        weather.calls shouldBe 1
    }

    "claim guard recognizes promises and ignores questions and negations" {
        ClaimGuard.claimsAction("Okay, ich werde dich morgen um 7 Uhr wecken.") shouldBe true
        ClaimGuard.claimsAction("Der Wecker ist gestellt.") shouldBe true
        ClaimGuard.claimsAction("Soll ich den Wecker stellen?") shouldBe false
        ClaimGuard.claimsAction("Der Wecker wurde nicht gestellt.") shouldBe false
        ClaimGuard.claimsAction("Mir geht es gut.") shouldBe false
        ClaimGuard.refuses("Ich kann dir leider keine Termine zeigen.") shouldBe true
        ClaimGuard.refuses("Gerne, hier ist deine Antwort.") shouldBe false
    }

    "an alarm time the user never said is not accepted, the model has to ask" {
        val alarm = AlarmTool()
        val llm = FakeLlm(ArrayDeque(listOf(
            "<tool_call>{\"name\":\"set_alarm\",\"arguments\":{\"hour\":7,\"minute\":0}}</tool_call>",
            "Für welche Uhrzeit soll ich den Wecker stellen?",
        )))
        val sink = Sink()
        val reply = runBlocking { agent(llm, alarm).respond("Weck mich morgen früh", sink) }
        alarm.last shouldBe null
        reply.toolsUsed.single().second.text shouldContain "keine Uhrzeit genannt"
        sink.spoken.single() shouldBe "Für welche Uhrzeit soll ich den Wecker stellen?"
    }

    "spoken numbers are recognized in digits and German words" {
        SpokenNumbers.containsNumber("Wecker auf 7 Uhr") shouldBe true
        SpokenNumbers.containsNumber("weck mich um halb acht") shouldBe true
        SpokenNumbers.containsNumber("in einer Stunde") shouldBe true
        SpokenNumbers.containsNumber("Weck mich morgen früh") shouldBe false
        SpokenNumbers.containsNumber("Stell einen Timer") shouldBe false
        SpokenNumbers.containsNumber("Timer für eine halbe Stunde") shouldBe true
    }

    "the production alarm and timer tools refuse arguments the user never spoke" {
        val ctx = object : android.content.ContextWrapper(null) {}
        val alarm = org.stypox.dicio.iris.tools.SetAlarmTool(ctx)
        alarm.precheck("Weck mich morgen früh")!! shouldContain "keine Uhrzeit genannt"
        alarm.precheck("Weck mich um halb acht") shouldBe null
        alarm.precheck("Stell einen Wecker auf 6:45") shouldBe null
        val timer = org.stypox.dicio.iris.tools.TimerTool({ emptyMap() }, { error("unused") }, { null })
        timer.precheck("Stell einen Timer")!! shouldContain "keine Dauer"
        timer.precheck("Timer auf zehn Minuten") shouldBe null
    }

    "numbers from native runtimes arrive as doubles and are accepted when integral" {
        val tool = AlarmTool()
        ToolValidator.validate(tool, JSONObject("""{"hour":7.0,"minute":30.0}""")).getInt("hour") shouldBe 7
        runCatching { ToolValidator.validate(tool, JSONObject("""{"hour":7.5,"minute":30}""")) }.isFailure shouldBe true
    }
})
