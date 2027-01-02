package app.iris.capabilities.song

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.launch
import app.iris.skills.FavoritesService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Iris recognises no song itself: the app Audile listens and shows it. Found by its name, since it comes from several stores. */
internal class SongRecognize @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "song.recognize"
    override val opensApp = true
    // it changes nothing: whoever ends the turn does not want an app to listen any more
    override val endsWithTurn = true
    // but it opens an app
    override val acts = true

    override suspend fun run(args: HostArgs): HostResult {
        val (label, pkg) = recogniser(context) ?: return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null || !context.launch(intent)) return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        return HostResult.Ok(cards = listOf(ChatCard.OpenedApp(label, pkg, null)), leaves = true)
    }

    companion object {
        /** Name and package of the app that listens, when it is on this phone. */
        fun recogniser(context: Context): Pair<String, String>? = FavoritesService(context).launchableApps().firstOrNull { it.first.contains("audile", ignoreCase = true) }
    }
}
