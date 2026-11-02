package org.stypox.dicio.iris.nlu

/** Android uses ICU, which rejects Java's (?U). Spell Unicode classes/boundaries explicitly. */
internal object NluRegex {
    private const val WORD = "[\\p{L}\\p{M}\\p{N}_]"
    private const val BOUNDARY = "(?:(?<!$WORD)(?=$WORD)|(?<=$WORD)(?!$WORD))"
    private val cache = object : LinkedHashMap<String,Regex>(64,0.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,Regex>?) = size > 128
    }
    @Synchronized fun compile(pattern: String): Regex {
        require(!pattern.contains("(?U)")) { "Java-only Unicode flag is not supported by Android ICU" }
        return cache.getOrPut(pattern) {
            Regex(pattern.replace("\\b",BOUNDARY).replace("\\d","\\p{Nd}")
                .replace("\\s","[\\p{Z}\\s\\u0085]"))
        }
    }
    /** Actual compiled patterns, exported by the corpus test for the native ICU compatibility check. */
    @Synchronized internal fun patterns(): List<String> = cache.values.map { it.pattern }
}
internal fun nluRegex(pattern: String): Regex = NluRegex.compile(pattern)
