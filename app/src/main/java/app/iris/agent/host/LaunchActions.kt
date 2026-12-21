package app.iris.agent.host

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.skills.AppMatch
import app.iris.skills.ContactsService
import app.iris.skills.ContactsService.CallResult
import app.iris.skills.FavoritesService
import app.iris.skills.FuzzyTitle
import org.json.JSONObject
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

/** What takes the user somewhere else: an app, a call, a favorite. A name that fits several is asked back with the choices. */
internal class LaunchActions(private val context: Context, private val offered: OfferedChoices) {
    private val favorites = FavoritesService(context)
    private val contacts = ContactsService(context)

    val actions: Map<String, HostAction> = mapOf(
        "app.open" to { openApp(it.required("app")) },
        "song.recognize" to { recognizeSong() },
        "call.start" to { call(it.required("contact")) },
        "favorite.list" to { listFavorites() },
        "favorite.run" to { runFavorite(it.required("name")) },
    )

    /** A favorite the user marked "ask first" waits for a yes, whoever asks for it. */
    fun asksFirst(a: HostArgs): Boolean = favoritesFor(a.required("name")).singleOrNull()?.confirm == true

    private fun HostTurn.openApp(name: String): JSONObject {
        val apps = favorites.launchableApps()
        val picked = offered.picked("app", name)?.let { choice -> apps.firstOrNull { it.first == choice } }
        val candidates = if (picked != null) listOf(picked) else AppMatch.candidates(context, name, apps)
        if (candidates.isEmpty()) return failure("not_found")
        if (candidates.size > 1) {
            show(ChatCard.Apps(candidates.map { (label, pkg) -> ChatCard.Apps.Item(label, null, pkg, null) }))
            return offered.ambiguous("app", candidates.map { it.first })
        }
        return open(candidates.single())
    }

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
        fun name(e: ChatCard.Contacts.Entry) = e.name + e.label?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        val choice = offered.picked("contact", who)
        // a choice reads "Name (Mobil)"; the search knows only the name
        val found = contacts.find(choice?.substringBeforeLast(" (") ?: who)
        val entry = found.firstOrNull { name(it) == choice } ?: when (found.size) {
            0 -> return failure("not_found")
            1 -> found.single()
            else -> { show(ChatCard.Contacts(found)); return offered.ambiguous("contact", found.map(::name)) }
        }
        val result = contacts.call(entry.number)
        if (result == CallResult.FAILED) return failure("failed")
        showLeaving(ChatCard.Contacts(listOf(entry)))
        // without the call permission the dialer opens with the number, and the user still has to press call
        return success().put("contact", name(entry)).apply { if (result != CallResult.DIRECT) put("dialer_opened", true) }
    }

    private fun favoritesFor(name: String): List<UserAction> {
        val all = favorites.all()
        offered.picked("favorite", name)?.let { choice -> all.filter { it.name == choice }.takeIf { it.isNotEmpty() }?.let { return it.take(1) } }
        val exact = all.filter { a -> a.name.equals(name, true) || a.aliases.any { it.equals(name, true) } }
        if (exact.isNotEmpty()) return exact
        favorites.match(name)?.let { return listOf(it.action) }
        val best = FuzzyTitle.best(name, all.map { it.name }) ?: return emptyList()
        return all.filter { it.name == best }
    }

    private fun HostTurn.listFavorites(): JSONObject {
        val all = favorites.all()
        if (all.isNotEmpty()) show(ChatCard.Apps(all.map { a -> ChatCard.Apps.Item(a.name, a.aliases.firstOrNull(), a.app(), a.link()) }))
        return success().put("favorites", all.json { JSONObject().put("name", it.name).put("kind", if (it.type == UserActionType.OPEN_URL) "link" else "app") })
    }

    private fun HostTurn.runFavorite(name: String): JSONObject {
        val found = favoritesFor(name)
        val action = when (found.size) {
            0 -> return failure("not_found")
            1 -> found.single()
            else -> return offered.ambiguous("favorite", found.map { it.name })
        }
        if (!favorites.run(action)) return failure("failed")
        showLeaving(ChatCard.OpenedApp(action.name, action.app(), action.link()))
        return success().put("name", action.name)
    }

    private fun UserAction.app() = target.takeIf { type == UserActionType.OPEN_APP }
    private fun UserAction.link() = target.takeIf { type == UserActionType.OPEN_URL }
}
