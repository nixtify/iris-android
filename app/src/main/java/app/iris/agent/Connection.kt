package app.iris.agent

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** Whether the chosen online AI can be asked at all right now. */
internal object Connection {
    /**
     * A server on this phone needs no network, one in the home network none that reaches the internet. For everyone else Android has to have
     * seen the internet behind the network: connected to a Wi-Fi without internet is not online.
     */
    fun online(context: Context): Boolean {
        val host = if (IrisCloudPreferences.provider(context) == CloudProviderId.CUSTOM) IrisCloudPreferences.customUrl(context).toHttpUrlOrNull()?.host else null
        if (host != null && host in LOOPBACK) return true
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return host != null && inPrivateNetwork(host) ||
            network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private val LOOPBACK = setOf("127.0.0.1", "localhost")

    private fun inPrivateNetwork(host: String): Boolean =
        host.startsWith("192.168.") || host.startsWith("10.") || Regex("172\\.(1[6-9]|2\\d|3[01])\\..*").matches(host)
}
