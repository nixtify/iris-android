package app.iris.ui

import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.ReadOnlyProvider
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import app.iris.core.CoreBridge
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/**
 * "Rückgängig" after something Iris may have done: Android did not confirm it, or the user ended the line in the middle. It still means the
 * last request, and what came before stays.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class EndToEndTestUndoUnsure {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val lists = ListFixtures(context)
    private val before = Locale.getDefault()
    private lateinit var assistant: Assistant

    /** What the other app was told to change. */
    private val changes = mutableListOf<String>()
    private var whileChanging: () -> Unit = {}

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        CoreBridge.reset()
        clear()
        assistant = Assistant(context)
        assertTrue(assistant.say("Setz Milch auf die Einkaufsliste").ok)
    }

    @After fun end() { clear(); Locale.setDefault(before) }

    private fun clear() { lists.clear(); EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } } }

    private fun undo() = assistant.say("Rückgängig")

    private fun list() = lists.titles()

    private fun milkStays(changed: Int = 1) {
        assertEquals(changes.toString(), changed, changes.size)
        val undone = undo()
        assertFalse(undone.text, undone.ok)
        assertTrue(undone.text, "nicht zurücknehmen" in undone.text)
        assertEquals(listOf("Milch"), list())
    }

    /** Says yes, and ends the line at the moment the other app makes its change. */
    private fun yesAndStop() {
        lateinit var line: Job
        whileChanging = { line.cancel() }
        runBlocking { line = CoroutineScope(Dispatchers.Default).launch { assistant.respond("Ja") }; line.join() }
    }

    // appointments

    private fun appointment(verifies: Boolean = true) {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, WritableCalendar(verifies))
        assistant.say("Trag morgen um 15 Uhr Zahnarzt in den Kalender ein")
    }

    @Test fun anAppointment() { appointment(); assertTrue(assistant.say("Ja").ok); milkStays() }

    @Test fun anAppointmentTheCalendarDoesNotConfirm() { appointment(verifies = false); assertFalse(assistant.say("Ja").ok); milkStays() }

    @Test fun anAppointmentWhileTheUserEndsTheLine() { appointment(); yesAndStop(); milkStays() }

    private inner class WritableCalendar(private val verifies: Boolean) : ReadOnlyProvider() {
        private var event: ContentValues? = null
        override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor = MatrixCursor(columns!!).apply {
            if (uri.pathSegments.first() == "calendars") addRow(arrayOf<Any>(1L, "Privat", CalendarContract.Calendars.CAL_ACCESS_OWNER))
            else event?.takeIf { verifies }?.let { addRow(arrayOf<Any>(it.getAsString("title"), it.getAsLong("dtstart"), it.getAsLong("dtend"), 1L)) }
        }
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            event = values
            changes += "event"
            whileChanging()
            return Uri.parse("content://com.android.calendar/events/5")
        }
    }

    // the anime tracker

    private fun episode(answer: String?) {
        shadowOf(context.packageManager).addOrUpdateProvider(ProviderInfo().apply { packageName = "app.kiyori"; name = "Tracker"; authority = "app.kiyori.tracker" })
        ShadowContentResolver.registerProviderInternal("app.kiyori.tracker", Tracker(answer))
        context.getSharedPreferences("iris-tracker", Context.MODE_PRIVATE).edit().putBoolean("write_enabled", true).commit()
        shadowOf(context).grantPermissions("app.kiyori.permission.WRITE_TRACKER_ACTIONS")
        assistant.say("Setz Beispielserie auf Folge 2")
    }

    @Test fun anEpisode() { episode(answer = null); assertTrue(assistant.say("Ja").ok); milkStays() }

    @Test fun anEpisodeThatMayHaveFailed() { episode(answer = "failed"); assertFalse(assistant.say("Ja").ok); milkStays() }

    @Test fun anEpisodeWhileTheUserEndsTheLine() { episode(answer = null); yesAndStop(); milkStays() }

    /** Surely nothing happened, so the last thing done is the milk. */
    @Test fun anEpisodeTheTrackerRefuses() {
        episode(answer = "beyond_total")
        assertFalse(assistant.say("Ja").ok)
        assertTrue(undo().ok)
        assertEquals(emptyList<String>(), list())
    }

    /** A tracker app that answers every change with the error [answer], or with ok. */
    private inner class Tracker(private val answer: String?) : ReadOnlyProvider() {
        override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor =
            MatrixCursor(arrayOf("media_id", "title_romaji", "progress", "latest_episode", "episodes_total")).apply { addRow(arrayOf<Any?>(5L, "Beispielserie", 1, 3, 12)) }
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
            if (method == "capabilities") return Bundle().apply { putInt("contract_version", 2); putBoolean("write_progress", true); putBoolean("write_status", true) }
            changes += method
            whileChanging()
            return Bundle().apply { putBoolean("ok", answer == null); answer?.let { putString("error", it) } }
        }
    }
}
