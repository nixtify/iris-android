package app.iris.capabilities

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
import app.iris.assistant.ChatCard
import app.iris.capabilities.HostResult.Code
import app.iris.capabilities.anime.AnimeAiring
import app.iris.capabilities.anime.AnimeBehind
import app.iris.capabilities.anime.AnimeChanges
import app.iris.capabilities.anime.AnimeInfo
import app.iris.capabilities.anime.AnimeNext
import app.iris.capabilities.anime.AnimeProgress
import app.iris.capabilities.anime.AnimeRefresh
import app.iris.capabilities.anime.AnimeStatus
import app.iris.skills.TrackerContract
import app.iris.skills.TrackerService
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/** The anime tracker's answers for the model and their cards, from an invented tracker app, at noon. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentAnimeTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val app = Tracker()
    private val tracker = TrackerService(context)
    // the tracker itself asks the phone's clock whether a day is past, so the day must not be in the past
    private val today = LocalDate.now().plusDays(400)
    private val clock = clockAt(today.atTime(12, 0))
    private val airing = AnimeAiring(context, tracker, clock)
    private val next = AnimeNext(context, tracker, clock)
    private val behind = AnimeBehind(context, tracker, clock)
    private val changes = AnimeChanges(context, tracker, clock)
    private val info = AnimeInfo(context, tracker, clock)
    private val lookups = listOf(airing, next, behind, changes, info)
    private val progress = AnimeProgress(tracker)
    private val status = AnimeStatus(tracker)
    private val refresh = AnimeRefresh(tracker)

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
    }

    private fun install() {
        shadowOf(context.packageManager).addOrUpdateProvider(ProviderInfo().apply { packageName = "app.kiyori"; name = "Tracker"; authority = "app.kiyori.tracker" })
        ShadowContentResolver.registerProviderInternal("app.kiyori.tracker", app)
    }
    private fun allowChanges() {
        context.getSharedPreferences("iris-tracker", Context.MODE_PRIVATE).edit().putBoolean("write_enabled", true).commit()
        shadowOf(context).grantPermissions("app.kiyori.permission.WRITE_TRACKER_ACTIONS")
    }

    private fun at(moment: LocalDateTime): Long = moment.atZone(ZoneId.systemDefault()).toEpochSecond()
    private fun watching(title: String, vararg more: Pair<String, Any?>) = mapOf("media_id" to app.watching.size + 1L, "title_romaji" to title, "progress" to 1, "latest_episode" to 1, "episodes_total" to 12, *more)
    private fun airs(title: String, episode: Int, moment: LocalDateTime, vararg more: Pair<String, Any?>) =
        mapOf("media_id" to 9L, "title_romaji" to title, "episode" to episode, "airing_at" to at(moment), "in_my_list" to 1, "list_status" to "CURRENT", *more)
    private fun HostResult.card() = cards.single() as ChatCard.MediaList
    private fun ChatCard.MediaList.rows() = items.map { it.title to it.subtitle }

    @Test fun theEpisodesOfADayAndOfSeveral() {
        install()
        app.airing += listOf(airs("Beispielserie", 4, today.atTime(18, 0)), airs("Musterreihe", 7, today.plusDays(1).atTime(1, 30), "previous_airing_at" to at(today.atTime(1, 30))))
        val day = airing.ask()
        assertEquals("""{"ok":true,"episodes":[{"title":"Beispielserie","episode":4,"at":"${today}T18:00"}]}""", day.json().toString())
        assertEquals(listOf("Beispielserie" to "Folge 4 · 18:00"), day.card().rows())
        val days = airing.ask("date" to "$today", "days" to 2)
        assertEquals(2, days.json().getJSONArray("episodes").length())
        assertEquals(listOf("Beispielserie" to "Folge 4 · heute 18:00", "Musterreihe" to "Folge 7 · morgen 01:30 · verschoben (vorher heute 01:30)"), days.card().rows())
        assertTrue(days.card().title, days.card().title.contains(" – "))
    }

    @Test fun nothingToReportIsAnEmptyListWithoutACard() {
        install()
        app.watching += watching("Beispielserie")
        for ((lookup, field) in listOf(airing to "episodes", next to "episodes", behind to "shows", changes to "changes")) {
            val result = lookup.ask()
            assertEquals("""{"ok":true,"$field":[]}""", result.json().toString())
            assertEquals(lookup.action, emptyList<ChatCard>(), result.cards)
        }
    }

    @Test fun whatIsNextBehindAndMoved() {
        install()
        app.airing += listOf(airs("Fremde Serie", 2, today.atTime(13, 0), "in_my_list" to 0, "list_status" to null), airs("Beispielserie", 4, today.plusDays(1).atTime(18, 0)))
        app.watching += watching("Beispielserie", "progress" to 1, "latest_episode" to 3, "next_episode" to 4, "next_airing_at" to at(today.plusDays(1).atTime(18, 0)), "previous_airing_at" to at(today.atTime(18, 0)))
        app.watching += watching("Musterreihe", "progress" to 2, "latest_episode" to 9)
        assertEquals("""{"ok":true,"episodes":[{"title":"Beispielserie","episode":4,"at":"${today.plusDays(1)}T18:00"}]}""", next.said())
        assertEquals(listOf("Beispielserie" to "Folge 4 · morgen 18:00"), next.ask().card().rows())
        assertEquals("""{"ok":true,"shows":[{"title":"Musterreihe","watched":2,"aired":9},{"title":"Beispielserie","watched":1,"aired":3}]}""", behind.said())
        assertEquals(listOf("Musterreihe" to "Als Nächstes Folge 3 · 7 im Rückstand", "Beispielserie" to "Als Nächstes Folge 2 · 2 im Rückstand"), behind.ask().card().rows())
        assertEquals("""{"ok":true,"changes":[{"title":"Beispielserie","episode":4,"was":"${today}T18:00","now":"${today.plusDays(1)}T18:00"}]}""", changes.said())
        assertEquals(listOf("Beispielserie" to "Folge 4 · morgen 18:00 · verschoben (vorher heute 18:00)"), changes.ask().card().rows())
    }

    /** Nobody knows whether the user is behind while the tracker has not loaded the latest episodes. */
    @Test fun withoutTheLatestEpisodeItDoesNotSayNothingIsOpen() {
        install()
        app.watching += watching("Beispielserie", "latest_episode" to null)
        assertFails(Code.UNAVAILABLE, behind.ask())
    }

    @Test fun oneShowOnTheListAndOneThatIsNot() {
        install()
        app.watching += watching("Beispielserie", "next_episode" to 4)
        app.airing += airs("Fremde Serie", 2, today.plusDays(3).atTime(18, 0), "in_my_list" to 0, "list_status" to null)
        val mine = info.ask("title" to "beispiel serie")
        assertEquals("""{"ok":true,"show":{"title":"Beispielserie","progress":1,"total":12,"status":"watching","next_episode":4,"next_at":null}}""", mine.json().toString())
        assertEquals("no time, no card", emptyList<ChatCard>(), mine.cards)
        val other = info.ask("title" to "Fremde Serie")
        assertEquals("""{"ok":true,"show":{"title":"Fremde Serie","progress":null,"total":null,"status":"not_in_list","next_episode":2,"next_at":"${today.plusDays(3)}T18:00"}}""", other.json().toString())
        assertEquals("the card is about the show of the answer", "Fremde Serie", other.card().items.single().title)
        assertFails(Code.NOT_FOUND, info.ask("title" to "Zirkuszelt"))
    }

    @Test fun whatCannotBeReadIsNotEmpty() {
        val titled = arrayOf<Pair<String, Any>>("title" to "Beispielserie")
        for (lookup in lookups) assertFails(Code.UNAVAILABLE, lookup.ask(*titled))
        install()
        app.answers = { throw SecurityException() }
        for (lookup in lookups) assertFails(Code.DENIED, lookup.ask(*titled))
        app.answers = { throw IllegalStateException() }
        for (lookup in lookups) assertFails(Code.UNAVAILABLE, lookup.ask(*titled))
        // the past and the whole calendar need a newer tracker
        app.answers = null
        assertFails(Code.UNAVAILABLE, airing.ask("all" to true))
        assertFails(Code.UNAVAILABLE, airing.ask("date" to "2020-01-01"))
    }

    @Test fun aChangeNeedsTheAppTheSwitchThePermissionAndAVersionThatCan() {
        val asked = arrayOf<Pair<String, Any>>("title" to "Beispielserie", "episode" to 2, "status" to "paused")
        fun allFail(code: Code) { for (change in listOf(progress, status, refresh)) {
            assertFails(code, change.ask(*asked))
            val looked = runBlocking { change.prepare(HostArgs(JSONObject(mapOf(*asked)), Locale.GERMAN)) }
            assertEquals("nobody is asked", code.id, looked.json().getString("error"))
        } }
        allFail(Code.NO_APP)
        install(); allFail(Code.DISABLED)
        context.getSharedPreferences("iris-tracker", Context.MODE_PRIVATE).edit().putBoolean("write_enabled", true).commit(); allFail(Code.NO_PERMISSION)
        app.version = 1; allowChanges(); allFail(Code.UNSUPPORTED)
        assertEquals(emptyList<String>(), app.changes)
    }

    @Test fun changesReachTheTrackerAndTheirLimitIsShared() {
        install(); allowChanges()
        app.watching += watching("Beispielserie")
        assertEquals("""{"ok":true,"title":"Beispielserie","progress":2}""", progress.said("title" to "beispielserie", "episode" to 2))
        assertEquals("""{"ok":true,"title":"Beispielserie","status":"watching"}""", status.said("title" to "Beispielserie", "status" to "watching"))
        assertEquals("""{"ok":true}""", refresh.said())
        assertFails(Code.BEYOND_TOTAL, progress.ask("title" to "Beispielserie", "episode" to 13))
        assertFails(Code.NOT_IN_LIST, status.ask("title" to "Zirkuszelt", "status" to "paused"))
        assertEquals(listOf("set_progress 1 2", "set_status 1 CURRENT", "refresh"), app.changes)
        repeat(7) { refresh.ask() }
        for (result in listOf(progress.ask("title" to "Beispielserie", "episode" to 3), refresh.ask())) assertFails(Code.RATE_LIMIT, result)
        assertEquals(10, app.changes.size)
        assertEquals("the answers without the AI count with it", "rate_limit", runBlocking { TrackerService(context).perform(TrackerContract.Action.Refresh) })
    }

    @Test fun theTrackersOwnFailureIsAFailure() {
        install(); allowChanges()
        app.watching += watching("Beispielserie")
        app.error = "something_new"
        assertFails(Code.FAILED, progress.ask("title" to "Beispielserie", "episode" to 2))
        app.error = "not_in_list"
        assertFails(Code.NOT_IN_LIST, progress.ask("title" to "Beispielserie", "episode" to 2))
    }

    /** A tracker app; [version] 2 can change its list, none here has the calendar with the past. */
    private class Tracker : ContentProvider() {
        val watching = mutableListOf<Map<String, Any?>>()
        val airing = mutableListOf<Map<String, Any?>>()
        val changes = mutableListOf<String>()
        var version = 2
        var error: String? = null
        var answers: (() -> Cursor)? = null
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
            answers?.let { return it() }
            val rows = if (uri.path == "/watching") watching else {
                fun limit(name: String) = uri.getQueryParameter(name)!!.toLong()
                airing.filter { (it["airing_at"] as Long) in limit("from") until limit("to") && (uri.getQueryParameter("mine") == "0" || it["in_my_list"] == 1) }
            }
            val names = rows.flatMap { it.keys }.distinct().ifEmpty { listOf("media_id") }
            return MatrixCursor(names.toTypedArray()).apply { rows.forEach { row -> addRow(names.map(row::get).toTypedArray()) } }
        }
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
            if (method == "capabilities") return Bundle().apply { putInt("contract_version", version); for (it in listOf("write_progress", "write_status", "refresh")) putBoolean(it, version == 2) }
            changes += listOfNotNull(method, extras?.takeUnless { it.isEmpty }?.let { "${it.getLong("media_id")} ${it.getString("status") ?: it.getInt("progress")}" }).joinToString(" ")
            return Bundle().apply { putBoolean("ok", error == null); putString("error", error) }
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
    }
}
