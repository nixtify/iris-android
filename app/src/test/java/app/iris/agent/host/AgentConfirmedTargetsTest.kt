package app.iris.agent.host

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import app.iris.capabilities.HiltTestApp
import app.iris.skills.FavoritesService
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowLog
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

/**
 * What the user is asked about first happens to exactly the thing in the question, or not at all: forgetting, the anime list,
 * calls and favorites marked "ask first". A similar name changes nothing, and the choice it offers works. Invented names.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentConfirmedTargetsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val actions = HostActions(context)

    @Before fun begin() {
        MemoryStore.clear(context); MemoryStore.setUseMemory(context, true)
        actions.turn = HostTurn(context, "de")
    }

    private fun call(action: String, vararg args: Pair<String, Any>) = JSONObject(actions.call(action, JSONObject(mapOf(*args)).toString()))
    private fun looks(action: String, vararg args: Pair<String, Any>) = JSONObject(actions.prepare(action, JSONObject(mapOf(*args)).toString()))
    private fun JSONObject.strings(name: String) = getJSONArray(name).let { a -> List(a.length()) { a.getString(it) } }
    /** The call was not carried out; the choices it offers. */
    private fun JSONObject.offered(): List<String> { assertEquals(toString(), "ambiguous", getString("error")); return strings("choices") }
    private fun facts() = call("memory.recall").strings("facts")
    private fun started() = shadowOf(context).nextStartedActivity

    @Test fun onlyTheEntryItselfIsForgotten() {
        for ((kept, asked) in listOf("Lieblingsfarbe ist Grün" to "Lieblingsfarbe ist Blau", "Schwester heißt Mia Muster" to "Schwester heißt Pia Muster",
            "Arzttermin am 3. Mai" to "Arzttermin am 8. Mai", "Mag keine Pilze" to "Pilze", "Türcode 4711" to "Türcode 4712")) {
            MemoryStore.clear(context)
            call("memory.remember", "fact" to kept); call("memory.remember", "fact" to "Wohnt in Musterstadt")
            val choice = call("memory.forget", "fact" to asked).offered().single()
            assertEquals("the question has the entry's own words", """{"ask":false,"args":{"fact":"$kept"}}""", looks("memory.forget", "fact" to asked).toString())
            assertEquals(kept, choice)
            assertEquals("nothing is gone", listOf(kept, "Wohnt in Musterstadt"), facts())
            assertEquals("""{"ok":true,"fact":"$kept"}""", call("memory.forget", "fact" to choice).toString())
            assertEquals(listOf("Wohnt in Musterstadt"), facts())
        }
        assertEquals("not_found", call("memory.forget", "fact" to "Zirkuszelt").getString("error"))
    }

    @Test fun aChoiceFromAnEarlierTurnIsNotTakenForSomethingElse() {
        call("memory.remember", "fact" to "Türcode 4711")
        assertEquals(listOf("Türcode 4711"), call("memory.forget", "fact" to "Türcode").offered())
        MemoryStore.clear(context); call("memory.remember", "fact" to "Türcode 4712")
        assertEquals(listOf("Türcode 4712"), call("memory.forget", "fact" to "Türcode 4711").offered())
        assertEquals(listOf("Türcode 4712"), facts())
    }

    @Test fun onlyTheShowItselfIsChanged() {
        val tracker = Tracker()
        shadowOf(context.packageManager).addOrUpdateProvider(ProviderInfo().apply { packageName = "app.kiyori"; name = "Tracker"; authority = "app.kiyori.tracker" })
        ShadowContentResolver.registerProviderInternal("app.kiyori.tracker", tracker)
        context.getSharedPreferences("iris-tracker", Context.MODE_PRIVATE).edit().putBoolean("write_enabled", true).commit()
        shadowOf(context).grantPermissions("app.kiyori.permission.WRITE_TRACKER_ACTIONS")
        val seasons = setOf("Beispielserie Staffel 2", "Beispielserie Staffel 3")
        for (title in listOf("Beispielserie", "Beispielserie 3")) {
            val progress = call("anime.progress", "title" to title, "episode" to 2).offered()
            assertTrue("$title: $progress", progress.isNotEmpty() && seasons.containsAll(progress))
            assertEquals(progress, call("anime.status", "title" to title, "status" to "paused").offered())
        }
        assertEquals(seasons, call("anime.progress", "title" to "Beispielserie", "episode" to 2).offered().toSet())
        for (title in listOf("Die Beispielserie Zwei", "Ganz anderer Titel")) assertEquals("not_in_list", call("anime.progress", "title" to title, "episode" to 2).getString("error"))
        assertEquals("""{"ask":false,"args":{"title":"Beispielserie Staffel 3"}}""", looks("anime.progress", "title" to "beispielserie staffel 3", "episode" to 2).toString())
        assertEquals(seasons, looks("anime.progress", "title" to "Beispielserie", "episode" to 2).offered().toSet())
        assertEquals("nobody is asked for a change the tracker refuses", "beyond_total", looks("anime.progress", "title" to "Beispielserie Staffel 3", "episode" to 99).getString("error"))
        assertEquals("the tracker heard of nothing", emptyList<String>(), tracker.changes)
        assertEquals("""{"ok":true,"title":"Beispielserie Staffel 3","progress":2}""", call("anime.progress", "title" to "beispielserie staffel 3", "episode" to 2).toString())
        assertEquals("""{"ok":true,"title":"Beispielserie Staffel 2","status":"paused"}""", call("anime.status", "title" to "Beispielserie Staffel 2", "status" to "paused").toString())
        assertEquals(listOf("set_progress 6 2", "set_status 5 PAUSED"), tracker.changes)
    }

    @Test fun onlyTheContactInTheQuestionIsCalled() {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, FakeContacts(
            Triple("Oma Erika", "0151 1111111", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE),
            Triple("Dr. Beispiel", "030 5550001", ContactsContract.CommonDataKinds.Phone.TYPE_HOME),
            Triple("Dr. Beispiel", "0151 5551234", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE),
            Triple("Мама", "0151 3333333", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE),
        ))
        val choice = call("call.start", "contact" to "Oma").offered().single()
        assertEquals("Oma Erika (Mobil)", choice)
        assertEquals("the question has the real name", """{"ask":false,"args":{"contact":"$choice"}}""", looks("call.start", "contact" to "Oma").toString())
        val numbers = call("call.start", "contact" to "Dr. Beispiel").offered()
        assertEquals("the user picks before anybody is asked", numbers, looks("call.start", "contact" to "Dr. Beispiel").offered())
        assertEquals(listOf("Dr. Beispiel (Privat)", "Dr. Beispiel (Mobil)"), numbers)
        assertEquals("not_found", call("call.start", "contact" to "Zirkuszelt").getString("error"))
        assertNull("nobody was called", started())
        for ((said, name, number) in listOf(Triple(choice, choice, "0151 1111111"), Triple("oma erika", choice, "0151 1111111"),
            Triple(numbers[0], numbers[0], "030 5550001"), Triple(numbers[1], numbers[1], "0151 5551234"), Triple("Мама", "Мама (Mobil)", "0151 3333333"))) {
            assertEquals("""{"ok":true,"contact":"$name","dialer_opened":true}""", call("call.start", "contact" to said).toString())
            assertEquals(number, started().data?.schemeSpecificPart)
        }
    }

    @Test fun twoNumbersOfOneNameAndLabelAreToldApartByTheirLastDigitsOnly() {
        val mobile = ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, FakeContacts(
            Triple("Dr. Beispiel", "0151 5551234", mobile), Triple("Dr. Beispiel", "0151 5555678", mobile),
            Triple("Sam", "0151 23456789", mobile), Triple("Sam", "0171 23456789", mobile),
        ))
        val choices = call("call.start", "contact" to "Dr. Beispiel").offered()
        assertEquals(listOf("Dr. Beispiel (Mobil, ...1234)", "Dr. Beispiel (Mobil, ...5678)"), choices)
        assertNull(started())
        assertEquals("""{"ok":true,"contact":"Dr. Beispiel (Mobil, ...5678)","dialer_opened":true}""", call("call.start", "contact" to choices[1]).toString())
        assertEquals("0151 5555678", started().data?.schemeSpecificPart)
        // the last nine digits are the same: nobody is called, whichever name comes back
        for (said in call("call.start", "contact" to "Sam").offered() + "Sam (Mobil, ...6789)" + "Sam (Mobil, ...123456789)") call("call.start", "contact" to said).offered()
        assertNull(started())
        assertEquals(emptyList<String>(), ShadowLog.getLogs().filter { it.tag.startsWith("Iris") && it.msg.any(Char::isDigit) }.map { it.msg })
    }

    @Test fun aFavoriteMarkedAskFirstRunsOnlyUnderItsOwnName() {
        val favorites = FavoritesService(context)
        favorites.save(UserAction("a", "Vereinsseite", listOf("verein", "club"), UserActionType.OPEN_URL, "https://example.org/", confirm = true))
        favorites.save(UserAction("b", "Kantine", listOf("essen"), UserActionType.OPEN_URL, "https://example.com/", confirm = false))
        for (name in listOf("Vereinsseite", "VEREINSSEITE", "verein", "Club")) assertEquals(name, """{"ask":true,"args":{"name":"Vereinsseite"}}""", looks("favorite.run", "name" to name).toString())
        for (name in listOf("vereins seite", "Vereinseite", "die Vereinsseite", "Vereinsseite bitte")) {
            // the question has the real name; without one nothing happens under the wrong name
            assertEquals(name, """{"ask":true,"args":{"name":"Vereinsseite"}}""", looks("favorite.run", "name" to name).toString())
            assertEquals(name, listOf("Vereinsseite"), call("favorite.run", "name" to name).offered())
        }
        assertNull(started())
        assertEquals("""{"ok":true,"name":"Vereinsseite"}""", call("favorite.run", "name" to "vereinsseite").toString())
        assertEquals("https://example.org/", started().dataString)
        // one without the mark opens for a similar name as before, and the answer names it
        assertEquals("""{"ok":true,"name":"Kantine"}""", call("favorite.run", "name" to "Kantiene").toString())
        assertEquals("https://example.com/", started().dataString)
    }

    /** A tracker app with two seasons of one show. */
    private class Tracker : ReadOnlyProvider() {
        val changes = mutableListOf<String>()
        override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor =
            MatrixCursor(arrayOf("media_id", "title_romaji", "progress", "latest_episode", "episodes_total")).apply {
                addRow(arrayOf<Any?>(5L, "Beispielserie Staffel 2", 1, 3, 12)); addRow(arrayOf<Any?>(6L, "Beispielserie Staffel 3", 0, 1, 12))
            }
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
            if (method == "capabilities") return Bundle().apply { putInt("contract_version", 2); putBoolean("write_progress", true); putBoolean("write_status", true) }
            changes += "$method ${extras!!.getLong("media_id")} ${extras.getString("status") ?: extras.getInt("progress")}"
            return Bundle().apply { putBoolean("ok", true) }
        }
    }
}
