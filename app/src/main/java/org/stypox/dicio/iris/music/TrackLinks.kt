package org.stypox.dicio.iris.music

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * More links for a recognised song, as Audile does it: song.link (Odesli) turns one music-service link into the links of
 * all the others. Only the link of the track goes there, after the user agreed to online lookups. Audile: GPL-3.0.
 */
object TrackLinks {
    private val names = linkedMapOf(
        "spotify" to "Spotify", "youtubeMusic" to "YouTube Music", "youtube" to "YouTube", "appleMusic" to "Apple Music",
        "deezer" to "Deezer", "tidal" to "Tidal", "amazonMusic" to "Amazon Music", "soundcloud" to "SoundCloud",
        "napster" to "Napster", "pandora" to "Pandora", "yandex" to "Yandex Music", "audiomack" to "Audiomack", "boomplay" to "Boomplay",
    )
    /** Every service a recognised song can link to, for the list of shown services in Settings. */
    val serviceNames: List<String> get() = names.values.toList()
    private val http by lazy { OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build() }

    /** Service name to link, or empty if nothing came back. */
    fun fetch(anyServiceUrl: String, country: String): Map<String, String> = try {
        val url = "https://api.song.link/v1-alpha.1/links?url=" + URLEncoder.encode(anyServiceUrl, "UTF-8") + "&userCountry=" + country.ifBlank { "US" } + "&songIfSingle=true"
        http.newCall(Request.Builder().url(url).header("User-Agent", "Iris").build()).execute().use { r ->
            if (r.isSuccessful) parse(r.body?.string().orEmpty().take(1_000_000)) else emptyMap()
        }
    } catch (_: Exception) { emptyMap() }

    internal fun parse(raw: String): Map<String, String> {
        val by = JSONObject(raw).optJSONObject("linksByPlatform") ?: return emptyMap()
        return names.mapNotNull { (key, label) -> by.optJSONObject(key)?.optString("url")?.takeIf { it.startsWith("https://") }?.let { label to it } }.toMap()
    }
}
