package app.iris.lists

/** A list with everything on it, as its own order says. An item stands before those below it, which are one [ListItem.depth] deeper. */
data class ItemList(val id: String, val name: String, val items: List<ListItem>) {
    val open get() = items.count { !it.done }

    /** What is done goes below what is open. Items below another one stay with it. */
    val shown: List<ListItem> by lazy {
        val families = mutableListOf<MutableList<ListItem>>()
        items.forEach { if (it.depth == 0 || families.isEmpty()) families += mutableListOf(it) else families.last() += it }
        families.sortedBy { it.first().done }.flatten()
    }

    /** What goes when everything done is cleared away: not what lies below another one of them, because that goes with it. */
    val doneOnTop: List<ListItem> get() {
        val done = items.filter { it.done }.mapTo(HashSet()) { it.id }
        return items.filter { it.done && it.parent !in done }
    }
}

/** [amount] is how much of it, with its unit; [section] the part of the list it stands in. Each of these texts may be empty. */
data class ListItem(
    val id: String, val title: String, val done: Boolean = false, val amount: String = "", val remark: String = "", val section: String = "",
    val parent: String? = null, val depth: Int = 0,
) {
    /** The line below the title. */
    val detail: String get() = listOf(amount, remark, section).filter(String::isNotEmpty).joinToString(" · ")
}

/** An item as it was opened to be changed, on the list called [list]. */
data class OpenedItem(val id: String, val title: String, val list: String)
