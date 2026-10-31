package org.stypox.dicio.iris.tools

import kotlinx.coroutines.flow.first
import net.objecthunter.exp4j.ExpressionBuilder
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.Skill
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerSkill
import org.json.JSONObject
import org.stypox.dicio.iris.agent.ParamType
import org.stypox.dicio.iris.agent.Tool
import org.stypox.dicio.iris.agent.ToolParam
import org.stypox.dicio.iris.agent.ToolResult
import org.stypox.dicio.sentences.Sentences
import org.stypox.dicio.skills.weather.WeatherOutput
import java.time.Duration
import java.util.Locale
import kotlin.math.roundToInt

/** Where the evaluator learns about visual output (cards) produced by a tool. */
fun interface OutputSink { fun show(output: SkillOutput) }

/**
 * Exposes an existing Dicio skill as a typed, validated tool. The model never talks to the
 * recognizer: arguments are mapped straight onto the generated sentence data classes and the
 * skill's `generateOutput` is called. The skill's graphical output goes to the chat, a text
 * summary (real data only) goes back to the model.
 */
abstract class DicioSkillTool(
    private val skillId: String,
    private val skills: () -> Map<String, Skill<*>>,
    private val ctx: () -> SkillContext,
    private val sink: () -> OutputSink?,
) : Tool {
    protected abstract fun data(args: JSONObject): Any
    protected open fun summarize(output: SkillOutput, ctx: SkillContext): ToolResult =
        ToolResult(true, output.getSpeechOutput(ctx).ifBlank { "Erledigt." })

    @Suppress("UNCHECKED_CAST")
    override suspend fun execute(args: JSONObject): ToolResult {
        val skill = skills()[skillId] as? StandardRecognizerSkill<Any>
            ?: return ToolResult(false, "Der Skill '$skillId' ist nicht aktiviert oder für Deutsch nicht verfügbar.")
        val c = ctx()
        val output = skill.generateOutput(c, data(args))
        sink()?.show(output)
        return summarize(output, c)
    }
}

class WeatherTool(skills: () -> Map<String, Skill<*>>, ctx: () -> SkillContext, sink: () -> OutputSink?) :
    DicioSkillTool("weather", skills, ctx, sink) {
    override val name = "get_weather"
    override val keywords = listOf("wetter", "regen", "regnet", "sonne", "sonnig", "temperatur", "grad", "kalt", "warm", "heiß", "schnee", "gewitter", "wind", "schirm", "jacke", "bewölkt", "wolken")
    override val description = "Aktuelles Wetter (keine Vorhersage) für eine Stadt über Dicios Wetterdienst. Ohne Stadt wird die Standardstadt oder IP-Ortung genutzt."
    override val params = listOf(ToolParam("city", ParamType.STRING, "Stadtname, z.B. Köln", required = false, maxLength = 80))
    override fun data(args: JSONObject): Any = Sentences.Weather.Current(args.optString("city", "").ifBlank { null })

    override fun summarize(output: SkillOutput, ctx: SkillContext): ToolResult = when (output) {
        is WeatherOutput.Success -> {
            val t = output.temperatureUnit
            val unit = when (t) {
                org.stypox.dicio.skills.weather.ResolvedTemperatureUnit.CELSIUS -> "Grad Celsius"
                org.stypox.dicio.skills.weather.ResolvedTemperatureUnit.FAHRENHEIT -> "Grad Fahrenheit"
                org.stypox.dicio.skills.weather.ResolvedTemperatureUnit.KELVIN -> "Kelvin"
            }
            fun d(v: Double) = t.convert(v).roundToInt()
            ToolResult(true, "Aktuelles Wetter in ${output.city}: ${output.description}, ${d(output.temp)} $unit " +
                "(heute zwischen ${d(output.tempMin)} und ${d(output.tempMax)}), Wind ${output.windSpeed.roundToInt()} Meter pro Sekunde. " +
                "Das ist der aktuelle Zustand, keine Vorhersage.")
        }
        is WeatherOutput.Failed -> ToolResult(false, if (output.city.isBlank()) "Ich konnte keine Stadt bestimmen." else "Für '${output.city}' habe ich keine Wetterdaten gefunden.")
        else -> ToolResult(true, output.getSpeechOutput(ctx))
    }
}

class OpenAppTool(skills: () -> Map<String, Skill<*>>, ctx: () -> SkillContext, sink: () -> OutputSink?) :
    DicioSkillTool("open", skills, ctx, sink) {
    override val name = "open_app"
    override val keywords = listOf("öffne", "öffnen", "starte", "start ", "app", "programm", "mach auf", "aufmachen", "kamera", "einstellungen")
    override val description = "Startet eine installierte App anhand ihres Namens."
    override val params = listOf(ToolParam("app", ParamType.STRING, "Name der App", maxLength = 60))
    override fun data(args: JSONObject): Any = Sentences.Open.Query(args.getString("app"))
    override fun summarize(output: SkillOutput, ctx: SkillContext): ToolResult {
        val o = output as? org.stypox.dicio.skills.open.OpenOutput
        return if (o?.packageName != null) ToolResult(true, "Die App ${o.appName} wurde gestartet.")
        else ToolResult(false, "Eine App namens '${o?.appName ?: "?"}' habe ich nicht gefunden.")
    }
}

class MediaTool(skills: () -> Map<String, Skill<*>>, ctx: () -> SkillContext, sink: () -> OutputSink?) :
    DicioSkillTool("media", skills, ctx, sink) {
    override val name = "media_control"
    override val keywords = listOf("musik", "lied", "song", "titel", "track", "podcast", "pause", "pausier", "weiter", "abspiel", "nächste", "vorherige", "überspring", "skip", "stopp", "stoppe", "spiel", "wiedergabe", "hörbuch")
    override val description = "Steuert die aktuell laufende Medienwiedergabe (Musik, Podcast, Video)."
    override val params = listOf(ToolParam("action", ParamType.STRING, "Aktion", allowed = listOf("play", "pause", "next", "previous")))
    override fun data(args: JSONObject): Any = when (args.getString("action")) {
        "play" -> Sentences.Media.Play
        "pause" -> Sentences.Media.Pause
        "next" -> Sentences.Media.Next
        else -> Sentences.Media.Previous
    }
    override fun summarize(output: SkillOutput, ctx: SkillContext): ToolResult =
        ToolResult(true, "Die Medientaste wurde an den Player gesendet. Ob wirklich etwas lief, kann Android nicht bestätigen.")
}

class FlashlightTool(skills: () -> Map<String, Skill<*>>, ctx: () -> SkillContext, sink: () -> OutputSink?) :
    DicioSkillTool("flashlight", skills, ctx, sink) {
    override val name = "flashlight"
    override val keywords = listOf("taschenlampe", "lampe", "licht", "blitz", "leucht")
    override val description = "Schaltet die Taschenlampe ein oder aus."
    override val params = listOf(ToolParam("on", ParamType.BOOLEAN, "true = an, false = aus"))
    override fun data(args: JSONObject): Any = if (args.getBoolean("on")) Sentences.Flashlight.TurnOn else Sentences.Flashlight.TurnOff
    override fun summarize(output: SkillOutput, ctx: SkillContext): ToolResult =
        if (output is org.stypox.dicio.skills.flashlight.FlashlightOutput.Success)
            ToolResult(true, if (output.turnedOn) "Die Taschenlampe ist an." else "Die Taschenlampe ist aus.")
        else ToolResult(false, "Die Taschenlampe konnte nicht geschaltet werden.")
}

class TimerTool(skills: () -> Map<String, Skill<*>>, ctx: () -> SkillContext, sink: () -> OutputSink?) :
    DicioSkillTool("timer", skills, ctx, sink) {
    override val name = "set_timer"
    override val keywords = listOf("timer", "countdown", "eieruhr", "minuten", "sekunden", "stunde")
    override val description = "Startet einen Countdown-Timer. Dauer muss bekannt sein, sonst nachfragen."
    override val params = listOf(
        ToolParam("minutes", ParamType.INT, "Minuten", required = false, min = 0, max = 1440),
        ToolParam("seconds", ParamType.INT, "Sekunden", required = false, min = 0, max = 59),
        ToolParam("name", ParamType.STRING, "Optionaler Name", required = false, maxLength = 40),
    )
    override val changesState = true
    override fun precheck(userText: String) =
        if (org.stypox.dicio.iris.agent.SpokenNumbers.containsNumber(userText)) null else "Der Nutzer hat keine Dauer genannt. Frage ihn, wie lange der Timer laufen soll."
    override fun data(args: JSONObject): Any {
        val d = Duration.ofMinutes(args.optLong("minutes", 0)).plusSeconds(args.optLong("seconds", 0))
        require(!d.isZero) { "Die Dauer des Timers fehlt" }
        return Sentences.Timer.Set(org.dicio.numbers.unit.Duration(d), args.optString("name", "").ifBlank { null })
    }
    override suspend fun execute(args: JSONObject): ToolResult =
        try { super.execute(args) } catch (e: IllegalArgumentException) { ToolResult(false, e.message ?: "Ungültige Dauer") }
    override fun summarize(output: SkillOutput, ctx: SkillContext): ToolResult =
        ToolResult(true, "Der Timer läuft. " + output.getSpeechOutput(ctx))
}

class SearchTool(skills: () -> Map<String, Skill<*>>, ctx: () -> SkillContext, sink: () -> OutputSink?) :
    DicioSkillTool("search", skills, ctx, sink) {
    override val name = "web_search"
    override val keywords = listOf("such", "google", "recherch", "im internet", "im web", "nachschlagen")
    override val description = "Sucht im Web (DuckDuckGo über Dicios Suche) und zeigt Ergebnisse an. Liefert keine Antworttexte für dich."
    override val params = listOf(ToolParam("query", ParamType.STRING, "Suchbegriff", maxLength = 120))
    override fun data(args: JSONObject): Any = Sentences.Search.Query(args.getString("query"))
    override fun summarize(output: SkillOutput, ctx: SkillContext): ToolResult =
        ToolResult(true, "Suchergebnisse werden dem Nutzer auf dem Bildschirm angezeigt. Ich kenne den Inhalt nicht und darf ihn nicht erfinden.")
}

class NavigationTool(skills: () -> Map<String, Skill<*>>, ctx: () -> SkillContext, sink: () -> OutputSink?) :
    DicioSkillTool("navigation", skills, ctx, sink) {
    override val name = "navigate"
    override val keywords = listOf("navigier", "navigation", "route", "wie komme ich", "wie komm ich", "weg nach", "fahr", "karte", "maps", "wegbeschreibung")
    override val description = "Öffnet die Navigation zu einem Ziel in der Karten-App."
    override val params = listOf(ToolParam("where", ParamType.STRING, "Ziel", maxLength = 120))
    override fun data(args: JSONObject): Any = Sentences.Navigation.Query(args.getString("where"))
    override fun summarize(output: SkillOutput, ctx: SkillContext): ToolResult =
        ToolResult(true, "Die Navigation wurde in der Karten-App geöffnet.")
}

class LyricsTool(skills: () -> Map<String, Skill<*>>, ctx: () -> SkillContext, sink: () -> OutputSink?) :
    DicioSkillTool("lyrics", skills, ctx, sink) {
    override val name = "song_lyrics"
    override val keywords = listOf("songtext", "liedtext", "lyrics", "text von", "text vom")
    override val description = "Zeigt den Liedtext eines Songs an (Online-Dienst)."
    override val params = listOf(ToolParam("song", ParamType.STRING, "Songtitel und Interpret", maxLength = 120))
    override fun data(args: JSONObject): Any = Sentences.Lyrics.Query(args.getString("song"))
    override fun summarize(output: SkillOutput, ctx: SkillContext): ToolResult =
        ToolResult(true, "Der Liedtext wird dem Nutzer auf dem Bildschirm angezeigt.")
}

class NotificationsTool(skills: () -> Map<String, Skill<*>>, ctx: () -> SkillContext, sink: () -> OutputSink?) :
    DicioSkillTool("notify", skills, ctx, sink) {
    override val name = "read_notifications"
    override val keywords = listOf("benachrichtigung", "mitteilung", "notification")
    override val description = "Liest die aktuellen Benachrichtigungen des Handys vor (braucht Benachrichtigungszugriff)."
    override val params = emptyList<ToolParam>()
    override fun data(args: JSONObject): Any = Sentences.Notify.Notifications
}

/** Plain calculator with exp4j; digits and operators only, no model-provided code. */
class CalculatorTool : Tool {
    override val name = "calculate"
    override val keywords = listOf("rechne","wie viel ist","wieviel ist","plus","minus","mal ","geteilt","durch","prozent","wurzel","hoch","quadrat","ergibt","summe")
    private val digitsOp = Regex("\\d\\s*([x*+/:^-]|mal|plus|minus|durch|geteilt)\\s*\\d")
    override fun matches(text: String): Boolean = super.matches(text) || digitsOp.containsMatchIn(text)
    override val description = "Rechnet einen mathematischen Ausdruck aus, z.B. 12*(3+4)/5 oder sqrt(16). Rechne nie selbst."
    override val params = listOf(ToolParam("expression", ParamType.STRING, "Ausdruck mit + - * / ^ ( ) und Zahlen (Punkt als Dezimaltrenner)", maxLength = 100))
    override suspend fun execute(args: JSONObject): ToolResult {
        val expr = args.getString("expression")
        if (!expr.matches(Regex("[0-9+\\-*/^().,\\s a-z]+"))) return ToolResult(false, "Der Ausdruck enthält unerlaubte Zeichen.")
        return try {
            val v = ExpressionBuilder(expr.replace(',', '.')).build().evaluate()
            if (v.isNaN() || v.isInfinite()) ToolResult(false, "Das Ergebnis ist nicht definiert (zum Beispiel Division durch null).")
            else ToolResult(true, "$expr = " + if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.GERMAN, "%.6f", v).trimEnd('0').trimEnd(','))
        } catch (e: Exception) { ToolResult(false, "Das konnte ich nicht berechnen: ${e.message}") }
    }
}
