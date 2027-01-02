package app.iris.tasks

import android.content.Context
import androidx.core.content.edit

/** What the app itself keeps of a list, because it is about this phone and not about the list: what is folded, and where the last item went. */
internal interface TaskKept {
    fun folded(list: String): Set<String>
    fun fold(list: String, sections: Set<String>)
    /** The section that was written to last; null above all of them. */
    fun target(list: String): String?
    fun aim(list: String, section: String?)
}

internal class TaskPrefs(context: Context) : TaskKept {
    private val prefs = context.applicationContext.getSharedPreferences("iris-tasks", Context.MODE_PRIVATE)
    override fun folded(list: String): Set<String> = prefs.getStringSet("folded:$list", null).orEmpty().toSet()
    override fun fold(list: String, sections: Set<String>) = prefs.edit { if (sections.isEmpty()) remove("folded:$list") else putStringSet("folded:$list", sections) }
    override fun target(list: String): String? = prefs.getString("target:$list", null)
    override fun aim(list: String, section: String?) = prefs.edit { if (section == null) remove("target:$list") else putString("target:$list", section) }
}
