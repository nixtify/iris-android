package app.iris.agent.host

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.capabilities.HostArgs
import app.iris.capabilities.json
import app.iris.capabilities.launch
import app.iris.skills.ContactsService
import app.iris.skills.ContactsService.CallResult
import app.iris.skills.FavoritesService
import app.iris.skills.FuzzyTitle
import com.anisync.android.R
import org.json.JSONObject
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

/** What takes the user somewhere else: a call, a favorite, the app that recognises a song. A name that fits several is asked back with the choices. */
internal class LaunchActions(private val context: Context) {
    private val favorites = FavoritesService(context)
    private val contacts = ContactsService(context)

    val actions: Map<String, HostAction> = mapOf(
        "song.recognize" to { recognizeSong() },
        "call.start" to { call(it.required("contact")) },
        "favorite.list" to { listFavorites() },
        "favorite.run" to { runFavorite(it.required("name")) },
    )

    /**
     * A favorite the user marked "ask first" waits for a yes, whoever asks for it. When the name is only similar to it there is
     * nothing to ask yet: [runFavorite] offers the real name, and the call with that one asks.
     */
    fun asksFirst(a: HostArgs): Boolean = (favorite(a.required("name")) as? Aim.Hit)?.value?.confirm == true

    /** Iris recognises nothing itself: the app Audile listens and shows the song. */
    private fun HostTurn.recognizeSong(): JSONObject =
        favorites.launchableApps().firstOrNull { it.first.contains("audile", ignoreCase = true) }?.let { open(it) } ?: failure("unavailable")

    private fun HostTurn.open(app: Pair<String, String>): JSONObject {
        val (label, pkg) = app
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return failure("failed")
        if (!context.launch(intent)) return failure("failed")
        showLeaving(ChatCard.OpenedApp(label, pkg, null))
        return success().put("app", label)
    }

    private suspend fun HostTurn.call(who: String): JSONObject {
        if (!contacts.permitted) return failure("denied")
        val aim = contactTargets(contacts.entries(), string(R.string.agent_contact_no_label)).aim(who) { all ->
            val similar = ContactsService.similar(who, all.map { it.value })
            similar.mapNotNull { entry -> all.firstOrNull { it.value == entry } }
        }
        val (entry, name) = when (aim) {
            is Aim.Unknown -> return failure("not_found")
            is Aim.Offer -> { if (aim.found.size > 1) show(ChatCard.Contacts(aim.found)); return ambiguous(aim.choices) }
            is Aim.Hit -> aim
        }
        val result = contacts.call(entry.number)
        if (result == CallResult.FAILED) return failure("failed")
        showLeaving(ChatCard.Contacts(listOf(entry)))
        // without the call permission the dialer opens with the number, and the user still has to press call
        return success().put("contact", name).apply { if (result != CallResult.DIRECT) put("dialer_opened", true) }
    }

    private fun favorite(name: String): Aim<UserAction> = favoriteTargets(favorites.all()).aim(name) { all ->
        val matched = favorites.match(name)?.action
        val best = if (matched == null) FuzzyTitle.best(name, all.map { it.value.name }) else null
        all.filter { if (matched != null) it.value.id == matched.id else it.value.name == best }
    }

    private fun HostTurn.listFavorites(): JSONObject {
        val all = favorites.all()
        if (all.isNotEmpty()) show(ChatCard.Apps(all.map { a -> ChatCard.Apps.Item(a.name, a.aliases.firstOrNull(), a.app(), a.link()) }))
        return success().put("favorites", all.json { JSONObject().put("name", it.name).put("kind", if (it.type == UserActionType.OPEN_URL) "link" else "app") })
    }

    private fun HostTurn.runFavorite(name: String): JSONObject {
        val action = when (val aim = favorite(name)) {
            is Aim.Unknown -> return failure("not_found")
            // one that needs no yes opens for a similar name too: the answer says which one it was
            is Aim.Offer -> aim.found.singleOrNull()?.takeIf { !it.confirm } ?: return ambiguous(aim.choices)
            is Aim.Hit -> aim.value
        }
        if (!favorites.run(action)) return failure("failed")
        showLeaving(ChatCard.OpenedApp(action.name, action.app(), action.link()))
        return success().put("name", action.name)
    }

    private fun UserAction.app() = target.takeIf { type == UserActionType.OPEN_APP }
    private fun UserAction.link() = target.takeIf { type == UserActionType.OPEN_URL }
}
