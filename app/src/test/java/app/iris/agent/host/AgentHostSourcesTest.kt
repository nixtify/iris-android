package app.iris.agent.host

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.TestKeystore
import app.iris.assistant.ChatCard
import app.iris.skills.UntisService
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Collections
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.stypox.dicio.iris.untis.UntisClient
import org.stypox.dicio.iris.untis.UntisPrefs

/** School and anime data for the model, from invented answers of the school's server and of the tracker app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentHostSourcesTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val day = LocalDate.now().plusDays(1)
    private val asked = Collections.synchronizedList(mutableListOf<String>())
    private val school = mutableMapOf<String, String>()
    private val untis = UntisClient(OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val method = request.body?.let { b -> JSONObject(Buffer().also(b::writeTo).readUtf8()).getString("method") } ?: request.url.encodedPath.substringAfterLast("WebUntis/")
        asked += method
        val body = school[method] ?: """{"error":{"code":-8500}}"""
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("").body(body.toResponseBody()).build()
    }.build())
    private val actions = HostActions(context, UntisService(context, untis))

    @Before fun begin() {
        TestKeystore.install()
        UntisPrefs.save(context, "schule.example.org", "Musterschule", "max.muster", "example-password")
        school["authenticate"] = """{"result":{"sessionId":"S","personId":1,"personType":5,"klasseId":2}}"""
        school["logout"] = """{"result":null}"""
        actions.turn = HostTurn(context, "de")
    }

    @After fun end() = UntisPrefs.clear(context)

    private fun call(action: String, vararg args: Pair<String, Any>) = JSONObject(actions.call(action, JSONObject(mapOf(*args)).toString()))
    private fun number(d: LocalDate) = d.format(DateTimeFormatter.BASIC_ISO_DATE).toInt()

    private fun lesson(from: Int, to: Int, subject: String, vararg extra: Pair<String, Any>) = JSONObject(mapOf("date" to number(day), "startTime" to from, "endTime" to to, *extra))
        .put("su", JSONArray().put(JSONObject().put("name", subject))).put("ro", JSONArray().put(JSONObject().put("name", "R1"))).put("te", JSONArray().put(JSONObject().put("name", "MUS")))

    @Test fun lessonsComeWithTimeRoomTeacherAndState() {
        school["getTimetable"] = JSONObject().put("result", JSONArray().put(lesson(800, 845, "Mathematik")).put(lesson(850, 935, "Deutsch", "code" to "cancelled"))).toString()
        school["api/exams"] = """{"data":{"exams":[]}}"""
        val days = call("school.timetable", "date" to day.toString()).getJSONArray("days")
        assertEquals("$day", days.getJSONObject(0).getString("date"))
        val lessons = days.getJSONObject(0).getJSONArray("lessons")
        assertEquals("""{"start":"08:00","end":"08:45","subject":"Mathematik","room":"R1","teacher":"MUS","state":"regular"}""", lessons.getJSONObject(0).toString())
        assertEquals("cancelled", lessons.getJSONObject(1).getString("state"))
        val changes = call("school.cancelled", "date" to day.toString()).getJSONArray("changes")
        assertEquals("Deutsch $day", changes.getJSONObject(0).run { getString("subject") + " " + getString("date") })
        assertEquals(1, changes.length())
        assertEquals("Mathematik", call("school.next_lesson", "subject" to "Mathe").getJSONObject("lesson").getString("subject"))
        assertTrue(call("school.next_lesson", "subject" to "Physik").isNull("lesson"))
        assertEquals("every login is closed again", asked.count { it == "authenticate" }, asked.count { it == "logout" })
        assertTrue(actions.turn.cards().first() is ChatCard.Timetable)
    }

    @Test fun homeworkAndExamsAreNarrowedToASubject() {
        school["api/homeworks/lessons"] = """{"data":{"lessons":[{"id":1,"subject":"Mathematik"},{"id":2,"subject":"Deutsch"}],"homeworks":[
            {"lessonId":1,"dueDate":${number(day)},"text":"S. 12 Nr. 3","completed":false},{"lessonId":2,"dueDate":${number(day)},"text":"Gedicht lernen","completed":true}]}}"""
        school["api/exams"] = """{"data":{"exams":[{"examDate":${number(day)},"startTime":1000,"endTime":1130,"subject":"Mathematik","name":"Klausur 1","rooms":["R1"]}]}}"""
        assertEquals(2, call("school.homework").getJSONArray("homework").length())
        assertEquals("""[{"due":"$day","subject":"Mathematik","text":"S. 12 Nr. 3","done":false}]""", call("school.homework", "subject" to "Mathematik").getJSONArray("homework").toString())
        assertEquals("""[{"date":"$day","start":"10:00","end":"11:30","subject":"Mathematik","kind":"Klausur 1","room":"R1"}]""", call("school.exams").getJSONArray("exams").toString())
        assertEquals(0, call("school.exams", "subject" to "Deutsch").getJSONArray("exams").length())
    }

    @Test fun aRefusedLoginIsNamedAndNeverReadsAsNoLessons() {
        school["authenticate"] = """{"error":{"code":-8504}}"""
        val refused = call("school.timetable")
        assertEquals("denied", refused.getString("error"))
        assertTrue(refused.getString("message"), refused.getString("message").contains("Anmeldung"))
    }

    @Test fun theTrackersEpisodesAndChangesFollowTheContract() {
        val tracker = Tracker(day.atTime(18, 0).atZone(ZoneId.systemDefault()).toEpochSecond())
        shadowOf(context.packageManager).addOrUpdateProvider(ProviderInfo().apply { packageName = "app.kiyori"; name = "Tracker"; authority = "app.kiyori.tracker" })
        ShadowContentResolver.registerProviderInternal("app.kiyori.tracker", tracker)
        assertEquals("""[{"title":"Beispielserie","episode":4,"at":"${day}T18:00"}]""", call("anime.airing", "date" to day.toString()).getJSONArray("episodes").toString())
        assertEquals("Beispielserie", call("anime.next").getJSONArray("episodes").getJSONObject(0).getString("title"))
        assertEquals("""[{"title":"Beispielserie","watched":1,"aired":3}]""", call("anime.behind").getJSONArray("shows").toString())
        assertEquals("""{"title":"Beispielserie","progress":1,"total":12,"status":"watching","next_episode":4,"next_at":"${day}T18:00"}""", call("anime.info", "title" to "beispiel serie").getJSONObject("show").toString())
        assertEquals("not_found", call("anime.info", "title" to "Zirkuszelt").getString("error"))
        // writing is off until the user switches it on
        assertEquals("disabled", call("anime.progress", "title" to "Beispielserie", "episode" to 2).getString("error"))
        context.getSharedPreferences("iris-tracker", Context.MODE_PRIVATE).edit().putBoolean("write_enabled", true).commit()
        shadowOf(context).grantPermissions("app.kiyori.permission.WRITE_TRACKER_ACTIONS")
        assertEquals("beyond_total", call("anime.progress", "title" to "Beispielserie", "episode" to 13).getString("error"))
        assertEquals("not_in_list", call("anime.status", "title" to "Zirkuszelt", "status" to "paused").getString("error"))
        assertEquals("""{"ok":true}""", call("anime.status", "title" to "Beispielserie", "status" to "watching").toString())
        assertEquals("""{"ok":true}""", call("anime.progress", "title" to "Beispielserie", "episode" to 2).toString())
        assertEquals(listOf("set_status 5 CURRENT", "set_progress 5 2"), tracker.changes)
    }

    /** A tracker app with one show the user watches. */
    private class Tracker(private val airing: Long) : ContentProvider() {
        val changes = mutableListOf<String>()
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
            val show = mapOf<String, Any?>("media_id" to 5L, "title_romaji" to "Beispielserie", "progress" to 1, "latest_episode" to 3, "next_episode" to 4, "next_airing_at" to airing, "episodes_total" to 12,
                "episode" to 4, "airing_at" to airing, "in_my_list" to 1, "list_status" to "CURRENT")
            return MatrixCursor(show.keys.toTypedArray()).apply { addRow(show.values.toTypedArray()) }
        }
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
            if (method == "capabilities") return Bundle().apply { putInt("contract_version", 2); putBoolean("write_progress", true); putBoolean("write_status", true) }
            changes += "$method ${extras!!.getLong("media_id")} ${extras.getString("status") ?: extras.getInt("progress")}"
            return Bundle().apply { putBoolean("ok", true) }
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
    }
}
