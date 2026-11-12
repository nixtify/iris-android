package org.stypox.dicio.iris.dialog

import org.stypox.dicio.iris.nlu.Normalizer

/**
 * Choosing among options Iris just offered (several numbers for one contact, several apps, several songs): "the second one", "the last", "the work number",
 * the name, "the other one". Generic: it works on any list of [Entity] with a title and optional "label" attribute.
 */
object PickTalk {
    private val ordinals = mapOf(
        "erste" to 1, "ersten" to 1, "first" to 1, "1" to 1, "zweite" to 2, "zweiten" to 2, "second" to 2, "2" to 2, "dritte" to 3, "dritten" to 3, "third" to 3, "3" to 3,
        "vierte" to 4, "vierten" to 4, "fourth" to 4, "4" to 4, "fünfte" to 5, "fünften" to 5, "fifth" to 5, "5" to 5,
    )

    /** The index chosen, or null if the sentence does not choose one. */
    fun pick(text: String, items: List<Entity>): Int? {
        if (items.isEmpty()) return null
        val raw = text.lowercase().trim().trimEnd('.', '!', '?')   // ordinals are read from the words as spoken ("one" must not become the number 1)
        val t = Normalizer.normalize(text).trim().trimEnd('.', '!', '?')
        if (t.isEmpty() || t.split(' ').size > 8) return null
        Regex("\\b(letzte[nrs]?|last)\\b").find(t)?.let { return items.lastIndex }
        if (items.size == 2 && Regex("\\b(?:andere[nrs]?|other|second one|zweite)\\b").containsMatchIn(t)) return 1
        ordinals.entries.firstOrNull { (w, _) -> w.any { it.isLetter() } && Regex("\\b$w\\b").containsMatchIn(raw) }?.value?.let { n -> if (n - 1 in items.indices) return n - 1 }
        Regex("(?:^|\\s)(?:nummer |number |nr\\.? )?([1-5])\\.?(?:\\s|$)").find(raw)?.groupValues?.get(1)?.toIntOrNull()?.let { n -> if (n - 1 in items.indices) return n - 1 }
        // by label ("Arbeit", "Mobil", "work") or by title
        items.indices.firstOrNull { i -> items[i].attrs["label"]?.let { l -> l.isNotBlank() && t.contains(Normalizer.normalize(l)) } == true }?.let { return it }
        items.indices.firstOrNull { i -> Normalizer.normalize(items[i].title).let { n -> n.isNotBlank() && (t.contains(n) || n.contains(t) && t.length >= 4) } }?.let { return it }
        return null
    }
}
