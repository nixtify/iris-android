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
import app.iris.capabilities.HiltTestApp
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/** Anime data for the model, from invented answers of the tracker app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentHostSourcesTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val day = LocalDate.now().plusDays(1)
    private val actions = HostActions(context)

    @Before fun begin() { actions.turn = HostTurn(context, "de") }

    private fun call(action: String, vararg args: Pair<String, Any>) = JSONObject(actions.call(action, JSONObject(mapOf(*args)).toString()))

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
        assertEquals("""{"ok":true,"title":"Beispielserie","status":"watching"}""", call("anime.status", "title" to "Beispielserie", "status" to "watching").toString())
        assertEquals("""{"ok":true,"title":"Beispielserie","progress":2}""", call("anime.progress", "title" to "Beispielserie", "episode" to 2).toString())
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
