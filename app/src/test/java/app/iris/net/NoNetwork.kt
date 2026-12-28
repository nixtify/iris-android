package app.iris.net

import java.io.IOException
import java.lang.reflect.Method
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import org.robolectric.pluginapi.config.Configurer

/**
 * No test reaches the internet, whichever client it uses and whether it thought of it or not: a page that opens may ask a provider for its
 * models, and a request with an example key is still a request. Only this machine answers, and the repository Robolectric loads Android from.
 *
 * Robolectric finds this class by its service file and makes it before it runs the first test. It configures nothing.
 */
class NoNetwork : Configurer<NoNetwork.Nothing> {
    object Nothing

    init { if (ProxySelector.getDefault() !is Gate) ProxySelector.setDefault(Gate(ProxySelector.getDefault())) }

    override fun getConfigClass() = Nothing::class.java
    override fun defaultConfig() = Nothing
    override fun getConfigFor(packageName: String): Nothing? = null
    override fun getConfigFor(testClass: Class<*>): Nothing? = null
    override fun getConfigFor(method: Method): Nothing? = null
    override fun merge(parentConfig: Nothing, childConfig: Nothing) = parentConfig

    private companion object {
        /** A proxy that refuses every connection: nothing listens on this port. An exception instead would make OkHttp ask again without end. */
        val NOWHERE = Proxy(Proxy.Type.HTTP, InetSocketAddress(InetAddress.getLoopbackAddress(), 9))
    }

    /** Every connection asks which proxy to take before a name is looked up. */
    private class Gate(private val real: ProxySelector?) : ProxySelector() {
        private val repository = System.getProperty("robolectric.dependency.repo.url")?.let { URI(it).host }

        override fun select(uri: URI): List<Proxy> {
            val host = uri.host.orEmpty()
            if (host != repository && !local(host)) {
                System.err.println("A test asked for $host. Tests stay off the network, so it is offline there.")
                return listOf(NOWHERE)
            }
            return real?.select(uri) ?: listOf(Proxy.NO_PROXY)
        }
        override fun connectFailed(uri: URI?, address: SocketAddress?, e: IOException?) { real?.connectFailed(uri, address, e) }

        /** An address of this machine; another name is not looked up, because that would ask a server too. */
        private fun local(host: String) = host == "localhost" || host.trim('[', ']').let { ip ->
            ip.matches(Regex("[0-9.]+|[0-9a-fA-F:]*:[0-9a-fA-F:]*")) && InetAddress.getByName(ip).isLoopbackAddress
        }
    }
}
