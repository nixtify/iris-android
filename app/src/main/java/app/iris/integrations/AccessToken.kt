package app.iris.integrations

/** A token as it was pasted: without the word that stands in front of it in a header. Null when no header can carry it. */
internal fun readToken(pasted: String): String? =
    pasted.trim().replaceFirst(Regex("^Bearer(\\s+|$)", RegexOption.IGNORE_CASE), "")
        .takeIf { it.length in 1..4096 && it.all { c -> c in '!'..'~' } }
