package app.iris.assistant

import app.iris.core.CoreBridge
import app.iris.log.IrisLog
import app.iris.skills.FavoritesService
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

/**
 * The user's own phrases (favorites): exact data, not language, so they run before the network decides. An action marked
 * "confirm" waits for a yes ([Pending.RunAction]).
 */
internal class FavoriteAnswers(private val favorites: FavoritesService, private val conv: Conversation, private val log: TurnLog) {

    /** "Which favorites do I have?" or one of the user's phrases; null for any other sentence. */
    suspend fun answer(text: String, say: Say): Reply? {
        if (favoritesList.matches(text.trim().trimEnd('.', '!', '?'))) {
            conv.pending = null
            log.skill = "favorites"
            val all = favorites.all()
            if (all.isEmpty()) return Reply(say(Situation.FAVORITES_EMPTY, emptyMap()))
            val items = all.map { a ->
                ChatCard.Apps.Item(a.name, a.aliases.firstOrNull(), a.target.takeIf { a.type == UserActionType.OPEN_APP }, a.target.takeIf { a.type == UserActionType.OPEN_URL })
            }
            val spoken = say(Situation.FAVORITES_LIST, mapOf("items" to all.joinToString(", ") { it.name }))
            return Reply(spoken, card = ChatCard.Apps(items), spoken = spoken, quiet = true)
        }
        if (conv.pending != null) return null
        val m = favorites.match(text) ?: return null
        log.skill = "favorite"
        if (!m.action.confirm) return run(m.action, say)
        conv.pending = Pending.RunAction(m.action)
        return Reply(say(Situation.USER_ACTION_CONFIRM, mapOf("action" to m.action.name)))
    }

    /** [text] is one of the phrases the user made up themselves. */
    fun knows(text: String): Boolean = favorites.match(text) != null

    suspend fun run(action: UserAction, say: Say): Reply {
        val ok = favorites.run(action)
        if (ok) CoreBridge.actedElsewhere("favorite.run", "name" to action.name)
        IrisLog.d("Assistant", "favorite run ok=$ok")
        return if (ok) Reply(say(Situation.ACTION_SENT, mapOf("action" to action.name)), quiet = true, card = ChatCard.OpenedApp(action.name, action.target.takeIf { action.type == UserActionType.OPEN_APP }, if (action.type == UserActionType.OPEN_URL) action.target else null))
        else Reply(say(Situation.ERROR, mapOf("reason" to action.name)), ok = false)
    }

    private val favoritesList = Regex("(?iu)^(?:(?:welche|was sind|zeig mir|nenn mir|nenne mir|liste|lies mir)\\s+(?:mir\\s+)?(?:meine\\s+|deine\\s+)?(?:favoriten|favoriten apps|favoriten app|lieblings apps|lieblingsapps|lieblings app|eigenen aktionen|aktionen)(?:\\s+auf|\\s+vor|\\s+habe ich|\\s+hab ich|\\s+gibt es)?|(?:hast|kennst) du meine (?:app )?(?:favoriten|lieblings apps)|what are my (?:favorites|favourites|favorite apps|actions)|show (?:me )?my (?:favorites|favourites|actions)|list my (?:favorites|favourites|actions)|which favorites do i have)$")
}
