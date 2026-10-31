package org.stypox.dicio.iris

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.stypox.dicio.di.SkillContextInternal
import org.stypox.dicio.eval.SkillHandler
import org.stypox.dicio.iris.agent.Agent
import org.stypox.dicio.iris.agent.ChatMessage
import org.stypox.dicio.iris.agent.ChatTemplate
import org.stypox.dicio.iris.agent.LlmRequest
import org.stypox.dicio.iris.agent.Role
import org.stypox.dicio.iris.backend.LiteRtLmBackend
import org.stypox.dicio.iris.core.Runtime
import org.stypox.dicio.iris.agent.LlmBackend
import org.stypox.dicio.iris.agent.AgentListener
import org.stypox.dicio.iris.agent.ToolRegistry
import org.stypox.dicio.iris.backend.MediaPipeBackend
import org.stypox.dicio.iris.backend.OpenAiCompatBackend
import org.stypox.dicio.iris.core.IrisPrefs
import org.stypox.dicio.iris.core.ModelCatalog
import org.stypox.dicio.iris.core.ModelManager
import org.stypox.dicio.iris.tools.*
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wires settings, model files, the tool set and the agent together. The tools are the ONLY way the
 * model can affect the phone; see [ToolRegistry] for validation.
 */
@Singleton
class IrisAssistant @Inject constructor(
    @ApplicationContext private val context: Context,
    private val skillContext: SkillContextInternal,
    private val skillHandler: SkillHandler,
) {
    val prefs = IrisPrefs(context)
    val models = ModelManager(context)
    private val notes = NotesStore(File(context.filesDir, "iris-notes.json"))

    /** Set by the evaluator; asks for runtime permissions through Dicio's permission UI. */
    @Volatile var permissionAsker: PermissionAsker = PermissionAsker { false }
    /** Set per turn by the evaluator so tool cards show up in the chat. */
    @Volatile var outputSink: OutputSink? = null

    private val asker = PermissionAsker { permissionAsker.ask(it) }
    private val skills = { skillHandler.skillsById.value }
    private val ctx = { skillContext as org.dicio.skill.context.SkillContext }
    private val sink = { outputSink }

    val registry: ToolRegistry by lazy {
        ToolRegistry(listOf(
            TimeTool(),
            WeatherTool(skills, ctx, sink), OpenAppTool(skills, ctx, sink), MediaTool(skills, ctx, sink),
            FlashlightTool(skills, ctx, sink), TimerTool(skills, ctx, sink), SearchTool(skills, ctx, sink),
            NavigationTool(skills, ctx, sink), LyricsTool(skills, ctx, sink), NotificationsTool(skills, ctx, sink),
            CalculatorTool(),
            SetAlarmTool(context), NextAlarmTool(context), ShowAlarmsTool(context),
            CalendarReadTool(context, asker), CalendarAddTool(context, asker),
            AddNoteTool(notes), ListNotesTool(notes), TasksOrgTool(context),
        ))
    }

    val agent: Agent by lazy {
        Agent(backend = { currentBackend() ?: error("Kein KI-Modell eingerichtet") }, registry = registry, persona = { prefs.persona() })
    }

    /** The backend that would answer right now, or null if none is set up. Cloud only if opted in. */
    fun currentBackend(): LlmBackend? {
        if (prefs.cloudEnabled && prefs.cloudUrl.isNotBlank() && prefs.cloudKey.isNotBlank() && prefs.cloudModel.isNotBlank()) {
            return OpenAiCompatBackend(prefs.cloudUrl, prefs.cloudKey, prefs.cloudModel)
        }
        val id = prefs.selectedModel
        if (id == IrisPrefs.CUSTOM_ID) {
            val f = models.customFile
            if (!f.isFile) return null
            // imported files: .litertlm bundles use the native runtime, everything else is a MediaPipe .task
            return if (prefs.customRuntime == Runtime.LITERT_LM.name) LiteRtLmBackend(context, f, "eigenes Modell", prefs.useGpu)
            else {
                val tpl = runCatching { ChatTemplate.valueOf(prefs.customTemplate) }.getOrDefault(ChatTemplate.CHATML)
                MediaPipeBackend(context, f, "eigenes Modell", prefs.useGpu, tpl, 4096)
            }
        }
        val m = ModelCatalog.byId(id) ?: return null
        if (!models.isInstalled(m)) return null
        val shortName = m.name.substringBefore(" (")
        return when (m.runtime) {
            Runtime.LITERT_LM -> LiteRtLmBackend(context, models.file(m), shortName, prefs.useGpu, m.maxTokens)
            Runtime.MEDIAPIPE -> MediaPipeBackend(context, models.file(m), shortName, prefs.useGpu, m.template, m.maxTokens)
        }
    }

    fun hasBackend() = currentBackend() != null

    /** Loads the model and measures a short answer; the message is shown to the user verbatim. */
    suspend fun selfTest(): String {
        val backend = currentBackend() ?: return "Kein Modell eingerichtet. Lade oben eines herunter oder importiere eine Datei."
        val start = System.nanoTime()
        return try {
            var first = -1L
            val req = LlmRequest(
                prefs.persona(), java.time.ZonedDateTime.now(), emptyList(),
                listOf(ChatMessage(Role.USER, "Sag kurz Hallo und nenne den heutigen Wochentag.")),
            )
            val resp = backend.generate(req) { if (first < 0) first = System.nanoTime() }
            val total = (System.nanoTime() - start) / 1_000_000
            "OK (${backend.label}): erstes Wort nach ${if (first > 0) (first - start) / 1_000_000 else -1} ms (inkl. Laden), gesamt $total ms.\nAntwort: ${resp.text.trim().take(300)}"
        } catch (e: Exception) {
            "Fehler beim Modelltest (${backend.label}): ${e.message ?: e::class.java.simpleName}"
        }
    }
}
