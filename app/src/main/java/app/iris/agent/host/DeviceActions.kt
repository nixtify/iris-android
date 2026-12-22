package app.iris.agent.host

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind
import app.iris.local.DeviceControls
import app.iris.skills.DeviceService
import app.iris.skills.SystemService
import com.anisync.android.R
import org.json.JSONObject
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.device.SystemPanel

/** The phone itself: flashlight, battery, music, maps, settings, and the small answers that need no service. */
internal class DeviceActions(private val context: Context) {
    private val device = DeviceService(context)
    private val system = SystemService(context)

    val actions: Map<String, HostAction> = mapOf(
        "flashlight.set" to { flashlight(it.flag("on")) },
        "battery.show" to { battery() },
        "calculator.compute" to { calculate(it.required("expression")) },
        "music.control" to { music(it.required("action"), it.text("query")) },
        "navigation.start" to { if (context.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(it.required("place")))))) success() else failure("unavailable") },
        "settings.open" to { a -> panel(a)?.let { if (context.launch(system.panelIntent(it))) success() else failure("unavailable") } ?: failure("unavailable") },
        "settings.state" to { a -> panel(a)?.let(system::readState)?.let { success().put("on", it) } ?: failure("unavailable") },
        "joke.tell" to { PersonaDefaults.pack(lang).render(Situation.SMALLTALK_JOKE, emptyMap())?.let { success().put("text", it) } ?: failure("failed") },
    )

    private fun HostTurn.flashlight(on: Boolean): JSONObject {
        if (!system.hasFlashlight()) return failure("unavailable")
        if (!system.setFlashlight(on)) return failure("failed")
        val said = PersonaDefaults.pack(lang).render(if (on) Situation.FLASHLIGHT_ON else Situation.FLASHLIGHT_OFF, emptyMap()).orEmpty()
        show(ChatCard.Status(if (on) StatusKind.FLASHLIGHT_ON else StatusKind.FLASHLIGHT_OFF, said))
        return success()
    }

    private fun HostTurn.battery(): JSONObject {
        val (percent, charging) = device.batteryStatus() ?: return failure("unavailable")
        show(ChatCard.Status(StatusKind.BATTERY, "$percent %", if (charging) string(R.string.agent_charging) else null, percent / 100f))
        return success().put("percent", percent).put("charging", charging).apply { device.batteryTimeLeft(!german)?.let { put("time_left", it) } }
    }

    private fun HostTurn.calculate(expression: String): JSONObject {
        val (read, result) = device.calculation(expression, locale) ?: return failure("failed")
        show(ChatCard.Status(StatusKind.CALCULATION, result, read))
        return success().put("expression", read).put("result", result)
    }

    /** The command goes to the player, which does not say whether it played: `confirmed` stays false. */
    private fun HostTurn.music(what: String, query: String?): JSONObject {
        if (what == "play" && query != null) {
            val search = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(SearchManager.QUERY, query)
            return if (context.launch(search)) success().put("confirmed", false) else failure("unavailable")
        }
        val sent = DeviceControls(context).media(what, german)
        return if (sent.ok) success().put("confirmed", false) else failure("failed", sent.text)
    }

    private fun panel(a: HostArgs): SystemPanel? = a.required("panel").let { id -> SystemPanel.entries.firstOrNull { it.name.equals(id, true) } }
}

/** Starts [intent] from outside a screen. False when no app takes it or Android refuses. */
internal fun Context.launch(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (_: RuntimeException) { false }
