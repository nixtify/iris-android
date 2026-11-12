package app.iris.skills

import android.text.Html
import app.iris.log.IrisLog
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * The two things Iris looks up online, as the old Iris did: song lyrics from genius.com and translations from lingva.ml
 * (a front end for Google Translate). Only the song name or the text to translate is sent, only after the user agreed once.
 */
object OnlineLookup {
    data class Lyrics(val title: String, val artist: String, val text: String, val cover: String? = null)

    private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

    private fun get(url: String): String? = try {
        http.newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Android) Iris").build()).execute().use { r ->
            if (r.isSuccessful) r.body?.string()?.take(2_000_000) else null
        }
    } catch (e: Exception) { IrisLog.w("Online", "request failed: ${e.javaClass.simpleName}"); null }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    suspend fun lyrics(song: String): Lyrics? = withContext(Dispatchers.IO) {
        try {
            val search = JSONObject(get("https://genius.com/api/search/songs?q=${enc(song)}&count=1") ?: return@withContext null)
            val hits = search.getJSONObject("response").getJSONArray("sections").getJSONObject(0).getJSONArray("hits")
            if (hits.length() == 0) return@withContext null
            val result = hits.getJSONObject(0).getJSONObject("result")
            val embed = get("https://genius.com/songs/${result.getInt("id")}/embed.js") ?: return@withContext null
            val text = parseEmbed(embed) ?: return@withContext null
            Lyrics(result.getString("title"), result.getJSONObject("primary_artist").getString("name"), text, result.optString("song_art_image_url").takeIf { it.startsWith("https://") })
        } catch (e: Exception) { IrisLog.w("Online", "lyrics failed: ${e.javaClass.simpleName}"); null }
    }

    /** The lyrics inside genius' embed.js (a JS string holding JSON holding HTML), or null. */
    internal fun parseEmbed(js: String): String? {
        val raw = Regex("document\\.write\\(JSON\\.parse\\('(.+)'\\)\\)", RegexOption.DOT_MATCHES_ALL).find(js)?.groupValues?.get(1) ?: return null
        val html = unescape(unescape(raw))
        val body = Regex("<div[^>]*class=\"rg_embed_body\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1) ?: html
        val marked = body.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "{#%)")
        val plain = Html.fromHtml(marked, Html.FROM_HTML_MODE_LEGACY).toString()
        return plain.replace(Regex("\\s*\\{#%\\)\\s*"), "\n").trim().takeIf { it.isNotBlank() }
    }

    internal fun unescape(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\' || i == s.length - 1) { out.append(c); i++; continue }
            when (val n = s[i + 1]) {
                'n' -> { out.append('\n'); i += 2 }
                't' -> { out.append(' '); i += 2 }
                'u' -> {
                    val hex = s.substring(i + 2, minOf(i + 6, s.length))
                    val code = hex.toIntOrNull(16)
                    if (hex.length == 4 && code != null) { out.append(code.toChar()); i += 6 } else { out.append(n); i += 2 }
                }
                else -> { out.append(n); i += 2 }
            }
        }
        return out.toString()
    }

    /** Translated text, or null. [source] "auto" lets the service detect it. */
    suspend fun translate(text: String, source: String, target: String): String? = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject(get("https://lingva.ml/api/v1/$source/$target/${enc(text)}") ?: return@withContext null)
            json.optString("translation").takeIf { it.isNotBlank() }
        } catch (e: Exception) { IrisLog.w("Online", "translation failed: ${e.javaClass.simpleName}"); null }
    }
}
