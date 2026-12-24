package app.iris.capabilities

import app.iris.assistant.ChatCard
import app.iris.skills.PhoneNumbers
import app.iris.skills.WatchingItem
import java.text.Normalizer
import java.util.Locale
import org.stypox.dicio.iris.shortcuts.UserAction

/**
 * One thing a request can mean, and what it goes by. The first of the [names] that nothing else has is the one it is offered
 * and reported under, so the best one for the user comes first.
 */
internal class Target<T>(val value: T, names: List<String>) {
    val names: List<String> = names.map(::oneLine).filter { it.isNotEmpty() }.distinct()
    /** The [names] in the form in which they are compared, in the same order. */
    val keys: List<String> = this.names.map(::sameName)
    val looseKeys: List<String> = keys.map(::withoutFrame)
}

/** What a name leads to. Only [Hit] may be acted on. */
internal sealed interface Aim<out T> {
    /** Exactly one thing has exactly this name; [name] is the one to report. */
    data class Hit<T>(val value: T, val name: String) : Aim<T>
    /** Several have the name, or some are only similar: the model asks and calls again with one of the [choices]. */
    data class Offer<T>(val found: List<T>, val choices: List<String>) : Aim<T>
    data object Unknown : Aim<Nothing>

    /**
     * What the user is asked about ([asking]): a single similar thing will do there, because the question has its real name and the call
     * after the yes comes with that. Without a question only the exact name counts.
     */
    fun onlyOne(asking: Boolean): Aim<T> = if (asking && this is Offer && found.size == 1) Hit(found.single(), choices.single()) else this
}

/**
 * The one thing that a capability asks about ([asking]) or acts on; [refuse] gets the reason when there is none ([none]) or several,
 * with [cards] of what was found.
 */
internal inline fun <T> Aim<T>.hit(
    asking: Boolean, none: HostResult.Failed = HostResult.Failed(HostResult.Code.NOT_FOUND), cards: (List<T>) -> List<ChatCard> = { emptyList() }, refuse: (HostResult.Failed) -> Nothing,
): Aim.Hit<T> = when (val one = onlyOne(asking)) {
    is Aim.Unknown -> refuse(none)
    is Aim.Offer -> refuse(HostResult.Failed(HostResult.Code.AMBIGUOUS, one.choices, cards = cards(one.found)))
    is Aim.Hit -> one
}

/**
 * The rule for everything the user is asked about first: the yes was to a name, so only the one thing with exactly that name
 * may be touched. What the question is about is looked up before it is asked ([Aim.onlyOne]); if the call comes with a name that is
 * merely similar all the same, that is offered and nothing happens. Nothing is remembered between the calls: a choice is a name that
 * leads to one thing now, and a thing that was renamed or added since is noticed.
 *
 * Models put quotes around a name or a full stop behind it. That is passed over when nothing has the name as it was said,
 * unless [strict]: where the last sign tells two things apart, one of them must not stand in for the other.
 */
internal class Targets<T>(private val all: List<Target<T>>, private val strict: Boolean = false) {
    /** [similar] picks what the user may have meant when nothing has the name [said], best first. */
    fun aim(said: String, similar: (List<Target<T>>) -> List<Target<T>>): Aim<T> {
        val key = sameName(said)
        val loose = withoutFrame(key)
        val exact = all.filter { key in it.keys }.ifEmpty { if (strict || loose.isEmpty()) emptyList() else all.filter { loose in it.looseKeys } }
        exact.singleOrNull()?.let { return Aim.Hit(it.value, ownName(it)) }
        val found = exact.ifEmpty { similar(all) }
        return if (found.isEmpty()) Aim.Unknown else Aim.Offer(found.map { it.value }, found.map(::ownName))
    }

    private fun ownName(target: Target<T>): String =
        target.names.filterIndexed { i, _ -> all.none { it !== target && target.keys[i] in it.keys } }.firstOrNull() ?: target.names.firstOrNull().orEmpty()
}

private val gaps = Regex("[\\s\\p{Z}]+")

private fun oneLine(name: String): String = name.replace(gaps, " ").trim()

/** Equal for two names that differ only in case, white space or Unicode form. Anything else makes another name: "4711" is not "4712". */
private fun sameName(name: String): String = Normalizer.normalize(oneLine(name).lowercase(Locale.ROOT), Normalizer.Form.NFC)

/** Without quotes around it and without the sign that ends a sentence, as the core compares titles. */
private fun withoutFrame(key: String): String = key.trim(*QUOTES).trimEnd('.', '!', '?', *QUOTES).trim()

private val QUOTES = charArrayOf('"', '“', '”', '„', '‚', '‘', '’', '»', '«', '\'', ' ')

/** Memory entries are lines, "name: Ada". The model may give the value or the whole line; the value is what the user knows. */
internal fun memoryTargets(lines: List<String>): Targets<String> = Targets(lines.map { Target(it, listOf(it.substringAfter(": "), it)) })

/** Two shows can share a title, so the tracker's number tells them apart when neither title does. Seasons can differ in the last sign only, "Rei!" and "Rei!!". */
internal fun showTargets(shows: List<WatchingItem>): Targets<WatchingItem> =
    Targets(shows.map { Target(it, listOf(it.title, it.romaji, "${it.title} (#${it.id})")) }, strict = true)

internal fun favoriteTargets(favorites: List<UserAction>): Targets<UserAction> = Targets(favorites.map { Target(it, listOf(it.name) + it.aliases) })

/**
 * Every number is a target of its own: "Oma (Mobil)", and plain "Oma" is enough when she has one number. One without a label is
 * told apart as "Oma ([noLabel])". Digits reach the model only when name and label are the same: the last four, or nine when
 * four are the same too. When nine do not do, no choice leads to one number and nobody is called.
 */
internal fun contactTargets(entries: List<ChatCard.Contacts.Entry>, noLabel: String): Targets<ChatCard.Contacts.Entry> {
    // Android lists a contact without a name under its first number, which would then go to the model as a name, with its other numbers too
    val named = entries.filterNot { it.name.any(Char::isDigit) && it.name.none(Char::isLetter) }
    val numbers = named.groupBy { sameName(it.name) }.values.flatMap { same -> PhoneNumbers.distinct(same) { it.number } }
    return Targets(numbers.map { e ->
        val label = e.label?.takeIf { it.isNotBlank() }
        val names = listOf(if (label == null) e.name else "${e.name} ($label)", e.name, "${e.name} (${label ?: noLabel})")
        Target(e, names + SHOWN_DIGITS.map { count -> "${e.name} (${listOfNotNull(label, "..." + PhoneNumbers.lastDigits(e.number, count)).joinToString()})" })
    })
}

private val SHOWN_DIGITS = listOf(4, 9)
