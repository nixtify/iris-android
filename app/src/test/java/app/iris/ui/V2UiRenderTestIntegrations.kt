package app.iris.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.AtomicFile
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.iris.integrations.FakeMcp
import app.iris.integrations.FakeMcp.Action
import app.iris.integrations.Integrations
import app.iris.integrations.KnownApp
import app.iris.integrations.McpLink
import app.iris.integrations.TokenState
import app.iris.integrations.Use
import app.iris.ui.integrations.AppGuideScreen
import app.iris.ui.integrations.IntegrationScreen
import app.iris.ui.integrations.IntegrationsAction
import app.iris.ui.integrations.IntegrationsScreen
import app.iris.ui.integrations.IntegrationsViewModel
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.util.LocalAppSettings
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import org.stypox.dicio.iris.provider.SecretStore

/** Setting up a server and deciding what Iris may do there, with the core's client played by [FakeMcp]. All servers are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h1000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestIntegrations {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val file by lazy { File(context.filesDir, "integrations-ui-test.json") }
    private var key: SecretKey = SecretKeySpec(ByteArray(32), "AES")
    private val book by lazy { Integrations(AtomicFile(file), SecretStore { key }, System::currentTimeMillis) }
    private val core = FakeMcp()
    private val model by lazy { IntegrationsViewModel(McpLink(book, core)) }
    private var page by mutableStateOf<String?>(null)
    private val url = "http://127.0.0.1:8700/mcp"

    private val actions = arrayOf(
        Action("find_recipe", "Rezept suchen", "Sucht in den gespeicherten Rezepten nach Zutaten, Dauer oder Namen und gibt höchstens zwanzig Treffer zurück.", readOnly = true),
        Action("list_books", "Kochbücher zeigen", "Alle Kochbücher mit der Zahl ihrer Rezepte.", readOnly = true),
        Action("add_recipe", "Rezept anlegen", "Legt ein neues Rezept an.", readOnly = false),
        Action("start_timer", "Küchenuhr starten", "Startet die Küchenuhr der App.", readOnly = false),
        Action("delete_recipe", "Rezept löschen", "Löscht ein Rezept endgültig.", readOnly = false, destructive = true),
        Action("sync", null, "", null, null),
    )

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); file.delete() }

    private fun open(dark: Boolean = false, at: String? = null) {
        page = at
        compose.setContent {
            val settings = remember { AppSettings(context).apply { setBouncyAnimations(false) } }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                app.iris.ui.motion.ProvideMotionLevel {
                    com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) {
                        Surface(color = MaterialTheme.colorScheme.background) {
                            when (val id = page) { null -> IntegrationsScreen({}, { page = it }, { page = GUIDE }, model); GUIDE -> AppGuideScreen(KnownApp.METROLIST, { page = null }, { page = it }, model); else -> IntegrationScreen(id, { page = null }, model) }
                        }
                    }
                }
            }
        }
        until { model.state.value.servers != null }
    }

    private fun until(there: () -> Boolean) { compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); there() }; settle() }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle() }
    private fun words(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun tap(text: String) { compose.onNode(hasText(text) and hasClickAction()).performClick(); settle() }
    private fun switch(name: String) = compose.onNode(hasContentDescription(name) and isToggleable())
    private fun type(label: Int, text: String) { compose.onNode(hasText(words(label)) and hasSetTextAction()).performTextInput(text); settle() }
    private fun shown(text: String) = compose.onNodeWithText(text, substring = true).assertExists()
    private fun use(name: String) = book.get("rezepte")!!.tools.first { it.name == name }.use

    private fun picture(name: String) {
        settle()
        val picture = compose.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
        ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.draw(Canvas(picture))
        val file = File(System.getProperty("iris.screenshotDir")!!, "$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A server on this phone with actions, one whose token came along without its key, and one that is closed. */
    private fun three() {
        book.add("Rezepte", url, "example-token"); core.answer = FakeMcp.found("rezepte", *actions); McpLink(book, core).check("rezepte")
        book.use("rezepte", Use.FREE, setOf("list_books")); book.use("rezepte", Use.OFF, setOf("sync")); book.used("rezepte")
        book.add("Bücherei", "https://mcp.example.org/mcp", "example-token"); McpLink(book, core).check("bucherei"); book.switch("bucherei", false)
        book.add("Werkstatt", "http://127.0.0.1:9000/mcp", "example-token"); core.answer = FakeMcp.fault("unreachable"); McpLink(book, core).check("werkstatt")
    }

    @Test fun theList() { three(); open(); picture("integrations-light") }
    @Test fun theListInTheDark() { three(); open(dark = true); picture("integrations-dark") }
    @Test fun nothingYet() { open(); picture("integrations-empty") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h1800dp-xhdpi", fontScale = 1.6f) fun theListOnASmallScreen() { three(); open(dark = true); picture("integrations-small-dark") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h2100dp-xhdpi") fun oneServer() { three(); open(at = "rezepte"); picture("integration-light") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h2100dp-xhdpi") fun oneServerInTheDark() { three(); open(dark = true, at = "rezepte"); picture("integration-dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h3000dp-xhdpi", fontScale = 1.6f) fun oneServerOnASmallScreen() { three(); open(at = "rezepte"); picture("integration-small") }
    @Test fun aClosedServer() { three(); open(at = "werkstatt"); shown(words(R.string.integrations_help_unreachable)); picture("integration-closed") }

    @Test fun fromTheFormToTheActions() {
        core.answer = FakeMcp.found("rezepte", *actions); open()
        tap(words(R.string.integrations_add))
        type(R.string.integrations_name, "Rezepte"); type(R.string.integrations_address, "http://192.168.0.2/mcp"); type(R.string.integrations_token, "example-token")
        tap(words(R.string.integrations_connect)); until { model.state.value.kept != null }
        shown(words(R.string.integrations_bad_http)); picture("integrations-add-wrong")
        assertTrue("nothing is kept of it", book.load().isEmpty())
        compose.onNode(hasText("http://192.168.0.2/mcp") and hasSetTextAction()).performTextReplacement(url)
        tap(words(R.string.integrations_connect)); until { page == "rezepte" && model.state.value.checking.isEmpty() && book.get("rezepte")?.checkedAt != null }
        shown(words(R.string.integrations_works))
        assertEquals("example-token", book.at(url)!!.second)
        assertEquals("the typed token does not stay", "", model.token)
    }

    @Test fun eachActionIsDecidedByItself() {
        three(); open(at = "rezepte")
        switch("Rezept anlegen").performScrollTo().assertIsOn().performClick(); until { use("add_recipe") == Use.OFF }
        switch("Rezept anlegen").assertIsOff()
        assertNull("the core no longer hears of it", core.offer("rezepte")!!["add_recipe"])
        compose.onNodeWithText("Küchenuhr starten").performScrollTo(); tap("Küchenuhr starten")
        shown("Startet die Küchenuhr der App."); picture("integration-action")
        compose.onNode(hasText(words(R.string.integrations_use_free)) and hasText(words(R.string.integrations_free_desc))).performClick(); until { use("start_timer") == Use.FREE }
        assertEquals("free", core.offer("rezepte")!!["start_timer"])
        compose.onNodeWithText("Rezept löschen").performScrollTo(); tap("Rezept löschen")
        compose.onNode(hasText(words(R.string.integrations_use_free)) and hasText(words(R.string.integrations_free_never))).assertIsNotEnabled()
    }

    @Test fun readingIsAllowedForTheWholeGroupAndOnlyForWhatIsOn() {
        three(); book.use("rezepte", Use.OFF, setOf("list_books")); open(at = "rezepte")
        compose.onNodeWithText(words(R.string.integrations_read_free)).performScrollTo(); tap(words(R.string.integrations_read_free))
        until { use("find_recipe") == Use.FREE }
        assertEquals(listOf(Use.OFF, Use.ASK, Use.ASK), listOf("list_books", "add_recipe", "delete_recipe").map(::use))
    }

    @Test fun whatFindsNoRoomIsSaid() {
        three(); core.noRoom = listOf("rezepte" to "add_recipe", "rezepte" to "start_timer"); McpLink(book, core).offer()
        open(at = "rezepte"); model.onAction(IntegrationsAction.Switch("rezepte", true)); until { model.state.value.noRoom.isNotEmpty() }
        shown(context.resources.getQuantityString(R.plurals.integrations_no_room, 2, 2)); picture("integration-no-room")
    }

    @Test fun anotherServerDoesNotGetTheTokenAndTheFormSaysSo() {
        three(); open(at = "rezepte")
        compose.onNodeWithText(words(R.string.integrations_edit)).performScrollTo(); tap(words(R.string.integrations_edit))
        shown(words(R.string.integrations_token_stays))
        compose.onNode(hasText(url) and hasSetTextAction()).performTextReplacement("https://other.example.org/mcp")
        shown(words(R.string.integrations_token_goes)); shown(words(R.string.integrations_goes_to, "other.example.org")); picture("integration-edit")
        tap(words(R.string.integrations_save)); until { book.get("rezepte")!!.url == "https://other.example.org/mcp" }
        assertEquals(TokenState.NONE, model.state.value.server("rezepte")!!.token)
    }

    @Test fun aNewTokenIsCheckedAtOnceAndTheAnswerToTheOldOneDoesNotCount() {
        open(); val slow = CountDownLatch(1); core.hold = slow
        model.token = "wrong-token"; model.onAction(IntegrationsAction.Add("Rezepte", url)); until { core.checked.size == 1 }
        core.hold = null; core.answer = FakeMcp.found("rezepte", *actions)
        model.token = "example-token"; model.onAction(IntegrationsAction.Edit("rezepte", "Rezepte", url)); until { model.state.value.checking.isEmpty() && core.checked.size == 2 }
        core.answer = FakeMcp.fault("unauthorized"); slow.countDown(); Thread.sleep(200); settle()
        book.get("rezepte")!!.run { assertNull(fault); assertEquals(actions.size, tools.size) }
        assertTrue(model.state.value.checking.isEmpty())
    }

    @Test fun aTokenThatCannotBeOpenedIsAskedForAgain() {
        three(); key = SecretKeySpec(ByteArray(32) { 1 }, "AES")
        val moved = IntegrationsViewModel(McpLink(Integrations(AtomicFile(file), SecretStore { key }, System::currentTimeMillis), core))
        compose.setContent { CompositionLocalProvider(LocalAppSettings provides remember { AppSettings(context) }) { com.anisync.android.ui.theme.AppTheme(darkTheme = false, dynamicColor = false) { IntegrationScreen("rezepte", {}, moved) } } }
        until { moved.state.value.servers != null }
        shown(words(R.string.integrations_token_lost)); tap(words(R.string.integrations_token_enter))
        compose.onNode(hasText(words(R.string.integrations_token)) and hasSetTextAction()).assertExists()
    }

    private val songs = arrayOf(
        Action("search_songs", "Songs suchen", "Sucht Songs.", readOnly = true), Action("play", "Abspielen", "Ersetzt die Warteschlange.", readOnly = false),
        Action("delete_playlist", "Playlist löschen", "Löscht eine Playlist endgültig.", readOnly = false, destructive = true), Action("change_settings", "Einstellungen ändern", "Ändert Einstellungen.", readOnly = false),
    )
    private fun installed() {
        val packages = org.robolectric.Shadows.shadowOf(context.packageManager); val start = ComponentName("com.metrolist.music", "Main")
        packages.addActivityIfNotPresent(start); packages.addIntentFilterForActivity(start, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }

    @Test @Config(qualifiers = "de-rDE-w393dp-h1200dp-xhdpi") fun theGuide() { installed(); open(at = GUIDE); picture("metrolist-light") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h1200dp-xhdpi") fun theGuideInTheDark() { installed(); open(dark = true, at = GUIDE); picture("metrolist-dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h2300dp-xhdpi", fontScale = 1.6f) fun theGuideOnASmallScreenWithoutTheApp() {
        open(at = GUIDE); shown(words(R.string.integrations_guide_missing, "Metrolist"))
        compose.onNode(hasText(words(R.string.integrations_guide_open, "Metrolist")) and hasClickAction()).assertIsNotEnabled(); picture("metrolist-small")
    }

    @Test @Config(qualifiers = "de-rDE-w393dp-h1200dp-xhdpi") fun fromTheListThroughTheGuideToTheActions() {
        installed(); open(); tap("Metrolist")
        tap(words(R.string.integrations_guide_open, "Metrolist"))
        assertEquals("com.metrolist.music", org.robolectric.Shadows.shadowOf(context).nextStartedActivity.component!!.packageName)
        compose.onNode(hasText(words(R.string.integrations_connect)) and hasClickAction()).assertIsNotEnabled()
        core.answer = FakeMcp.fault("unreachable"); type(R.string.integrations_token, "example-token")
        tap(words(R.string.integrations_connect)); until { book.get("metrolist")?.fault != null && model.state.value.checking.isEmpty() }
        shown(words(R.string.integrations_guide_closed, "Metrolist")); picture("metrolist-closed"); assertEquals(GUIDE, page)
        // the other app is open now and uses another port; the token is still there
        core.answer = FakeMcp.found("metrolist", *songs)
        compose.onNode(hasText("8765") and hasSetTextAction()).performTextReplacement("8766")
        tap(words(R.string.integrations_connect)); until { page == "metrolist" }
        assertEquals("example-token", book.at("http://127.0.0.1:8766/mcp")?.second)
        assertEquals(listOf(Use.ASK, Use.ASK, Use.OFF, Use.OFF), book.get("metrolist")!!.tools.map { it.use })
        shown(words(R.string.integrations_known_first, "Metrolist"))
        page = null; settle(); compose.onNodeWithText(words(R.string.integrations_metrolist_desc)).assertDoesNotExist()
    }

    @Test fun theGuideTakesOverWhatWasAddedByHand() {
        val there = "http://127.0.0.1:8765/mcp"
        book.add("Musik", there, "wrong-token"); core.answer = FakeMcp.fault("unauthorized"); McpLink(book, core).check("musik")
        core.answer = FakeMcp.found("musik", *songs); open(); tap("Metrolist")
        type(R.string.integrations_token, "example-token"); tap(words(R.string.integrations_connect)); until { page == "musik" }
        assertEquals("example-token", book.at(there)?.second)
        book.load().single().integration.run {
            assertEquals(listOf("Musik", "metrolist", listOf("music")), listOf(name, app, with))
            assertEquals(listOf(Use.ASK, Use.ASK, Use.OFF, Use.OFF), tools.map { it.use })
        }
    }

    @Test fun removingAsksFirst() {
        three(); open(at = "rezepte")
        compose.onNode(hasText(words(R.string.integrations_remove_desc))).performScrollTo().performClick(); settle()
        shown(words(R.string.integrations_remove_text)); picture("integration-remove")
        tap(words(android.R.string.cancel)); assertEquals(3, book.load().size)
        compose.onNode(hasText(words(R.string.integrations_remove_desc))).performScrollTo().performClick(); settle()
        compose.onNode(hasText(words(R.string.integrations_remove_confirm)) and !hasText(words(R.string.integrations_remove_desc)) and hasClickAction()).performClick()
        until { page == null }
        assertNull(book.at(url))
    }
}

private const val GUIDE = "the guide"
