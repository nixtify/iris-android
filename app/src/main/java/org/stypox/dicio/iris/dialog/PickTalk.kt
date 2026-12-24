package org.stypox.dicio.iris.dialog

import org.stypox.dicio.iris.nlu.Normalizer

/**
 * Choosing among options Iris just offered (several numbers for one contact, several apps, several songs): "the second one", "the last", "the work number",
 * the name, "the other one". Generic: it works on any list of [Entity] with a title and optional "label" attribute.
 *
 * Name and label count together and in whole words: "Else mobil" is the mobile number of Else, and "Anna" is not Hanna. When several options fit,
 * none of them is chosen.
 */
object PickTalk {
    private val ordinals = mapOf(
        "erste" to 1, "ersten" to 1, "first" to 1, "1" to 1, "zweite" to 2, "zweiten" to 2, "second" to 2, "2" to 2, "dritte" to 3, "dritten" to 3, "third" to 3, "3" to 3,
        "vierte" to 4, "vierten" to 4, "fourth" to 4, "4" to 4, "fünfte" to 5, "fünften" to 5, "fifth" to 5, "5" to 5,
    )
    private val last = Regex("letzte[nrs]?|last")
    private val other = Regex("andere[nrs]?|other")
    private val endings = setOf("", "e", "en", "er", "nummer", "snummer")
    private val theOne = Regex("^the (.+) one\\b", RegexOption.IGNORE_CASE)   // "the mobile one"
    private val not = Regex("nicht|kein(?:e[nmrs]?)?|außer|not|none|neither|except")

    /** Words around a choice that name nothing themselves. A word that is missing here costs a question, a word too many could cost a wrong call. */
    private val around by lazy {
        words(
            "der die das den dem von vom bei am an auf mit bitte mal dann also nummer telefonnummer nimm ruf rufe wähle ich möchte meine meinen " +
                "the a number of at on please then call dial take i want my it",
        ).toSet()
    }
    private val yes by lazy { words("ja jo jep jawohl klar genau richtig stimmt gerne okay ok mach yes yeah yep sure right correct do").toSet() }

    /** In the request itself, where any other word can be a name: "Frau Klar" is not Frau Muster. */
    private val articles by lazy { words("der die das den dem mein meine meinen meinem meiner the my").toSet() }

    /** What an answer leaves of the options: their indices [left], and whether every word of it was understood ([sure]). */
    class Answer(val left: List<Int>, val sure: Boolean)

    /** The index chosen, or null if the sentence does not choose one. */
    fun pick(text: String, items: List<Entity>): Int? = read(text, items).left.singleOrNull()

    /** The options that [text] may mean: none when it names none of them or says which one it is not. */
    fun read(text: String, items: List<Entity>): Answer {
        val said = words(text.replace(theOne, "$1"))
        if (said.isEmpty() || said.size > 8 || said.any(not::matches)) return Answer(emptyList(), false)
        val telling = said.filter { it !in around }
        named(telling, items) { word, item -> word names item }?.let { left ->
            // "1: Taxi 2, 2: Taxi 1": "die 1" may be the first or Taxi 1, so both are left
            val place = position(text, items) ?: said.firstNotNullOfOrNull { ordinals[it] }?.minus(1)?.takeIf { it in items.indices }
            if (place != null && place !in left && telling.all { word -> isPosition(word) || items.none { word names it } }) return Answer((left + place).sorted(), false)
            return Answer(left, left.all { i -> said.all { it names items[i] || it in around || it in yes } })
        }
        position(text, items)?.let { return Answer(listOf(it), telling.all { isPosition(it) || it in yes }) }
        return Answer(named(telling, items) { word, item -> word resembles item } ?: named(said, items) { word, item -> word names item }.orEmpty(), false)
    }

    /**
     * True if [text] names [item] and nothing else: every word is a whole word of its title or its label, and one is of the title.
     * "Oma" says "Oma Erika", "Anna" does not say "Hanna".
     */
    fun says(text: String, item: Entity): Boolean {
        val said = words(text)
        return said.any { it in words(item.title) } && said.all { it names item || it in articles }
    }

    /** True if [text] is a yes to [item] and nothing else. "Ja, Anna" is no yes to Hanna, and a name alone is none either. */
    fun agrees(text: String, item: Entity): Boolean {
        val said = words(text)
        return said.any { it in yes } && said.all { it in yes || it in around || it names item }
    }

    /** True if [text] is about one of [items], whether it chooses it or not: "nicht Else", "die vierte" of three. A "ja, aber ..." is about one too. */
    fun concerns(text: String, items: List<Entity>): Boolean = words(text).any { word -> isPosition(word) || word in yes || items.any { word names it } && word !in around }

    /** The options that have every word that any of them has, and among these the ones whose whole title was said. Null: no word belongs to an option. */
    private fun named(said: List<String>, items: List<Entity>, has: (String, Entity) -> Boolean): List<Int>? {
        val known = said.filter { word -> items.any { has(word, it) } }
        if (known.isEmpty()) return null
        val fitting = items.indices.filter { i -> known.all { has(it, items[i]) } }
        return fitting.filter { i -> words(items[i].title).let { it.isNotEmpty() && known.containsAll(it) } }.ifEmpty { fitting }
    }

    /** The place in the list. Read from the words as spoken ("one" must not become the number 1). */
    private fun position(text: String, items: List<Entity>): Int? {
        val raw = text.lowercase().split(gaps)
        val n = when {
            raw.any(last::matches) -> items.size
            items.size == 2 && raw.any(other::matches) -> 2
            else -> raw.firstNotNullOfOrNull { ordinals[it] } ?: return null
        }
        return (n - 1).takeIf { it in items.indices }
    }

    private fun isPosition(word: String) = word in ordinals || last.matches(word) || other.matches(word)

    /** A label may have an ending: "die private", "Arbeitsnummer". Any other longer word is another word: "Arbeitsamt" is not the number at work. */
    private infix fun String.names(item: Entity): Boolean = this in words(item.title) || label(item).any { startsWith(it) && drop(it.length) in endings }

    /** "Untis" for "UntisMobile", "Arbeitskalender" for "Arbeit". */
    private infix fun String.resembles(item: Entity): Boolean =
        this names item || (words(item.title) + label(item)).any { minOf(it.length, length) >= 4 && (it.startsWith(this) || startsWith(it)) }

    private fun label(item: Entity): List<String> = words(item.attrs["label"].orEmpty())

    private fun words(text: String): List<String> = Normalizer.normalize(text).split(gaps).filter { it.isNotEmpty() }

    private val gaps = Regex("[^\\p{L}\\p{N}]+")
}
