package app.iris.tasks

import android.content.Context
import app.iris.core.CoreWorkspace.Part
import app.iris.lists.ListFixtures
import app.iris.notes.Answer
import app.iris.notes.NotesCore
import app.iris.notes.change
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Invented lists in the core's store. */
internal class StoredTasks(private val context: Context) {
    val core = CoreTasks(context)

    fun clear() { ListFixtures(context).clear(); context.getSharedPreferences("iris-tasks", Context.MODE_PRIVATE).edit().clear().commit() }

    fun list(name: String, color: TaskColor = TaskColor.NONE) = core.createList(name, color).made()
    fun section(list: String, name: String) = core.createSection(list, name).made()
    fun add(list: String, vararg titles: String, section: String? = null): List<String> = (core.add(titles.toList(), Spot(list, section)) as Answer.Done).made
    fun below(item: String, title: String) = apply(change("item.create", "parent_id" to item, "title" to title)).made()
    fun set(item: String, vararg fields: Pair<String, Any?>) = apply(change("item.update", "id" to item, "content" to JSONObject(fields.toMap())))
    fun due(day: LocalDate, time: String? = null): JSONObject = JSONObject().put("date", "$day").also { if (time != null) it.put("time", time).put("zone", java.time.ZoneId.systemDefault().id) }
    fun tag(item: String, vararg tags: String) = apply(change("item.tag", "id" to item, "add" to JSONArray(tags.toList())))
    fun titles(list: String): List<List<String>> = core.list(list)!!.contents.groups.map { group -> group.map { it.title } }
    fun done(list: String) = core.list(list)!!.contents.all.filter { it.done }.map { it.title }
    private fun apply(what: JSONObject) = NotesCore(context, Part.Lists).apply(what)
    private fun Answer.made() = (this as Answer.Done).made.single()

    /** A list for two shops. */
    fun shopping(): String {
        val list = list("Einkauf", TaskColor.GREEN)
        val market = section(list, "Supermarkt"); val baker = section(list, "Bäcker")
        val (flour, milk, apples) = add(list, "Mehl", "Hafermilch", "Äpfel", section = market)
        set(flour, "quantity" to 2, "unit" to "kg"); set(milk, "quantity" to 3, "unit" to "Packungen", "remark" to "im Angebot"); set(apples, "priority" to 3)
        set(add(list, "Brötchen", section = baker).single(), "quantity" to 15, "remark" to "die mit Körnern")
        add(list, "Geschenkpapier", "Batterien")
        return list
    }

    fun school(): String {
        val list = list("Schule", TaskColor.BLUE); val today = LocalDate.now()
        val (words, talk, book) = add(list, "Vokabeln Unit 4", "Referat über Gezeiten", "Buch zurückgeben")
        set(words, "due" to due(today.minusDays(5)), "priority" to 3); set(talk, "due" to due(today.plusDays(1), "08:00"), "priority" to 2); tag(book, "Bibliothek")
        core.tick(listOf(below(talk, "Quellen suchen")), true, null); set(below(talk, "Folien bauen"), "due" to due(today.minusDays(1)))
        set(add(list, "Aufgabe 4b und 5", section = section(list, "Mathe")).single(), "due" to due(today.minusDays(2)))
        return list
    }
}
