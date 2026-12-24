package org.stypox.dicio.iris.untis

import android.content.Context
import app.iris.skills.StoredLogin
import app.iris.skills.StoredLogin.Companion.anotherLogin
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.provider.SecretStore
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class UntisFailure { SETUP, LOGIN, NETWORK, BLOCKED, NO_RIGHT, FAILED }
class UntisException(val failure: UntisFailure) : Exception(failure.name)

/** Credentials stay on this device; the password is encrypted with an Android Keystore key. */
object UntisPrefs {
    private val secrets by lazy { SecretStore.keystore() }
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("iris-untis", Context.MODE_PRIVATE)
    fun server(c: Context) = prefs(c).getString("server", "").orEmpty()
    fun school(c: Context) = prefs(c).getString("school", "").orEmpty()
    fun user(c: Context) = prefs(c).getString("user", "").orEmpty()
    fun password(c: Context): String? = prefs(c).getString("password", null)?.let { secrets.decrypt(it) }?.takeIf { it.isNotEmpty() }
    fun configured(c: Context) = server(c).isNotBlank() && school(c).isNotBlank() && user(c).isNotBlank() && password(c) != null
    /** @throws IllegalArgumentException for an unusable server, school, user or password; nothing is stored then. */
    fun save(c: Context, server: String, school: String, user: String, password: String) {
        val host = requireNotNull(UntisClient.normalizeServer(server)) { "server" }
        require(school.trim().length in 1..80 && school.none { it.isISOControl() }) { "school" }
        require(user.trim().length in 1..120 && user.none { it.isISOControl() }) { "user" }
        require(password.length in 1..200) { "password" }
        prefs(c).edit().putString("server", host).putString("school", school.trim()).putString("user", user.trim()).putString("password", secrets.encrypt(password)).anotherLogin(prefs(c)).apply()
    }
    fun clear(c: Context) { prefs(c).edit().clear().anotherLogin(prefs(c)).apply() }
    internal fun login(c: Context) = StoredLogin(prefs(c))
}

/**
 * Direct requests from the phone to the user's own WebUntis server (no Iris server). This uses the community-documented
 * interfaces of WebUntis; Untis publishes no official student API, and a school may switch access off.
 */
class UntisClient(private val http: OkHttpClient = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).followRedirects(false).build()) {
    data class Session(val server: String, val school: String, val sessionId: String, val personId: Long, val personType: Int, val klasseId: Long)

    companion object {
        private val ISO = DateTimeFormatter.BASIC_ISO_DATE
        const val SCHOOL_SEARCH_URL = "https://schoolsearch.webuntis.com/schoolquery2"
        /** Host name only: "mese.webuntis.com". Accepts a pasted https URL, rejects anything with credentials, ports or odd characters. */
        fun normalizeServer(raw: String): String? {
            val t = raw.trim().removePrefix("https://").removePrefix("http://").trimEnd('/').substringBefore('/').lowercase()
            return t.takeIf { it.length in 4..120 && it.contains('.') && Regex("[a-z0-9]([a-z0-9.-]*[a-z0-9])?").matches(it) && !t.contains("..") }
        }
        fun cookie(s: Session) = "JSESSIONID=${s.sessionId}; schoolname=_${java.util.Base64.getEncoder().encodeToString(s.school.toByteArray())}"
        fun rpcBody(method: String, params: JSONObject): String = JSONObject().put("id", "iris").put("method", method).put("params", params).put("jsonrpc", "2.0").toString()
        fun timetableParams(id: Long, type: Int, from: LocalDate, to: LocalDate): JSONObject {
            val options = JSONObject().put("element", JSONObject().put("id", id).put("type", type))
                .put("startDate", from.format(ISO).toInt()).put("endDate", to.format(ISO).toInt())
                .put("showInfo", true).put("showSubstText", true).put("showLsText", true).put("showStudentgroup", false)
                .put("klasseFields", JSONArray(listOf("id", "name"))).put("roomFields", JSONArray(listOf("id", "name", "longname")))
                .put("subjectFields", JSONArray(listOf("id", "name", "longname"))).put("teacherFields", JSONArray(listOf("id", "name", "longname")))
            return JSONObject().put("options", options)
        }
    }

    private fun url(server: String, path: String) = "https://$server/WebUntis/$path".toHttpUrl()

    suspend fun login(server: String, school: String, user: String, password: String): Session {
        val body = rpcBody("authenticate", JSONObject().put("user", user).put("password", password).put("client", "Iris"))
        val request = Request.Builder().url(url(server, "jsonrpc.do").newBuilder().addQueryParameter("school", school).build())
            .post(body.toRequestBody("application/json".toMediaType())).header("Accept", "application/json").build()
        val (code, text) = execute(request)
        if (code == 403 || code == 404) throw UntisException(UntisFailure.BLOCKED)
        if (code !in 200..299) throw UntisException(UntisFailure.FAILED)
        val json = try { JSONObject(text) } catch (_: Exception) { throw UntisException(UntisFailure.FAILED) }
        json.optJSONObject("error")?.let { e -> throw UntisException(if (e.optInt("code") == -32601) UntisFailure.BLOCKED else UntisFailure.LOGIN) }
        val r = json.optJSONObject("result") ?: throw UntisException(UntisFailure.FAILED)
        if (r.has("code")) throw UntisException(UntisFailure.LOGIN)
        val sid = r.optString("sessionId").takeIf { it.isNotBlank() } ?: throw UntisException(UntisFailure.LOGIN)
        return Session(server, school, sid, r.optLong("personId"), r.optInt("personType"), r.optLong("klasseId"))
    }

    suspend fun logout(s: Session) {
        try { execute(Request.Builder().url(url(s.server, "jsonrpc.do").newBuilder().addQueryParameter("school", s.school).build())
            .header("Cookie", cookie(s)).post(rpcBody("logout", JSONObject()).toRequestBody("application/json".toMediaType())).build()) } catch (_: Exception) { }
    }

    suspend fun timetable(s: Session, from: LocalDate, to: LocalDate): List<UntisLesson> {
        suspend fun fetch(id: Long, type: Int): JSONObject {
            val request = Request.Builder().url(url(s.server, "jsonrpc.do").newBuilder().addQueryParameter("school", s.school).build())
                .header("Cookie", cookie(s)).post(rpcBody("getTimetable", timetableParams(id, type, from, to)).toRequestBody("application/json".toMediaType())).build()
            val (code, text) = execute(request)
            if (code !in 200..299) throw UntisException(UntisFailure.FAILED)
            return try { JSONObject(text) } catch (_: Exception) { throw UntisException(UntisFailure.FAILED) }
        }
        var json = fetch(s.personId, if (s.personType > 0) s.personType else 5)
        if (json.has("error") && s.klasseId > 0) json = fetch(s.klasseId, 1) // some schools only allow the class timetable
        if (json.has("error")) throw UntisException(UntisFailure.NO_RIGHT)
        return UntisParse.timetable(json.optJSONArray("result") ?: JSONArray())
    }

    private suspend fun rest(s: Session, path: String, query: Map<String, String>): JSONObject {
        val b = url(s.server, path).newBuilder(); query.forEach { (k, v) -> b.addQueryParameter(k, v) }
        val (code, text) = execute(Request.Builder().url(b.build()).header("Cookie", cookie(s)).header("Accept", "application/json").build())
        if (code == 401 || code == 403) throw UntisException(UntisFailure.NO_RIGHT)
        if (code !in 200..299) throw UntisException(UntisFailure.FAILED)
        return try { JSONObject(text) } catch (_: Exception) { throw UntisException(UntisFailure.FAILED) }
    }
    suspend fun homework(s: Session, from: LocalDate, to: LocalDate) = UntisParse.homework(rest(s, "api/homeworks/lessons", mapOf("startDate" to from.format(ISO), "endDate" to to.format(ISO))))
    suspend fun exams(s: Session, from: LocalDate, to: LocalDate) = UntisParse.exams(rest(s, "api/exams", mapOf("startDate" to from.format(ISO), "endDate" to to.format(ISO), "klasseId" to (-1).toString(), "withGrades" to "false")))

    /**
     * The school's inbox. The WebUntis web client reads it from a REST endpoint that needs a bearer token; this is community
     * documentation, not an official interface, so any surprise ends as a named failure, never as "no messages".
     */
    suspend fun messages(s: Session): List<UntisMessage> {
        val (tc, token) = execute(Request.Builder().url(url(s.server, "api/token/new")).header("Cookie", cookie(s)).header("Accept", "text/plain").build())
        if (tc == 401 || tc == 403) throw UntisException(UntisFailure.NO_RIGHT)
        if (tc !in 200..299 || token.isBlank() || token.length > 4000) throw UntisException(UntisFailure.FAILED)
        val (code, text) = execute(Request.Builder().url(url(s.server, "api/rest/view/v1/messages")).header("Cookie", cookie(s))
            .header("Authorization", "Bearer " + token.trim().trim('"')).header("Accept", "application/json").build())
        if (code == 401 || code == 403 || code == 404) throw UntisException(UntisFailure.NO_RIGHT)
        if (code !in 200..299) throw UntisException(UntisFailure.FAILED)
        return UntisParse.messages(text)
    }

    /** Public school search of Untis (the same one the Untis apps use). Sends only the typed search text. */
    suspend fun searchSchools(query: String): List<UntisSchool> {
        val q = query.trim().take(80)
        if (q.length < 3) return emptyList()
        val body = rpcBody("searchSchool", JSONObject()).let { JSONObject().put("id", "iris").put("method", "searchSchool").put("params", JSONArray().put(JSONObject().put("search", q))).put("jsonrpc", "2.0").toString() }
        val (code, text) = execute(Request.Builder().url(SCHOOL_SEARCH_URL).post(body.toRequestBody("application/json".toMediaType())).header("Accept", "application/json").build())
        if (code !in 200..299) throw UntisException(UntisFailure.FAILED)
        return UntisSchoolParse.schools(text)
    }

    private suspend fun execute(request: Request): Pair<Int, String> = suspendCancellableCoroutine { c ->
        val call = http.newCall(request)
        c.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (c.isActive) c.resumeWithException(UntisException(UntisFailure.NETWORK)) }
            override fun onResponse(call: Call, response: Response) {
                response.use { r ->
                    val text = try { r.body?.string().orEmpty() } catch (e: IOException) { if (c.isActive) c.resumeWithException(UntisException(UntisFailure.NETWORK)); return }
                    if (c.isActive) c.resume(r.code to text.take(3_000_000))
                }
            }
        })
    }
}
