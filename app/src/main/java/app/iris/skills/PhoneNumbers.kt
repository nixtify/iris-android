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

    private fun sameWithoutCountry(short: String, full: String): Boolean =
        short.length > 1 && short.startsWith("0") && full.endsWith(short.drop(1)) && full.length - short.length in 1..3
}
