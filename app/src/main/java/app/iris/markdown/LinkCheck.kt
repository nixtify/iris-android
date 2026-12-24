package app.iris.markdown

import java.net.IDN
import java.net.URI

/** What a tap on a link does. Notes can hold text of other people, so a link is not trusted. */
sealed interface LinkCheck {
    data class Open(val address: String) : LinkCheck
    /** The text of the link names another address than [address], or [address] hides where it leads: the person decides. */
    data class Ask(val address: String) : LinkCheck
    /** Only web pages, mail and telephone numbers are opened. */
    data object Refuse : LinkCheck

    companion object {
        private val Schemes = setOf("http", "https", "mailto", "tel")
        /** A word that reads like an address: `example.org`, `https://…`, `ada@example.org`. */
        private val Named = Regex("""(?i)(?:[a-z][a-z0-9+.-]*://)?[^\s/@<>()"']+(?:@[^\s/@<>()"']+)?(?:/\S*)?""")
        private val Host = Regex("""(?i)(?:[\p{L}\p{N}](?:[\p{L}\p{N}_-]*[\p{L}\p{N}])?\.)+\p{L}[\p{L}\p{N}-]+""")

        fun of(text: String, target: String): LinkCheck {
            val address = target.trim()
            val scheme = address.substringBefore(':', "").lowercase()
            if (scheme !in Schemes || address.length > 8_000 || address.any { it.isISOControl() }) return Refuse
            // directions of writing, joiners and other characters nobody sees can make an address look like another one
            if ((text + address).any { it.isUnseen() }) return Ask(address)
            val same = when (scheme) {
                "tel" -> numbersIn(text).all { it.sameNumber(address.substring(4)) } && namedHosts(text).isEmpty()
                "mailto" -> address.substring(7).substringBefore('?').let { mail -> text.words().filter { '@' in it }.all { it.removePrefix("mailto:").equals(mail, true) } && namedHosts(text).all { it == hostOf(mail.substringAfter('@')) } }
                else -> {
                    val authority = address.substringAfter("//", "").takeWhile { it !in "/?#\\" }
                    val host = hostOf(authority.substringAfterLast('@').substringBefore(':'))
                    // "https://bank.example@example.org" leads to example.org
                    if (host.isEmpty() || '@' in authority || '\\' in address || runCatching { URI("http://$host") }.isFailure) return Ask(address)
                    namedHosts(text).all { it == host } && text.words().none { '@' in it && !it.contains("://") }
                }
            }
            return if (same) Open(address) else Ask(address)
        }

        /** [address] with every character in it that nobody would see. */
        fun visible(address: String) = buildString { address.forEach { if (it.isUnseen() || it.isISOControl()) append("\\u%04X".format(it.code)) else append(it) } }

        private fun String.words() = split(Regex("\\s+")).map { it.trim('(', ')', '<', '>', '"', '\'', ',', ';', '!', '?', '.', ':', '„', '“', '”', '»', '«') }.filter { it.isNotEmpty() }

        private fun namedHosts(text: String): List<String> = text.words().filter(Named::matches).mapNotNull { word ->
            val host = word.removePrefix("mailto:").substringAfter("://").takeWhile { it !in "/?#" }.substringAfterLast('@').substringBefore(':')
            if ("://" in word || Host.matches(host)) hostOf(host) else null
        }

        /** As the network writes it, without the "www." that people leave out. */
        private fun hostOf(host: String) = runCatching { IDN.toASCII(host, IDN.ALLOW_UNASSIGNED) }.getOrDefault(host).lowercase().removeSuffix(".").removePrefix("www.")

        private fun numbersIn(text: String) = Regex("""\+?\d[\d\s()/.-]{4,}\d""").findAll(text).map { it.value }.toList()
        private fun String.digits() = filter { it.isDigit() }
        /** "0151 1234" is "+49151 1234": the last digits decide, and there must be enough of them. */
        private fun String.sameNumber(other: String): Boolean {
            val (a, b) = digits().trimStart('0') to other.digits().trimStart('0')
            return a == b || minOf(a.length, b.length) >= 6 && (a.endsWith(b) || b.endsWith(a))
        }

        private fun Char.isUnseen() = category == CharCategory.FORMAT || this == '\uFFFC' || this == '\u115F' || this == '\u3164'
    }
}
