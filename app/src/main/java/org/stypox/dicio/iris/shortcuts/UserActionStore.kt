package org.stypox.dicio.iris.shortcuts

import android.content.Context
import app.iris.undo.Deleted
import app.iris.undo.withBack
import org.json.JSONArray

object UserActionStore {
    private const val STORE="iris-user-actions"
    private var cachedRaw: String?=null
    private var cachedActions: List<UserAction> = emptyList()
    @Synchronized fun all(context: Context): List<UserAction> {
        val raw=context.getSharedPreferences(STORE,0).getString("actions","[]") ?: "[]"
        if(raw==cachedRaw)return cachedActions
        val actions=runCatching { val a=JSONArray(raw);(0 until minOf(a.length(),100)).mapNotNull { UserAction.parse(a.getJSONObject(it)) } }.getOrDefault(emptyList())
        cachedRaw=raw;cachedActions=actions;return actions
    }
    @Synchronized fun save(context: Context,action: UserAction): Boolean {
        if(!action.valid())return false
        val current=all(context).filter { it.id!=action.id }
        if(!fits(action,current))return false
        write(context,current+action);return true
    }
    /** There is room, and none of its phrases opens something else already. */
    private fun fits(action: UserAction,current: List<UserAction>): Boolean = current.size<100 &&
        action.aliases.none { alias -> current.any { old -> old.aliases.any { UserActionMatcher.key(it)==UserActionMatcher.key(alias) } } }
    @Synchronized fun remove(context: Context,id: String): Deleted<UserAction> {
        val before = all(context)
        val (gone, left) = before.partition { it.id == id }
        write(context, left)
        return Deleted(gone, before)
    }
    /** Undoes [remove]: back in its old place. Answers how many found none, because their phrase opens something else by now or the list is full. */
    @Synchronized fun putBack(context: Context, deleted: Deleted<UserAction>): Int {
        val (fit, lost) = deleted.gone.filter { it !in all(context) }.partition { fits(it, all(context)) }
        write(context, fit.fold(all(context)) { list, action -> list.withBack(action, deleted.before) })
        return lost.size
    }
    private fun write(context: Context,actions: List<UserAction>) {
        val a=JSONArray();actions.forEach { a.put(it.json()) }
        context.getSharedPreferences(STORE,0).edit().putString("actions",a.toString()).apply()
        cachedRaw=null
    }
}
