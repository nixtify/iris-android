package app.iris.integrations

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The address of an MCP server as the user typed it. Plain http is taken for this phone only ([LOOPBACK]), as Android allows it for nothing
 * else (res/xml/network_security_config.xml): a token sent to another device that way could be read on the network.
 */
sealed interface ServerAddress {
    /** [url] is written the one way that requests are compared by. */
    data class Fine(val url: String) : ServerAddress
    data class Faulty(val fault: Fault) : ServerAddress

    enum class Fault {
        NO_ADDRESS,
        /** Plain http to another device. */
        NOT_ENCRYPTED,
        /** A user name, a question mark or a hash: nothing secret belongs into an address, because the address is shown and stored as it is. */
        EXTRAS,
    }

    companion object {
        const val LOOPBACK = "127.0.0.1"

        fun read(typed: String): ServerAddress {
            val text = typed.trim()
            val url = (if ("://" in text) text else guess(text)).toHttpUrlOrNull() ?: return Faulty(Fault.NO_ADDRESS)
            // Android may look "localhost" up as ::1, where a server on 127.0.0.1 does not listen
            val named = if (!url.isHttps && url.host == "localhost") url.newBuilder().host(LOOPBACK).build() else url
            return when {
                named.username.isNotEmpty() || named.password.isNotEmpty() || named.query != null || named.fragment != null -> Faulty(Fault.EXTRAS)
                !named.isHttps && !isLocal(named) -> Faulty(Fault.NOT_ENCRYPTED)
                else -> Fine(named.toString())
            }
        }

        fun isLocal(url: HttpUrl): Boolean = url.host == LOOPBACK

        /** Whether a token for the one address may go to the other: same scheme, host and port. */
        fun sameServer(a: String, b: String): Boolean {
            val (one, other) = (a.toHttpUrlOrNull() ?: return false) to (b.toHttpUrlOrNull() ?: return false)
            return one.scheme == other.scheme && one.host == other.host && one.port == other.port
        }

        private fun guess(text: String) = if (text.startsWith("$LOOPBACK:") || text.startsWith("localhost:")) "http://$text" else "https://$text"
    }
}
