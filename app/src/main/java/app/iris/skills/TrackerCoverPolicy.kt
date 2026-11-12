package app.iris.skills

import java.net.URI

/** Provider access is local. Remote cover requests need their own explicit opt-in. */
object TrackerCoverPolicy {
    const val PREFERENCES = "iris-tracker"
    const val REMOTE_COVERS = "remote_covers"

    fun model(raw: String?, allowRemote: Boolean): String? {
        if (raw.isNullOrBlank()) return null
        val uri = try { URI(raw) } catch (_: Exception) { return null }
        return when (uri.scheme?.lowercase()) {
            "content", "android.resource" -> raw.takeIf { !uri.authority.isNullOrBlank() }
            "https" -> raw.takeIf { allowRemote && !uri.host.isNullOrBlank() && uri.userInfo == null }
            else -> null
        }
    }
}
