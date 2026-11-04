package org.stypox.dicio.iris.shortcuts

import android.content.Context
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
        if(current.size>=100 || action.aliases.any { alias -> current.any { old -> old.aliases.any { UserActionMatcher.key(it)==UserActionMatcher.key(alias) } } })return false
        write(context,current+action);return true
    }
    @Synchronized fun remove(context: Context,id: String) { write(context,all(context).filter { it.id!=id }) }
    private fun write(context: Context,actions: List<UserAction>) {
        val a=JSONArray();actions.forEach { a.put(it.json()) }
        context.getSharedPreferences(STORE,0).edit().putString("actions",a.toString()).apply()
        cachedRaw=null
    }
}
