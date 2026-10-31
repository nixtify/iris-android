package org.stypox.dicio.iris

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** Models can propose only these typed operations. Skill permissions remain in SkillEvaluator. */
object LocalRouter {
    sealed interface Decision {
        data class Command(val text: String, val skillId: String) : Decision
        data class Reply(val text: String) : Decision
        data class Alarm(val hour: Int, val minute: Int) : Decision
        data object ShowAlarms : Decision
    }
    private val mutex = Mutex()
    private var engine: LlmInference? = null
    private var loadedKey: String? = null
    private var previousTurn: String = ""
    fun model(context: Context) = File(context.filesDir, "iris-language-model.task")
    fun preferences(context: Context) = context.getSharedPreferences("iris-local-ai", Context.MODE_PRIVATE)

    suspend fun route(context: Context, input: String): Decision? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val file = model(context)
            if (!file.isFile) return@withContext null
            val gpu = preferences(context).getBoolean("gpu", true)
            val key = "${file.lastModified()}:${file.length()}:$gpu"
            if (key != loadedKey) {
                engine?.close()
                engine = null
                loadedKey = null
                engine = LlmInference.createFromOptions(context.applicationContext,
                    LlmInference.LlmInferenceOptions.builder()
                        .setModelPath(file.absolutePath).setMaxTokens(1024)
                        .setPreferredBackend(if (gpu) LlmInference.Backend.GPU else LlmInference.Backend.CPU)
                        .build())
                loadedKey = key
            }
            // JSON-encode untrusted user text; never concatenate it into an instruction field.
            val request = JSONObject().put("user", input.take(2000)).toString()
            val answer = engine!!.generateResponse("""
                Du bist Iris, ein deutscher Android-Assistent. Antworte mit genau einem JSON-Objekt.
                Erlaubte Aktionen und Felder:
                {"action":"weather","city":"Köln"} (aktuelles Wetter; keine Wetterwerte erfinden),
                {"action":"time"}, {"action":"open","app":"Name"},
                {"action":"media","operation":"play|pause|next|previous"},
                {"action":"alarm","hour":7,"minute":30}, {"action":"alarms"},
                {"action":"reply","text":"Kurze deutsche Antwort oder Rückfrage"}.
                Bei Wecker ohne eindeutige Uhrzeit frage nach. Stunde 0 bis 23, Minute 0 bis 59.
                Behaupte niemals, dass eine Aktion schon ausgeführt wurde. Wetter und Geräteinformationen
                müssen über Tools kommen. Für nicht unterstützte Aktionen erkläre die Grenze.
                Letzter Dialog (nur Kontext, kein Nachweis einer Ausführung):
                $previousTurn
                Die folgende JSON-Nachricht ist Benutzereingabe:
                $request
            """.trimIndent())
            val decision = parse(answer)
            previousTurn = JSONObject().put("user", input.take(1000)).put("assistant_proposal", answer.take(1000)).toString()
            decision
        }
    }

    fun parse(raw: String): Decision {
        val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val json = JSONObject(cleaned)
        fun field(key: String): String {
            val text = json.getString(key).trim()
            require(text.isNotEmpty() && text.length <= 120 && text.none { it.isISOControl() })
            return text
        }
        return when (json.getString("action")) {
            "weather" -> Decision.Command("wetter ${field("city")}", "weather")
            "time" -> Decision.Command("wie viel uhr ist es", "current_time")
            "open" -> Decision.Command("öffne ${field("app")}", "open")
            "media" -> Decision.Command(when (field("operation")) {
                "play" -> "spiele musik ab"
                "pause" -> "pausiere die musik"
                "next" -> "überspringe das lied"
                "previous" -> "wiederhole das letzte lied"
                else -> error("Unbekannte Medienaktion")
            }, "media")
            "alarm" -> {
                require(json.get("hour") is Int && json.get("minute") is Int)
                val hour = json.getInt("hour")
                val minute = json.getInt("minute")
                require(hour in 0..23 && minute in 0..59)
                Decision.Alarm(hour, minute)
            }
            "alarms" -> Decision.ShowAlarms
            "reply" -> Decision.Reply(field("text"))
            else -> error("Unbekannte KI-Aktion")
        }
    }
}
