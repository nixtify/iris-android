package org.stypox.dicio.iris.agent

import android.content.Context
import android.content.ContextWrapper
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.ints.shouldBeExactly
import io.kotest.matchers.string.shouldContain
import org.stypox.dicio.iris.tools.*
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/** Writes the real system prompt (with every real tool schema) so it can be tried against a real model. */
class PromptDumpTest : StringSpec({
    "system prompt contains every production tool" {
        val ctx: Context = object : ContextWrapper(null) {}
        val none = { emptyMap<String, org.dicio.skill.skill.Skill<*>>() }
        val sc = { error("not used") }
        val sink = { null }
        val tools = listOf(
            TimeTool(),
            WeatherTool(none, sc, sink), OpenAppTool(none, sc, sink), MediaTool(none, sc, sink),
            FlashlightTool(none, sc, sink), TimerTool(none, sc, sink), SearchTool(none, sc, sink),
            NavigationTool(none, sc, sink), LyricsTool(none, sc, sink), NotificationsTool(none, sc, sink),
            CalculatorTool(), SetAlarmTool(ctx), NextAlarmTool(ctx), ShowAlarmsTool(ctx),
            CalendarReadTool(ctx, PermissionAsker { false }), CalendarAddTool(ctx, PermissionAsker { false }),
            AddNoteTool(NotesStore(File("/tmp/x"))), ListNotesTool(NotesStore(File("/tmp/x"))), TasksOrgTool(ctx),
        )
        val registry = ToolRegistry(tools)
        val now = ZonedDateTime.of(2026, 10, 31, 9, 5, 0, 0, ZoneId.of("Europe/Berlin"))
        val persona = Persona("Iris", "Max", PersonaStyle.FRIENDLY, "")
        registry.all.size shouldBeExactly 19
        val queries = listOf(
            "Wie wird das Wetter in Köln?", "Kannst du mir sagen, wie das Wetter in Köln wird?",
            "Stell mir einen Wecker auf 7 Uhr 30.", "Weck mich morgen früh.", "Wie spät ist es?",
            "Mach die Taschenlampe an.", "Spiel das nächste Lied.", "Öffne die Kamera.", "Was kostet 17 mal 23?",
            "Welche Termine habe ich morgen?", "Setz Milch auf meine Einkaufsliste in Tasks.",
            "Erzähl mir kurz, warum der Himmel blau ist.", "Hallo, wie geht's dir?",
            "Stell einen Timer auf zehn Minuten.", "Mach mal Licht.", "Brauche ich heute einen Regenschirm?",
            "Schreib auf: Zahnarzt anrufen.", "Navigier mich nach Hamburg.", "Mach die Musik aus.", "Was ist 15 Prozent von 80?",
        )
        val out = org.json.JSONArray()
        for (q in queries) {
            val offered = ToolSelector.select(registry, q, emptySet(), emptySet())
            out.put(org.json.JSONObject().put("q", q).put("tools", org.json.JSONArray(offered.map { it.name }))
                .put("system", PromptBuilder.system(persona, offered, now)))
        }
        File("build/iris-prompts.json").apply { parentFile.mkdirs() }.writeText(out.toString())
        val weatherPrompt = PromptBuilder.system(persona, listOf(registry.find("get_weather")!!), now)
        weatherPrompt shouldContain "get_weather"
        weatherPrompt shouldContain "<tools>"
    }
})
