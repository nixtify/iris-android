package org.stypox.dicio.iris.shortcuts

import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.actions.WebAddress
import org.stypox.dicio.iris.dialogue.DialogReply
import org.stypox.dicio.iris.language.CommandCorrections
import org.stypox.dicio.iris.language.UtteranceEnvelope

/** Data only: users cannot install code, shell commands or arbitrary Android services. */
enum class UserActionType { OPEN_APP, OPEN_URL, APP_SHORTCUT }
data class UserAction(val id: String,val name: String,val aliases: List<String>,val type: UserActionType,
    val target: String,val packageName: String="",val confirm: Boolean=true) {
    fun valid(): Boolean = id.length in 1..80 && name.length in 1..80 && aliases.size in 1..10 && aliases.all { it.length in 2..120 } &&
        when(type) {
            UserActionType.OPEN_APP -> target.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+"))
            UserActionType.OPEN_URL -> WebAddress.parse(target)!=null
            UserActionType.APP_SHORTCUT -> packageName.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+")) && target.length in 1..8192
        }
    fun json()=JSONObject().put("id",id).put("name",name).put("aliases",JSONArray(aliases)).put("type",type.name).put("target",target).put("package",packageName).put("confirm",confirm)
    companion object {
        fun parse(raw: JSONObject): UserAction? = runCatching {
            UserAction(raw.getString("id"),raw.getString("name"),raw.getJSONArray("aliases").let { a -> (0 until a.length()).map { a.getString(it) } },UserActionType.valueOf(raw.getString("type")),raw.getString("target"),raw.optString("package"),raw.optBoolean("confirm",true)).takeIf { it.valid() }
        }.getOrNull()
    }
}
data class UserActionMatch(val action: UserAction,val approximate: Boolean)
object UserActionMatcher {
    fun key(text: String): String {
        val clean=DialogReply.normalize(UtteranceEnvelope.clean(text)).let { c ->
            // "öffne meine Anime App" and "open my anime app" mean the alias "Anime".
            c.replace(Regex("^(?:öffne|starte|open|launch|start)\\s+(?:(?:meine|mein|die|den|das|my|the)\\s+)?"),"").replace(Regex("\\s+(?:app|anwendung|application)$"),"").ifBlank { c }
        }
        return when {
            clean.startsWith("führe die aktion ")->clean.removePrefix("führe die aktion ").removeSuffix(" aus")
            clean.startsWith("führe aktion ")->clean.removePrefix("führe aktion ").removeSuffix(" aus")
            clean.startsWith("führe ")->clean.removePrefix("führe ").removeSuffix(" aus")
            clean.startsWith("starte aktion ")->clean.removePrefix("starte aktion ")
            else->clean.removePrefix("run action ")
        }
    }
    fun match(input: String,actions: List<UserAction>): UserActionMatch? {
        val query=key(input)
        val exact=actions.filter { a -> a.aliases.any { key(it)==query } }
        if(exact.size==1)return UserActionMatch(exact.single(),false)
        if(exact.isNotEmpty() || query.length<6 || query.length>120)return null
        val candidates=actions.filter { a -> a.aliases.any { alias ->
            val left=query.split(' ');val right=key(alias).split(' ')
            left.size==right.size && left.zip(right).all { (x,y) -> x==y || x.length>=4 && y.length>=4 && CommandCorrections.distanceAtMostOne(x,y) }
        } }
        return candidates.singleOrNull()?.let { UserActionMatch(it,true) }
    }
}
