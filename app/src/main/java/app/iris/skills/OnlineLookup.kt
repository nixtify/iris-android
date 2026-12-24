package app.iris.skills

import android.content.Context
import android.text.Html
import androidx.annotation.VisibleForTesting
import app.iris.log.IrisLog
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject

/**
 * The two things Iris looks up online, as the old Iris did: song lyrics from genius.com and translations from lingva.ml
 * (a front end for Google Translate). Only the song name or the text to translate is sent, and only to a service the user
 * agreed to: [get], the one place that sends, looks that up itself for every request.
 */
object OnlineLookup {
    /** What came of looking for lyrics. That there are none is an answer; that nobody answered is not. */
    sealed interface LyricsSearch {
        data class Found(val title: String, val artist: String, val text: String, val cover: String? = null) : LyricsSearch
        data object None : LyricsSearch
        data object Unreachable : LyricsSearch
    }

    private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

    /** Tests answer here instead of the network, or put a client of their own under it. */
    @VisibleForTesting internal var networkForTests: ((HttpUrl) -> String?)? = null
    @VisibleForTesting internal var clientForTests: OkHttpClient? = null

    /** What [service] answers at [path], or null: not allowed by the user, not reached, or refused. */
    private suspend fun get(context: Context, service: OnlineService, path: HttpUrl.Builder.() -> Unit): String? {
        if (!OnlineConsent.allowed(context, service)) {
            IrisLog.w("Online", "nothing sent to ${service.host}: not allowed")
            return null
        }
        val url = HttpUrl.Builder().scheme("https").host(service.host).apply(path).build()
        networkForTests?.let { return it(url) }
        return fetch(url)
    }

    /** Whoever is cancelled ends the request too, and waits for nothing. */
    private suspend fun fetch(url: HttpUrl): String? = suspendCancellableCoroutine { waiting ->
        val call = (clientForTests ?: http).newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Android) Iris").build())
        waiting.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = end(null, e)
            override fun onResponse(call: Call, response: Response) =
                try { end(response.use { r -> if (r.isSuccessful) r.body?.string()?.take(2_000_000) else null }) } catch (e: IOException) { end(null, e) }
            private fun end(answer: String?, failed: IOException? = null) {
                if (!waiting.isActive) return
                failed?.let { IrisLog.w("Online", "request failed: ${it.javaClass.simpleName}") }
                waiting.resume(answer)
            }
        })
    }

    suspend fun lyrics(context: Context, song: String): LyricsSearch = withContext(Dispatchers.IO) {
        try {
            val search = JSONObject(get(context, OnlineService.LYRICS) { addPathSegments("api/search/songs").addQueryParameter("q", song).addQueryParameter("count", "1") } ?: return@withContext LyricsSearch.Unreachable)
            val hits = search.getJSONObject("response").getJSONArray("sections").getJSONObject(0).getJSONArray("hits")
            if (hits.length() == 0) return@withContext LyricsSearch.None
            val result = hits.getJSONObject(0).getJSONObject("result")
            val embed = get(context, OnlineService.LYRICS) { addPathSegments("songs/${result.getInt("id")}/embed.js") } ?: return@withContext LyricsSearch.Unreachable
            val text = parseEmbed(embed) ?: return@withContext LyricsSearch.None
            LyricsSearch.Found(result.getString("title"), result.getJSONObject("primary_artist").getString("name"), text, result.optString("song_art_image_url").takeIf { it.startsWith("https://") })
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { IrisLog.w("Online", "lyrics failed: ${e.javaClass.simpleName}"); LyricsSearch.Unreachable }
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
    suspend fun translate(context: Context, text: String, source: String, target: String): String? = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject(get(context, OnlineService.TRANSLATION) { addPathSegments("api/v1/$source/$target").addPathSegment(text) } ?: return@withContext null)
            json.optString("translation").takeIf { it.isNotBlank() }
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { IrisLog.w("Online", "translation failed: ${e.javaClass.simpleName}"); null }
    }
}
