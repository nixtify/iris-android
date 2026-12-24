package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.voice.SpeechInput
import com.anisync.android.MainActivity
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.ChatCardView
import com.anisync.android.presentation.home.ConversationItem
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.home.WhatHelps
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** The conversation when the online AI does not answer: the line above the phone's answer, and what helps under a failure. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h700dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestNotice {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val model by lazy { FakeModel(context) }
    private lateinit var chat: HomeViewModel

    @Before fun setUp() {
        val store = LocalStore(context)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        model.connect(Mode.ONLY_AI)
    }
    @After fun tearDown() { model.disconnect(); Locale.setDefault(Locale.GERMAN) }

    private fun open(dark: Boolean = false, motion: Boolean = false, amoled: Boolean = false) {
        chat = HomeViewModel(SpeechInput(context), Assistant(context), VoiceOutput(context), context, AppSettings(context))
        compose.setContent {
            val settings = remember { AppSettings(context).apply { setBouncyAnimations(motion) } }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                app.iris.ui.motion.ProvideMotionLevel {
                    AppTheme(darkTheme = dark, dynamicColor = false, amoled = amoled) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { items(chat.lines, key = { it.id }) { line -> ConversationItem(line, help = { WhatHelps(it, chat) }) { ChatCardView(it, chat) } } }
                        }
                    }
                }
            }
        }
    }

    private fun answered(): Boolean = chat.lines.lastOrNull()?.let { it.speaker == Speaker.IRIS && !it.working } == true
    private fun send(text: String) { chat.send(text); settle() }
    private fun settle() {
        val end = System.currentTimeMillis() + 20_000
        while (!answered() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(5) }
        assertTrue(chat.lines.map { it.text }.toString(), answered())
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(3000); compose.waitForIdle()
    }

    private fun picture(name: String) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun offlineTheNoticeStandsAboveThePhonesAnswer() {
        Locale.setDefault(Locale.GERMAN); open(); model.online(false)
        send("Setz Brot auf die Einkaufsliste")
        assertEquals(listOf(false, true, false), chat.lines.map { it.notice })
        assertEquals("Kein Internet. Diese Antwort kommt vom Handy.", chat.lines[1].text)
        picture("notice-offline-de")
    }

    @Test @Config(qualifiers = "en-rUS-w320dp-h700dp-xhdpi", fontScale = 1.6f)
    fun theNoticeInEnglishOnASmallScreenInTheDark() {
        Locale.setDefault(Locale.ENGLISH); open(dark = true); model.isUnreachable()
        send("Add bread to the shopping list")
        assertEquals("Your AI server cannot be reached right now. This answer comes from the phone.", chat.lines[1].text)
        picture("notice-unreachable-en-small-dark")
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi", fontScale = 1.6f)
    fun theNoticeOnASmallScreenOnPureBlack() {
        Locale.setDefault(Locale.GERMAN); open(dark = true, amoled = true); model.online(false)
        send("Setz Brot auf die Einkaufsliste")
        picture("notice-offline-de-small-amoled")
    }

    /** The failure leads to the setting; after that the same words go out again without being typed or shown twice. */
    @Test fun aRejectedKeyLeadsToTheSettingAndTheWordsCanBeSentAgain() {
        Locale.setDefault(Locale.GERMAN); open(); model.fails(401)
        send("Was ist die Hauptstadt von Frankreich?")
        picture("failure-key-de")
        compose.onNodeWithText("KI-Einstellungen").assertIsDisplayed().performClick()
        assertEquals(HomeViewModel.AppLink(null, aiSettings = true), chat.appLink)
        assertTrue("the assistant window opens them in the app", MainActivity.open(context, null, aiSettings = true).getBooleanExtra("iris.ai-settings", false))
        model.says("Paris."); chat.draft = "Und von Spanien?"
        compose.onNodeWithText("Erneut senden").performClick()
        settle()
        assertEquals("what is being typed stays", "Und von Spanien?", chat.draft)
        assertEquals(listOf("Was ist die Hauptstadt von Frankreich?", "Paris."), chat.lines.map { it.text })
        compose.onNodeWithText("Erneut senden").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h800dp-xhdpi", fontScale = 1.6f)
    fun theFailureOnASmallScreenInTheDark() {
        Locale.setDefault(Locale.GERMAN); open(dark = true); model.fails(401)
        send("Was ist die Hauptstadt von Frankreich?")
        picture("failure-key-de-small-dark")
    }

    /** The offline case frame by frame, for a film of it: iris.only=film writes the frames. */
    @Test fun offlineAsAFilm() {
        if (System.getProperty("iris.only") != "film") return
        Locale.setDefault(Locale.GERMAN); compose.mainClock.autoAdvance = false
        open(motion = true); model.online(false)
        var frame = 0
        fun roll(frames: Int) = repeat(frames) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); compose.mainClock.advanceTimeBy(50); Thread.sleep(4)
            picture("film/offline-%04d".format(frame++))
        }
        roll(8)
        chat.send("Setz Brot auf die Einkaufsliste"); roll(90)
        chat.send("Was steht auf der Einkaufsliste?"); roll(90)
    }
}
