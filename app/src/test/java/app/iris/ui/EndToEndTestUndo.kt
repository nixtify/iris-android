package app.iris.ui

import android.Manifest
import android.app.Application
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.FakeContacts
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import app.iris.capabilities.flashlight
import app.iris.capabilities.install
import app.iris.core.CoreBridge
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.skills.FavoritesService
import java.util.Locale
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
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

/**
 * "Rückgängig" without a model means the last request, also when the app carried it out without the core: then Iris says what she cannot take
 * back, and what came before stays.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class EndToEndTestUndo {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val lists = ListFixtures(context)
    private val before = Locale.getDefault()
    private lateinit var assistant: Assistant

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        CoreBridge.reset()
        MemoryStore.clear(context); MemoryStore.setUseMemory(context, true)
        clear()
        assistant = Assistant(context)
    }

    @After fun end() { clear(); FavoritesService(context).run { all().forEach { remove(it.id) } }; MemoryStore.clear(context); Locale.setDefault(before) }

    private fun clear() { lists.clear(); EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } } }

    private fun list() = lists.titles()

    private fun stays(request: String, named: String) {
        assertTrue(assistant.say("Setz Milch auf die Einkaufsliste").ok)
        val done = assistant.say(request)
        assertTrue("$request: ${done.text}", done.ok)
        val undone = assistant.say("Rückgängig")
        assertFalse("$request: ${undone.text}", undone.ok)
        assertTrue("$request: ${undone.text}", "nicht zurücknehmen" in undone.text && named in undone.text)
        assertEquals(request, listOf("Milch"), list())
    }

    @Test fun whatIrisRemembered() = stays("Merk dir, dass ich gerne Tee trinke", "gemerkt")

    @Test fun aMediaCommand() = stays("Nächstes Lied", "am Handy")

    @Test fun anOpenedMap() = stays("Navigiere nach Musterstadt", "am Handy")

    @Test fun aCall() {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, FakeContacts(Triple("Anna Muster", "0151 5551234", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)))
        stays("Rufe Anna Muster an", "Anruf")
    }

    @Test fun aSearchInTheBrowser() = stays("Suche im Internet nach Kuchenrezepten", "Websuche")

    @Test fun aFavorite() {
        assertTrue(FavoritesService(context).save(UserAction("a", "Kantine", listOf("mein speiseplan"), UserActionType.OPEN_URL, "https://example.org/a", confirm = false)))
        stays("mein speiseplan", "am Handy")
    }

    /** The app may act before anything has loaded the core, which may know older requests from before a restart. */
    @Test fun whatIsDoneBeforeTheCoreIsLoaded() {
        CoreBridge.reset()
        runBlocking { CoreBridge.actedElsewhere(context, "favorite.run", "name" to "Kantine") }
        val undone = CoreBridge.ask(context, "Rückgängig", "de")!!
        assertTrue(undone.text, "nicht zurücknehmen" in undone.text)
    }

    /** By a capability, as the model has it done. */
    @Test fun theTorch() {
        context.flashlight()
        stays("Mach die Taschenlampe an", "am Handy")
    }

    /** Ends with the turn like a question, but opens an app. */
    @Test fun theAppThatRecognisesSongs() {
        context.install("Audile", "example.audile")
        stays("Erkenne das Lied", "am Handy")
    }

    @Test fun aQuestionDoesNotComeBetween() {
        assistant.say("Setz Milch auf die Einkaufsliste")
        assistant.say("Was ist 3 mal 4")
        assistant.say("Wie voll ist der Akku?")
        assertTrue(assistant.say("Rückgängig").ok)
        assertEquals(emptyList<String>(), list())
    }
}
