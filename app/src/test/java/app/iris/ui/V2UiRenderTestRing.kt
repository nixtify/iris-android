package app.iris.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.ChatCard
import app.iris.local.EntryKind
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.closeChannel
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.muteChannel
import app.iris.local.Phone.openChannel
import app.iris.local.Phone.restrictBattery
import app.iris.local.RingFinding
import app.iris.local.RingOutcome
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.LocalLibraryScreen
import com.anisync.android.presentation.home.cards.NotificationAccessCard
import com.anisync.android.presentation.home.cards.RingCard
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The cards about missing permissions as a person sees them, and where their button leads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestRing {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val timer = RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET)
    private val reminder = RingFinding(EntryKind.REMINDER, RingOutcome.SILENT)
    private val late = RingFinding(EntryKind.TIMER, RingOutcome.LATE)

    @Before fun setUp() { allowNotifications(context); exactAlarms(true) }

    @Composable private fun Page(dark: Boolean = false, fontScale: Float = 1f, content: @Composable () -> Unit) {
        val settings = remember { AppSettings(context) }
        CompositionLocalProvider(LocalAppSettings provides settings, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            AppTheme(darkTheme = dark, dynamicColor = false) {
                Surface(color = MaterialTheme.colorScheme.background) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() } }
            }
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun opened(): Intent? = generateSequence { shadowOf(context).nextStartedActivity }.lastOrNull()

    @Test fun lightCards() {
        allowNotifications(context, false)
        compose.setContent { Page { RingCard(ChatCard.Ring(setOf(reminder))); RingCard(ChatCard.Ring(setOf(timer, reminder))); NotificationAccessCard() } }
        compose.onNodeWithText("Die Erinnerung ist gespeichert, klingelt aber nicht. Iris darf keine Benachrichtigungen zeigen.").assertExists()
        capture("ring-light")
        compose.onNodeWithText("Einstellung öffnen").performClick()
        compose.runOnIdle { assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, opened()?.action) }
    }

    @Test fun darkCards() {
        compose.setContent { Page(dark = true) { RingCard(ChatCard.Ring(setOf(timer))); RingCard(ChatCard.Ring(setOf(timer.copy(refused = true)))) } }
        compose.onNodeWithText("Timer klingeln jetzt. Bitte stell den Timer noch einmal.").assertExists()
        capture("ring-dark")
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h1100dp-xhdpi")
    fun largeTextOnASmallPhone() {
        allowNotifications(context, false)
        compose.setContent { Page(fontScale = 1.6f) { RingCard(ChatCard.Ring(setOf(timer, reminder))); NotificationAccessCard() } }
        compose.onNodeWithText("Erlauben").assertExists()
        capture("ring-small-large-text")
    }

    /** Heard but perhaps late: no card says "on time", also when notifications were what was missing first. */
    @Test fun aRestrictedBatteryIsNeverCalledOnTime() {
        restrictBattery(context)
        compose.setContent { Page(dark = true) { RingCard(ChatCard.Ring(setOf(late))); RingCard(ChatCard.Ring(setOf(reminder))); RingCard(ChatCard.Ring(setOf(timer, reminder))) } }
        compose.onAllNodesWithText("Klingelt vielleicht zu spät").assertCountEquals(3)
        compose.onAllNodesWithText("klingelt aber nicht", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("Der Timer wurde nicht gestellt. Timer und Erinnerungen können zu spät kommen.", substring = true).assertCountEquals(1)
        capture("ring-battery")
        compose.onAllNodesWithText("Einstellung öffnen")[0].performClick()
        compose.runOnIdle { assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened()?.action) }
    }

    private fun mutedCards(dark: Boolean) {
        muteChannel(context, "iris-timer-alarm"); openChannel(context, "iris-reminders")
        compose.setContent { Page(dark = dark) {
            RingCard(ChatCard.Ring(setOf(timer.copy(outcome = RingOutcome.SOUNDLESS))))
            RingCard(ChatCard.Ring(setOf(reminder, timer)))
        } }
        compose.onNodeWithText("Der Timer läuft, klingelt aber ohne Ton. Diese Art von Benachrichtigung ist für Iris stumm gestellt.").assertExists()
        // what kept the timer from being set is gone. Muted never does, so the card says that it can be set; the reminder is heard
        compose.onNodeWithText("Du kannst den Timer jetzt stellen, er klingelt aber ohne Ton. Diese Art von Benachrichtigung ist für Iris stumm gestellt.").assertExists()
        compose.onAllNodesWithText("Kein Ton").assertCountEquals(2)
        capture(if (dark) "ring-muted-dark" else "ring-muted-light")
        compose.onAllNodesWithText("Einstellung öffnen")[0].performClick()
        compose.runOnIdle { opened().let { assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS to "iris-timer-alarm", it?.action to it?.getStringExtra(Settings.EXTRA_CHANNEL_ID)) } }
    }

    /** Only reminders are muted: the timer that was not set would be heard now. */
    @Test fun aMutedReminderIsNoReasonForTheTimer() {
        openChannel(context, "iris-timer-alarm"); muteChannel(context, "iris-reminders")
        compose.setContent { Page { RingCard(ChatCard.Ring(setOf(reminder, timer))) } }
        compose.onNodeWithText("Timer klingeln jetzt. Bitte stell den Timer noch einmal. Die Erinnerung ist gespeichert, kommt aber ohne Ton. Diese Art von Benachrichtigung ist für Iris stumm gestellt.").assertExists()
    }

    @Test fun aMutedChannelLight() = mutedCards(dark = false)
    @Test fun aMutedChannelDark() = mutedCards(dark = true)

    @Test @Config(qualifiers = "de-rDE-w320dp-h1100dp-xhdpi")
    fun aMutedChannelWithLargeTextOnASmallPhone() {
        for (id in listOf("iris-timer-alarm", "iris-reminders")) muteChannel(context, id)
        compose.setContent { Page(fontScale = 1.6f) { RingCard(ChatCard.Ring(setOf(timer, reminder).map { it.copy(outcome = RingOutcome.SOUNDLESS) }.toSet())) } }
        capture("ring-muted-small-large-text")
    }

    @Test fun oneClosedChannelIsOpenedDirectly() {
        closeChannel(context, "iris-timer-alarm")
        compose.setContent { Page { RingCard(ChatCard.Ring(setOf(timer))) } }
        compose.onNodeWithText("Einstellung öffnen").performClick()
        compose.runOnIdle {
            val page = opened()
            assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS to "iris-timer-alarm", page?.action to page?.getStringExtra(Settings.EXTRA_CHANNEL_ID))
        }
    }

    /** With everything allowed the library asks for nothing; a restricted battery is named there too. */
    @Test fun theLibraryOnlyNamesWhatIsInTheWay() {
        compose.setContent { Page { LocalLibraryScreen(EntryKind.REMINDER, {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("Akkuverbrauch eingeschränkt").assertDoesNotExist()
        compose.onNodeWithTag("library-window").assertExists()
    }

    @Test fun theLibraryNamesARestrictedBattery() {
        restrictBattery(context)
        compose.setContent { Page { LocalLibraryScreen(EntryKind.REMINDER, {}) } }
        compose.waitUntil(20_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Akkuverbrauch eingeschränkt")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("wenn du Iris öffnest, nach einem Neustart auf jeden Fall.", substring = true).assertExists()
        capture("library-battery")
    }
}
