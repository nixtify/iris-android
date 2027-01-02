package app.iris.capabilities.favorite

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.capabilities.Aim
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.Prepared
import app.iris.capabilities.favoriteTargets
import app.iris.capabilities.hit
import app.iris.capabilities.json
import app.iris.skills.FavoritesService
import app.iris.skills.FuzzyTitle
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import org.json.JSONObject
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

private val UserAction.app: String? get() = target.takeIf { type == UserActionType.OPEN_APP }
private val UserAction.link: String? get() = target.takeIf { type == UserActionType.OPEN_URL }

/** The favorites to pick from. */
internal fun List<UserAction>.card() = ChatCard.Apps(map { ChatCard.Apps.Item(it.name, it.aliases.firstOrNull(), it.app, it.link) })

/** The one that was opened. */
internal fun UserAction.openedCard() = ChatCard.OpenedApp(name, app, link)

/** The apps and websites the user gave a phrase of their own. */
internal class FavoriteList @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "favorite.list"
    override val endsWithTurn = true

    override suspend fun run(args: HostArgs): HostResult {
        val all = FavoritesService(context).all()
        val data = JSONObject().put("favorites", all.json { JSONObject().put("name", it.name).put("kind", if (it.type == UserActionType.OPEN_URL) "link" else "app") })
        return HostResult.Ok(data, if (all.isEmpty()) emptyList() else listOf(all.card()))
    }
}

/** Opens a favorite. */
internal class FavoriteRun @Inject constructor(@ApplicationContext context: Context) : Capability {
    override val action = "favorite.run"
    override val opensApp = true
    private val favorites = FavoritesService(context)

    /** One the user marked "ask first" waits for a yes, whoever asks for it. */
    override suspend fun prepare(args: HostArgs): Prepared {
        val (favorite, name) = find(args, asking = true) { return Prepared.Refused(it) }
        return if (favorite.confirm) Prepared.Ready(ask = true, args = mapOf("name" to name)) else Prepared.Ready()
    }

    override suspend fun run(args: HostArgs): HostResult {
        val favorite = find(args, asking = false) { return it }.value
        if (!favorites.run(favorite)) return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        return HostResult.Ok(JSONObject().put("name", favorite.name), listOf(favorite.openedCard()), leaves = true)
    }

    private inline fun find(args: HostArgs, asking: Boolean, refuse: (HostResult.Failed) -> Nothing): Aim.Hit<UserAction> {
        val name = args.required("name")
        val aim = favoriteTargets(favorites.all()).aim(name) { all ->
            val matched = favorites.match(name)?.action
            val best = if (matched == null) FuzzyTitle.best(name, all.map { it.value.name }) else null
            all.filter { if (matched != null) it.value.id == matched.id else it.value.name == best }
        }
        // one that needs no yes opens for a similar name too: the answer says which one it was
        val freely = aim is Aim.Offer && !aim.found.first().confirm
        return aim.hit(asking || freely, refuse = refuse)
    }
}
