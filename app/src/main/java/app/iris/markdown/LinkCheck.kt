package app.iris.markdown

import java.net.IDN
import java.net.URI
import java.net.URLDecoder

/** What a tap on a link does. Notes can hold text of other people, so a link is not trusted. */
sealed interface LinkCheck {
    data class Open(val address: String) : LinkCheck
    /** The text of the link names another address than [address], or [address] hides where it leads: the person decides. */
    data class Ask(val address: String) : LinkCheck
    /** Only web pages, mail and telephone numbers are opened. */
    data object Refuse : LinkCheck

    companion object {
        private val Schemes = setOf("http", "https", "mailto", "tel")
        /** What of a telephone link is only a number. `*` and `#` give orders to the network, such as sending calls elsewhere. */
        private val PlainNumber = Regex("""\+?[\d\s()/.-]+""")
        private val Recipients = Regex("""(?i)[?&](?:to|cc|bcc)=""")

        fun of(text: String, target: String): LinkCheck {
            val address = target.trim()
            val scheme = address.substringBefore(':', "").lowercase()
            if (scheme !in Schemes || address.length > 8_000 || address.any { it.isISOControl() }) return Refuse
            val same = !Unseen.isIn(address) && !Unseen.isIn(Unseen.withoutEmoji(text)) && when (scheme) {
                "tel" -> number(decoded(address.substring(4)), NamedInText.of(text))
                "mailto" -> mail(address.substring(7), NamedInText.of(text))
                else -> web(address, text)
            }
            return if (same) Open(address) else Ask(address)
        }

        private fun web(address: String, text: String): Boolean {
            val authority = address.substringAfter("//", "").takeWhile { it !in "/?#\\" }
            // "https://bank.example@example.org" leads to example.org
            if ('@' in authority || '\\' in address) return false
            val place = WebPlace.of(authority, address.substringAfter("//").substring(authority.length)) ?: return false
            if (runCatching { URI("http://${place.host}") }.isFailure || place.goesUp) return false
            if (text.trim() == address) return true
            val named = NamedInText.of(text)
            return named.mails.isEmpty() && named.numbers.none { it.isTelephone() } && named.places.all { it != null && it.leadsTo(place) }
        }

        private fun mail(address: String, named: NamedInText): Boolean {
            val mail = decoded(address.substringBefore('?'))
            val host = WebPlace.hostOf(mail.substringAfterLast('@'))
            // a further recipient is easily overlooked
            if (',' in mail || Recipients.containsMatchIn(address)) return false
            return named.mails.all { it.equals(mail, true) } && named.places.all { it != null && it.host == host && it.path.isEmpty() }
        }

        private fun number(address: String, named: NamedInText) = PlainNumber.matches(address) && named.mails.isEmpty() && named.places.isEmpty() &&
            named.numbers.filter { n -> n.count { it.isDigit() } >= 3 }.all { sameNumber(it, address) }

        /** 0151 1234 is +49 151 1234: the same but for the code of a country, which nothing else may stand in for. */
        private fun sameNumber(a: String, b: String): Boolean {
            fun digits(s: String) = s.filter { it.isDigit() || it == '+' }.let { if (it.startsWith("00")) "+" + it.drop(2) else it }
            fun matches(national: String, other: String) = national.startsWith('0') && other.startsWith('+') && other.endsWith(national.drop(1)) && other.length - national.length in 1..3
            val (x, y) = digits(a) to digits(b)
            return x == y || matches(x, y) || matches(y, x)
        }

        /** Not every long number: a date, an order or a year is none. */
        private fun String.isTelephone() = (startsWith('0') || startsWith('+')) && count { it.isDigit() } >= 7 && !Date.matches(trim())
        private val Date = Regex("""\d{1,2}[./-]\d{1,2}[./-]\d{2,4}""")

        internal fun decoded(text: String) = runCatching { URLDecoder.decode(text.replace("+", "%2B"), "UTF-8") }.getOrDefault(text)

        /** [address] with every character in it that nobody would see. */
        fun visible(address: String) = Unseen.shown(address)
    }
}

/** A place on the web: [host] as the network writes it, [port] when it is not the usual one, and [path] with all that follows. */
internal data class WebPlace(val host: String, val port: String, val path: String) {
    /** A part of the path is `.` or `..`, which the browser resolves: `/firma/../angreifer` is `/angreifer`. */
    val goesUp get() = path.takeWhile { it !in "?#" }.replace("%2e", ".", ignoreCase = true).split('/').any { it == "." || it == ".." }

    /** Whether someone who reads this address expects [target]: the same host, and within the path if one is named. */
    fun leadsTo(target: WebPlace): Boolean {
        if (host != target.host || port != target.port) return false
        val there = LinkCheck.decoded(target.path)
        // punctuation behind an address belongs to the sentence, unless the address goes on with it
        return listOf(path, path.trimEnd(*Closing)).any { named ->
            val here = LinkCheck.decoded(named)
            here.length <= 1 || there.startsWith(here) && (path.endsWith("...") || there.length == here.length || here.last() in Joints || there[here.length] in Joints)
        }
    }

    companion object {
        val Closing = ".,;:!?)]}>\"'»«“”„’‘‚›‹*_".toCharArray()
        private const val Joints = "/?#&="

        fun of(authority: String, path: String): WebPlace? {
            val port = Regex(""":(\d*)$""").find(authority)
            val host = hostOf(if (port == null) authority else authority.dropLast(port.value.length))
            return if (host.isEmpty()) null else WebPlace(host, port?.groupValues?.get(1)?.takeIf { it != "80" && it != "443" }.orEmpty(), path)
        }

        /** Without the "www." that people leave out. */
        fun hostOf(host: String) = runCatching { IDN.toASCII(host, IDN.ALLOW_UNASSIGNED) }.getOrDefault(host).lowercase().removeSuffix(".").removePrefix("www.")
    }
}
