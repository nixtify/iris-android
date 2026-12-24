package app.iris.skills

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.iris.undo.Deleted
import java.util.Locale
import org.stypox.dicio.iris.actions.WebAddress
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionMatch
import org.stypox.dicio.iris.shortcuts.UserActionMatcher
import org.stypox.dicio.iris.shortcuts.UserActionStore
import org.stypox.dicio.iris.shortcuts.UserActionType

/**
 * Favorites: phrases you define that open one of your apps or websites ("open my anime app"). They are plain data, no
 * code and no commands, and by default Iris asks before running one. The reply says "handed over", because Android does
 * not tell Iris whether the app really came up.
 */
class FavoritesService(private val context: Context) {
    fun all(): List<UserAction> = UserActionStore.all(context)
    fun match(input: String): UserActionMatch? = UserActionMatcher.match(input, all())
    fun save(action: UserAction): Boolean = UserActionStore.save(context, action)
    fun remove(id: String): Deleted<UserAction> = UserActionStore.remove(context, id)
    fun putBack(deleted: Deleted<UserAction>): Int = UserActionStore.putBack(context, deleted)

    /** Opens the target. True only if Android accepted the intent. */
    fun run(action: UserAction): Boolean = try {
        val intent = when (action.type) {
            UserActionType.OPEN_APP -> context.packageManager.getLaunchIntentForPackage(action.target)
            UserActionType.OPEN_URL -> WebAddress.parse(action.target)?.let { Intent(Intent.ACTION_VIEW, Uri.parse(it)) }
            UserActionType.APP_SHORTCUT -> null
        }
        if (intent == null) false else { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
    } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }

    /** Apps with a launcher icon, for the picker: label and package, sorted. */
    fun launchableApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(main, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .filter { it.second != context.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase(Locale.ROOT) }
    }
}
