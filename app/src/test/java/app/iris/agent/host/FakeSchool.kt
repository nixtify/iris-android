package app.iris.agent.host

import android.content.Context
import app.iris.agent.TestKeystore
import app.iris.skills.UntisService
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Collections
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.untis.UntisClient
import org.stypox.dicio.iris.untis.UntisPrefs

/** A school's Untis server with invented lessons: [untis] talks to it as to a real one. */
internal class FakeSchool(private val context: Context) {
    /** What the server was asked, in order, and what it answers to each method. */
    val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())
    val answers = mutableMapOf(
        "authenticate" to """{"result":{"sessionId":"S","personId":1,"personType":5,"klasseId":2}}""",
        "logout" to """{"result":null}""",
        "api/exams" to """{"data":{"exams":[]}}""",
    )
    /** The status of what the server does not answer with 200. */
    val codes = mutableMapOf<String, Int>()
    /** Runs before the server answers a method; it may take its time or throw. */
    @Volatile var before: (String) -> Unit = {}
    val untis = UntisService(context, UntisClient(OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val method = request.body?.let { b -> JSONObject(Buffer().also(b::writeTo).readUtf8()).getString("method") } ?: request.url.encodedPath.substringAfterLast("WebUntis/")
        asked += method
        before(method)
        val body = answers[method] ?: """{"error":{"code":-8500}}"""
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(codes[method] ?: 200).message("").body(body.toResponseBody()).build()
    }.build()))

    fun signIn() {
        TestKeystore.install()
        UntisPrefs.save(context, "schule.example.org", "Musterschule", "max.muster", "example-password")
    }

    fun signOut() = UntisPrefs.clear(context)

    fun lessons(vararg lessons: JSONObject) { answers["getTimetable"] = JSONObject().put("result", JSONArray(lessons.toList())).toString() }

    fun lesson(day: LocalDate, from: Int, to: Int, subject: String, vararg extra: Pair<String, Any>): JSONObject =
        JSONObject(mapOf("date" to number(day), "startTime" to from, "endTime" to to, *extra)).put("su", named(subject)).put("ro", named("R1")).put("te", named("MUS"))

    fun number(day: LocalDate): Int = day.format(DateTimeFormatter.BASIC_ISO_DATE).toInt()

    private fun named(name: String) = JSONArray().put(JSONObject().put("name", name))
}
