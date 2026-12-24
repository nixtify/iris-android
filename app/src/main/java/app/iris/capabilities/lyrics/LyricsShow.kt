package app.iris.capabilities.lyrics

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.Prepared
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineLookup.LyricsSearch
import app.iris.skills.OnlineService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import org.json.JSONObject

/** Shows the lyrics of a song. The model learns only which song it was: the text is for the user's eyes and stays on the phone. */
internal class LyricsShow @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "lyrics.show"
    override val endsWithTurn = true
    /** Two requests, each with its own limit in [OnlineLookup]. */
    override val limit = 45.seconds

    /** The title goes to an online service: the first time the user is asked, and the question names the service. */
    override suspend fun prepare(args: HostArgs): Prepared = Prepared.Ready(consent = SERVICE.takeUnless { allowed() })

    override suspend fun run(args: HostArgs): HostResult {
        // the yes to the question that named the service is kept from here on; nothing else the model does gives one
        if (args.consent == SERVICE.host) OnlineConsent.set(context, SERVICE, true)
        if (!allowed()) return HostResult.Failed(HostResult.Code.DENIED)
        return when (val search = OnlineLookup.lyrics(context, args.required("song"))) {
            is LyricsSearch.Found -> HostResult.Ok(JSONObject().put("found", true).put("title", search.title).put("artist", search.artist),
                listOf(ChatCard.Lyrics(search.title, search.artist, search.cover, search.text.take(MAX_TEXT))))
            LyricsSearch.None -> HostResult.Ok(JSONObject().put("found", false))
            LyricsSearch.Unreachable -> HostResult.Failed(HostResult.Code.FAILED)
        }
    }

    private fun allowed() = OnlineConsent.allowed(context, SERVICE)

    private companion object {
        val SERVICE = OnlineService.LYRICS
        const val MAX_TEXT = 8000
    }
}
