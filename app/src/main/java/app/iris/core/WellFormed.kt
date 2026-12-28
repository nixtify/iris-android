package app.iris.core

/**
 * The text with "\uFFFD" for each half of a character. Kotlin keeps an emoji as two halves, and one of them alone, as pasted text that was cut
 * can end with, has no UTF-8: the way into the core throws at it. Whatever a user wrote goes through here before it takes that way.
 */
internal fun String.wellFormed(): String {
    if (none(Char::isSurrogate)) return this
    val out = StringBuilder(length)
    var i = 0
    while (i < length) {
        val c = this[i]
        if (c.isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate()) out.append(c).append(this[++i]) else out.append(if (c.isSurrogate()) '\uFFFD' else c)
        i++
    }
    return out.toString()
}
