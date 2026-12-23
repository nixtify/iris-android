package app.iris.skills

/**
 * Whether two numbers of the address book are the same one. Only the spelling may differ: spaces, `00` for `+`, and the country
 * code of one that is saved with it once and without it once. In doubt they are two, so that nobody is called by mistake.
 */
object PhoneNumbers {
    /** [items] without those whose number another one already has. A number saved both ways stays with its country code. */
    fun <T> distinct(items: List<T>, number: (T) -> String): List<T> {
        val once = items.distinctBy { plain(number(it)) }
        val international = once.map { plain(number(it)) }.filter { it.startsWith("+") }
        // two countries with the same number behind the code: nobody knows which one the short form means
        return once.filterNot { item -> plain(number(item)).let { short -> international.count { sameWithoutCountry(short, it) } == 1 } }
    }

    /** The last [count] digits, as people tell two numbers apart. */
    fun lastDigits(number: String, count: Int): String = number.filter(Char::isDigit).takeLast(count)

    /** Letters and dialling signs stay: "0800 BLUMEN" is not "0800 GARTEN". */
    private fun plain(number: String): String {
        fun dialled(text: String) = text.filter { it.isLetterOrDigit() || it in "+*#,;" }
        val full = dialled(number).startsWith("+") || dialled(number).startsWith("00")
        // "+49 (0)151": the zero is only dialled without the country code
        return if (full) "+" + dialled(number.replace("(0)", "")).removePrefix("+").removePrefix("00") else dialled(number)
    }

    /** Whether [full], which starts with "+", is [short] behind a country code. */
    private fun sameWithoutCountry(short: String, full: String): Boolean {
        // most countries put a zero before the number at home, others (USA, Spain, Poland, Denmark) nothing; in the USA the code itself may stand there without "+"
        fun behindCode(home: String) = full.endsWith(home) && isCountry(full.dropLast(home.length))
        return short.length > 1 && short.startsWith("0") && behindCode(short.drop(1)) || short.length >= SHORTEST && (full == "+$short" || behindCode(short))
    }

    /** "+49" is a country code, "+498" is one with the beginning of an area code behind it: no code is the beginning of another. */
    private fun isCountry(start: String): Boolean = start.length == 1 + when {
        start.length < 2 -> return false
        start[1] in "17" -> 1
        start.substring(1).take(2) in twoDigits -> 2
        else -> 3
    }

    /** The country codes of two digits (ITU-T E.164). Behind "+1" and "+7" nothing follows, every other one has three. */
    private val twoDigits = "20 27 30 31 32 33 34 36 39 40 41 43 44 45 46 47 48 49 51 52 53 54 55 56 57 58 60 61 62 63 64 65 66 81 82 84 86 90 91 92 93 94 95 98".split(" ").toSet()

    /** A number without a zero in front must be at least this long to be a whole one: "112" is not "+49 112". */
    private const val SHORTEST = 7
}
