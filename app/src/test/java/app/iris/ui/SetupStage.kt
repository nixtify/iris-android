package app.iris.ui

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import app.iris.agent.AiConsent
import app.iris.agent.DefaultModel
import app.iris.agent.KeyCheck
import app.iris.agent.TestKeystore
import app.iris.assistant.VoiceOutput
import app.iris.local.Phone
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import app.iris.voice.SpeechInput
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.onboarding.OnboardingScreen
import com.anisync.android.presentation.onboarding.OnboardingTarget
import com.anisync.android.presentation.onboarding.OnboardingViewModel
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.Collections
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.robolectric.Shadows.shadowOf
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.OpenRouterClient
import org.stypox.dicio.iris.provider.VeniceClient
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VenicePrivacy

/**
 * Setup on a phone Iris was just installed on: the real page with its real view models and the real storage. The user, Android's permission
 * questions and the provider are played; every attempt to reach the network is kept in [online] and gets no further.
 */
internal class SetupStage(private val compose: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {
    val app: Application = ApplicationProvider.getApplicationContext()

    /** Where a request went, oldest first, and the headers it carried. */
    val online: MutableList<String> = Collections.synchronizedList(mutableListOf())
    val headers: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** What the provider answers when it is asked about the key; null: there is no internet. */
    @Volatile var answer: Pair<Int, String>? = 200 to """{"data":{"accessPermitted":true}}"""
    var catalog = listOf(VeniceModel(VeniceClient.DEFAULT_MODEL, "Beispielmodell", VenicePrivacy.PRIVATE))

    /** What the user answers when Android asks for a permission. */
    var grants = true
    /** After a refusal Android does not ask again. */
    var forGood = false
    val asked = mutableListOf<String>()

    var dark = false
    var motion = MotionLevel.CALM
    lateinit var settings: AppSettings; private set
    lateinit var model: OnboardingViewModel; private set
    lateinit var ai: AiProviderViewModel; private set
    val opened = mutableListOf<OnboardingTarget>()
    var finished = 0; private set

    private var start by mutableStateOf(0)
    private var away by mutableStateOf(false)
    private var handle = SavedStateHandle()
    private val restoration = StateRestorationTester(compose)
    private var proxies: ProxySelector? = null

    fun setUp() {
        TestKeystore.install()
        proxies = ProxySelector.getDefault()
        // whatever opens a connection by itself asks here first
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> { online += uri.toString(); throw IllegalStateException("no network in this test: $uri") }
            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        })
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            online += "${chain.request().method} ${chain.request().url}"; headers += chain.request().headers.joinToString { (name, value) -> "$name: $value" } // toString() blacks out the key
            val (code, body) = answer ?: throw IOException("no route")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("").body(body.toResponseBody()).build()
        }).build()
        KeyCheck.clientForTests = client
        CloudBrain.clientForTests = OpenRouterClient(client)
        DefaultModel.catalogForTests = { online += "catalog"; if (answer == null) throw IOException("no route"); catalog }
        forget()
        Phone.allowNotifications(app, false); Phone.exactAlarms(true)
    }

    fun tearDown() {
        ProxySelector.setDefault(proxies)
        KeyCheck.clientForTests = null; CloudBrain.clientForTests = null; DefaultModel.resetForTests()
        forget()
        Phone.exactAlarms(true)
    }

    private fun forget() {
        LumoPreferences.setEnabled(app, false); AiConsent.withdraw(app)
        IrisCloudPreferences.setResearch(app, null, ""); IrisCloudPreferences.setProvider(app, CloudProviderId.OPENROUTER)
        IrisCloudPreferences.forget(app, "provider", "or-key", "or-model", "venice-key", "venice-consent", "venice-model", "venice-default-listed", "custom-url", "custom-model", "custom-key", "ai-mode")
    }

    /** The phone has a recogniser and a voice. */
    fun addSpeech() {
        val packages = shadowOf(app.packageManager)
        listOf("Recognizer" to RecognitionService.SERVICE_INTERFACE, "Voice" to TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE).forEach { (name, action) ->
            val service = ComponentName("org.example.speech", "org.example.speech.$name")
            packages.addServiceIfNotPresent(service)
            packages.addIntentFilterForService(service, IntentFilter(action))
        }
    }

    fun makeAssistant() = shadowOf(app.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_ASSISTANT)

    fun open() {
        load()
        restoration.setContent {
            key(start) {
                val kept = rememberSaveableStateHolder()
                CompositionLocalProvider(LocalAppSettings provides settings, LocalActivityResultRegistryOwner provides android, LocalMotionLevel provides motion) {
                    AppTheme(darkTheme = dark, dynamicColor = false) {
                        // the way the navigation keeps a page while another one lies over it
                        if (!away) kept.SaveableStateProvider("setup") {
                            OnboardingScreen(onFinished = { finished++ }, onOpen = { opened += it }, viewModel = model, aiViewModel = ai)
                        }
                    }
                }
            }
        }
        settle()
    }

    private fun load() {
        settings = AppSettings(app)
        model = OnboardingViewModel(app, settings, SpeechInput(app), VoiceOutput(app), handle)
        ai = AiProviderViewModel(app)
    }

    /** The app is gone and started anew; [bySystem]: Android ended it in the background and gives the saved state back. */
    fun restart(bySystem: Boolean) {
        val saved = if (bySystem) handle.savedStateProvider().saveState() else null
        handle = if (saved == null) SavedStateHandle() else SavedStateHandle.createHandle(saved, null)
        compose.runOnUiThread { load(); start++ }
        settle()
    }

    fun rotate() { restoration.emulateSavedInstanceStateRestore(); settle() }

    /** Another page of the app over setup, and back. */
    fun leaveAndReturn() { compose.runOnUiThread { away = true }; settle(); compose.runOnUiThread { away = false }; settle() }

    /** Android's settings, or another app, and back. */
    fun switchAppAndReturn() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
    }

    fun text(id: Int, vararg args: Any): String = app.getString(id, *args)
    fun shows(text: String): Boolean = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    fun shows(id: Int, vararg args: Any): Boolean = shows(text(id, *args))
    fun waitFor(id: Int) { compose.waitUntil(10_000) { shadowOf(app.mainLooper).idle(); shows(id) }; settle() }
    /** What happens until everything on screen has come to rest. */
    var quiet: () -> Unit = { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle() }
    fun settle() = quiet()

    /** Taps the text; the last one on screen, because a dialog lies above the page. */
    fun tap(id: Int, vararg args: Any) = tap(text(id, *args))
    fun tap(text: String) {
        val node = compose.onAllNodes(hasText(text) and !hasSetTextAction()).onLast()
        if (compose.onAllNodes(hasText(text) and !hasSetTextAction() and hasAnyAncestor(SCROLLS)).fetchSemanticsNodes().isNotEmpty()) runCatching { node.performScrollTo() }
        node.performClick(); settle()
    }

    fun type(label: Int, text: String) { compose.onNode(hasSetTextAction() and hasText(text(label))).performTextReplacement(text); settle() }

    /** The headline of the page: setup names it to TalkBack. */
    fun page(): String = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle) and hasAnyAncestor(isRoot())).fetchSemanticsNodes()
        .mapNotNull { it.config.getOrNull(SemanticsProperties.PaneTitle) }.last { it in TITLES.map(::text) }

    /** What Android keeps of the activity, its dialogs included, as one text. */
    fun savedState(): String {
        val out = Bundle()
        compose.runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(compose.activity, out) }
        switchAppAndReturn() // saving is what Android does on the way out
        return read(out) + read(handle.savedStateProvider().saveState())
    }

    private fun read(value: Any?): String = when (value) {
        is Bundle -> value.keySet().joinToString("\n") { "$it=" + @Suppress("DEPRECATION") read(value.get(it)) }
        is Map<*, *> -> value.entries.joinToString("\n") { "${it.key}=" + read(it.value) }
        is Iterable<*> -> value.joinToString("\n", transform = ::read)
        is Array<*> -> value.joinToString("\n", transform = ::read)
        is androidx.compose.runtime.State<*> -> read(value.value)
        else -> value.toString()
    }

    /** Everything the app has in its settings files, without [except]. */
    fun stored(vararg except: String): Map<String, Any?> {
        val cloud = IrisCloudPreferences::class.java.getDeclaredField("store").apply { isAccessible = true }.get(IrisCloudPreferences) as SharedPreferences
        val lumo = LumoPreferences::class.java.getDeclaredField("store").apply { isAccessible = true }.get(LumoPreferences) as SharedPreferences
        val files = File(app.dataDir, "shared_prefs").listFiles().orEmpty().map { it.name.removeSuffix(".xml") }
        return (files.map { it to app.getSharedPreferences(it, Application.MODE_PRIVATE) } + ("cloud" to cloud) + ("lumo" to lumo))
            .flatMap { (file, prefs) -> prefs.all.map { "$file/${it.key}" to it.value } }.toMap().filterKeys { it.substringAfter('/') !in except }
    }

    /** What is on screen: the page, and over it a dialog or sheet. */
    fun shot(): Bitmap {
        val screen = compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
        val page = screen.copy(Bitmap.Config.ARGB_8888, true); screen.recycle()
        val over = compose.onAllNodes(hasTestTag("iris-dialog"))
        if (over.fetchSemanticsNodes().isNotEmpty()) over[0].captureToImage().asAndroidBitmap().let { over ->
            Canvas(page).run { drawARGB(110, 0, 0, 0); drawBitmap(over, (width - over.width) / 2f, (height - over.height) / 2f, null) }
            over.recycle()
        }
        return page
    }

    fun picture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir")).apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { file -> shot().run { compress(Bitmap.CompressFormat.PNG, 100, file); recycle() } }
    }

    /** Android's side of a permission question. */
    private val android = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                val permissions = (input as Array<*>).filterIsInstance<String>()
                asked += permissions
                if (grants) permissions.forEach(::allow)
                else permissions.forEach { shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(it, !forGood) }
                @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, permissions.associateWith { grants } as O)
            }
        }
    }

    fun allow(permission: String) {
        if (permission == Manifest.permission.POST_NOTIFICATIONS) Phone.allowNotifications(app) else shadowOf(app).grantPermissions(permission)
    }

    companion object {
        /** Invented; looks like a key and is in no other text. */
        const val KEY = "example-0key0-4711-not-real"
        val TITLES = listOf(R.string.onb_welcome_title, R.string.setup_ai_title, R.string.setup_speech_title, R.string.setup_ring_title, R.string.setup_done_title)
        private val SCROLLS = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)
    }
}
