package app.iris.capabilities.music

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.launch
import app.iris.local.DeviceControls
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import org.json.JSONObject

/** Hands a command, or a search for music, to the player. No player says whether it played, so `confirmed` is always false. */
internal class MusicControl @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "music.control"

    override suspend fun run(args: HostArgs): HostResult {
        val command = args.required("action"); val query = args.text("query")
        val sent = JSONObject().put("confirmed", false)
        if (command == "play" && query != null) {
            val search = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(SearchManager.QUERY, query)
            return if (context.launch(search)) HostResult.Ok(sent, leaves = true) else HostResult.Failed(HostResult.Code.UNAVAILABLE)
        }
        return if (DeviceControls(context).media(command)) HostResult.Ok(sent) else HostResult.Failed(HostResult.Code.UNAVAILABLE)
    }
}
