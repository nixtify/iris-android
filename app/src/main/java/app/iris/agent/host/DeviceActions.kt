package app.iris.agent.host

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import app.iris.capabilities.HostArgs
import app.iris.capabilities.launch
import app.iris.local.DeviceControls
import app.iris.skills.SystemService
import org.json.JSONObject
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.device.SystemPanel

/** The phone itself: music, maps, settings, and the small answers that need no service. */
internal class DeviceActions(private val context: Context) {
    private val system = SystemService(context)

    val actions: Map<String, HostAction> = mapOf(
        "music.control" to { music(it.required("action"), it.text("query")) },
        "navigation.start" to { if (context.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(it.required("place")))))) success() else failure("unavailable") },
        "settings.open" to { a -> panel(a)?.let { if (context.launch(system.panelIntent(it))) success() else failure("unavailable") } ?: failure("unavailable") },
        "settings.state" to { a -> panel(a)?.let(system::readState)?.let { success().put("on", it) } ?: failure("unavailable") },
        "joke.tell" to { PersonaDefaults.pack(lang).render(Situation.SMALLTALK_JOKE, emptyMap())?.let { success().put("text", it) } ?: failure("failed") },
    )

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
