package org.stypox.dicio.iris.music

import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/** Metadata comes from an actual provider response; missing values stay missing. */
data class RecognizedTrack(
    val title: String, val artist: String?, val cover: String?, val sourceUrl: String?,
    /** What Audile shows too, when the provider reports it: album, release year, ISRC, the provider's lyrics, links per service. */
    val album: String? = null, val year: Int? = null, val isrc: String? = null, val lyrics: String? = null,
    val links: Map<String, String> = emptyMap(),
)
sealed interface MusicResult {
    data class Found(val track: RecognizedTrack): MusicResult
    data object NoMatch: MusicResult
    data object Cancelled: MusicResult
    data class Failed(val reason: MusicFailure): MusicResult
}
enum class MusicFailure { MICROPHONE, NATIVE, NETWORK, RATE_LIMIT, RESPONSE, NOT_VISIBLE }
enum class MusicPhase { IDLE, RECORDING, FINGERPRINT, NETWORK }

object ShazamProtocol {
    fun request(signature: String,sampleMillis: Long,nowMillis: Long,zone: String): String {
        require(signature.startsWith("data:audio/vnd.shazam.sig;base64,") && signature.length<=200_000)
        require(sampleMillis in 2_000..12_000)
        return JSONObject().put("signature",JSONObject().put("samplems",sampleMillis).put("timestamp",nowMillis).put("uri",signature))
            .put("timestamp",nowMillis).put("timezone",zone).toString()
    }
    fun parse(raw: String): MusicResult { return try {
        if(raw.length>524_288)return MusicResult.Failed(MusicFailure.RESPONSE)
        val response=JSONObject(raw);val track=response.optJSONObject("track")
        // Android org.json may stringify JSON null/numbers differently from JVM org.json.
        val title=(track?.opt("title") as? String)?.trim()?.takeIf { it.isNotBlank() && it.length<=300 }
        if(title!=null && track!=null) {
            val song=(0 until (track.optJSONArray("sections")?.length() ?: 0)).mapNotNull { track.optJSONArray("sections")?.optJSONObject(it) }
            fun meta(name: String)=song.firstOrNull { it.optString("type").uppercase()=="SONG" }?.optJSONArray("metadata")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.firstOrNull { it.optString("title").uppercase()==name }?.optString("text")?.takeIf { it.isNotBlank() }
            }
            val lyricLines=song.firstOrNull { it.optString("type").uppercase()=="LYRICS" }?.optJSONArray("text")?.let { a2 -> (0 until a2.length()).map { a2.optString(it) } }
            val images=track.optJSONObject("images")
            val coverRaw=listOf("coverarthq","background","coverart").firstNotNullOfOrNull { images?.optString(it)?.takeIf { u -> u.isNotBlank() } }
            val apple=track.optJSONObject("hub")?.optJSONArray("options")?.let { opts ->
                (0 until opts.length()).mapNotNull { opts.optJSONObject(it) }.firstOrNull { it.optString("providername").uppercase()=="APPLEMUSIC" && it.optString("type").uppercase()=="OPEN" }
                    ?.optJSONArray("actions")?.let { acts -> (0 until acts.length()).mapNotNull { acts.optJSONObject(it) }.firstOrNull { it.optString("name")=="hub:applemusic:deeplink" }?.optString("uri") }
            }?.takeIf { it.contains("music.apple.com") }?.let { "https://" + it.substringAfter("music.apple.com").let { rest -> "music.apple.com" + rest.substringBefore("&") } }
            MusicResult.Found(RecognizedTrack(title,(track.opt("subtitle") as? String)?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                https(coverRaw?.let { Regex("\\d+x\\d+(?:cc|bb)").replace(it, "1000x1000cc") }) ?: https(coverRaw),https(track.optString("url")),
                album=meta("ALBUM")?.take(200), year=meta("RELEASED")?.take(4)?.toIntOrNull(), isrc=track.optString("isrc").takeIf { it.length in 10..16 },
                lyrics=lyricLines?.joinToString("\n")?.takeIf { it.isNotBlank() }?.take(8000),
                links=listOfNotNull(https(apple)?.let { "Apple Music" to it }).toMap()))
        }
        else if(response.optJSONArray("matches")?.length()==0) MusicResult.NoMatch
        else MusicResult.Failed(MusicFailure.RESPONSE)
    } catch (_: Exception) { MusicResult.Failed(MusicFailure.RESPONSE) }
    }
    private fun https(value: String?): String? = value?.takeIf { it.length<2048 }?.let { runCatching { URI(it) }.getOrNull() }
        ?.takeIf { it.scheme=="https" && !it.host.isNullOrBlank() && it.rawUserInfo==null }?.toASCIIString()
}

enum class MusicDestination(val label: String,val packageName: String,private val prefix: String) {
    YOUTUBE_MUSIC("YouTube Music","com.google.android.apps.youtube.music","https://music.youtube.com/search?q="),
    SPOTIFY("Spotify","com.spotify.music","https://open.spotify.com/search/"),
    YOUTUBE("YouTube","com.google.android.youtube","https://www.youtube.com/results?search_query="),
    DEEZER("Deezer","deezer.android.app","https://www.deezer.com/search/"),
    AMAZON("Amazon Music","com.amazon.mp3","https://music.amazon.com/search/"),
    APPLE("Apple Music","com.apple.android.music","https://music.apple.com/search?term=");
    fun searchUrl(track: RecognizedTrack)=prefix+URLEncoder.encode(listOfNotNull(track.title,track.artist).joinToString(" "),"UTF-8").let { if(prefix.endsWith("/"))it.replace("+","%20") else it }
    companion object { fun named(text: String): MusicDestination? = entries.firstOrNull { text.lowercase(Locale.ROOT).contains(it.label.lowercase(Locale.ROOT)) } }
}
