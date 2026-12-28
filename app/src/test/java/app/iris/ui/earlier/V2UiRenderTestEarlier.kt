package app.iris.ui.earlier

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.ChatCard
import app.iris.assistant.WeatherKind
import app.iris.history.EarlierChat
import app.iris.history.InventedHistory
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.SequenceStep
import app.iris.local.TimerSequence
import app.iris.skills.Glance
import app.iris.ui.TodayStage
import app.iris.ui.motion.MotionLevel
import app.iris.ui.preview.PanelStage
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.cards.AppsCard
import com.anisync.android.presentation.home.cards.ContactsCard
import com.anisync.android.presentation.home.cards.GlanceCard
import com.anisync.android.presentation.home.cards.LocalCardsLive
import com.anisync.android.presentation.home.cards.LocalItemsCard
import com.anisync.android.presentation.home.cards.MediaListCard
import com.anisync.android.presentation.home.cards.NotificationAccessCard
import com.anisync.android.presentation.home.cards.TasksCard
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The empty start and the way back to earlier talks, as pictures to look at (docs/DESIGN.md, section 10). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestEarlier {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>())) }
    private lateinit var earlier: EarlierChat

    private fun show(history: InventedHistory = InventedHistory.ofThree()) {
        earlier = EarlierChat(history, MainScope()).also { it.look() }
        stage.earlier = earlier
        stage.start = 1L
        stage.today = TodayStage.day()
        stage.show()
    }
    private fun capture(name: String) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "earlier-$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** The finger is down for all but the last. */
    private fun allTheWay(name: String) {
        capture("$name-1-start")
        stage.grab(up = false); stage.move(75f); compose.waitForIdle(); capture("$name-2-pulling")
        stage.move(45f); compose.waitForIdle(); compose.mainClock.advanceTimeBy(500); capture("$name-3-full")
        stage.release(); capture("$name-4-there")
    }

    @Test fun light() { show(); allTheWay("light") }
    @Test fun dark() { stage.dark = true; show(); allTheWay("dark") }
    @Test fun reduced() { stage.level = MotionLevel.REDUCED; show(); allTheWay("reduced") }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun narrowWithLargeText() { stage.fontScale = 1.6f; show(); allTheWay("large"); stage.change { dark = true }; capture("large-5-dark") }

    @Test fun loadingFailedAndTheEnd() {
        val history = InventedHistory.ofThree()
        show(history)
        val gate = CompletableDeferred<Unit>().also { history.gate = it }
        history.fails = 1
        stage.change { earlier!!.load() }; capture("state-loading")
        history.gate = null; gate.complete(Unit); stage.settle(); capture("state-failed")
        repeat(3) { stage.change { earlier!!.load() } }
        capture("state-three-talks")
        compose.onNodeWithTag("list").performScrollToIndex(earlier.lines.size); stage.settle(); capture("state-all")
    }

    @Test fun aNewTalkBelowTheOldOne() {
        show()
        stage.change { ask("Guten Morgen"); answer("Guten Morgen! Um 10:45 hast du Biologie.") }
        val now = app.iris.history.PastTalk("d", java.time.LocalDate.now().atTime(8, 15).atZone(java.time.ZoneId.systemDefault()).toInstant())
        compose.runOnUiThread { earlier.said(stage.lines.first(), now, 100, emptyList()); earlier.load() }
        stage.settle(); capture("today-below-yesterday")
        stage.change { dark = true }; capture("today-below-yesterday-dark")
    }

    /** Every card with something to tap, once as it stands in the talk of now and once in an earlier one. */
    @Test fun theCardsOfAnEarlierTalkHaveNothingToTap() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val timer = LocalEntry(kind = EntryKind.TIMER, title = "Nudeln", dueAt = System.currentTimeMillis() + 300_000, durationMs = 300_000)
        val steps = TimerSequence(listOf(SequenceStep("Nudeln kochen", 300_000), SequenceStep("Soße köcheln", 480_000)))
        val sequence = timer.copy(id = "sequence", title = "Abendessen", sequence = steps)
        LocalStore(context).put(timer); LocalStore(context).put(sequence)
        val cards = listOf<Pair<String, @Composable () -> Unit>>(
            "tasks" to { TasksCard(ChatCard.Tasks("Aufgaben", listOf(ChatCard.Tasks.Item(1, "Referat vorbereiten", "Schule", "Freitag")))) },
            "apps" to { AppsCard(ChatCard.Apps(listOf(ChatCard.Apps.Item("Musterapp", "öffne Muster", null, "https://example.org"))), {}) },
            "contacts" to { ContactsCard(ChatCard.Contacts(listOf(ChatCard.Contacts.Entry("Alex Beispiel", "030 5550100", "Mobil", null))), {}) },
            "shows" to { MediaListCard(ChatCard.MediaList("Heute", listOf(ChatCard.MediaList.Item("Beispielserie", "Folge 3", null, "https://example.org")))) },
            "timer" to { LocalItemsCard(ChatCard.LocalItems("Timer", listOf(ChatCard.LocalItems.Item(timer.id, "Nudeln", "", timer.dueAt)), kind = "TIMER")) {} },
            "sequence" to { LocalItemsCard(ChatCard.LocalItems("Timer", listOf(ChatCard.LocalItems.Item(sequence.id, "Abendessen", "", sequence.dueAt)), kind = "TIMER")) {} },
            "day" to { GlanceCard(Glance("Donnerstag, 24. Dezember", ChatCard.Weather("Musterstadt", "Heute", WeatherKind.CLOUD, "Bewölkt", "7°", "4° bis 9°", 20), TodayStage.Events, "06:30 Uhr"), onWeek = {}) },
            "access" to { NotificationAccessCard() },
        )
        var shown by mutableStateOf(0)
        var live by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides AppSettings(context), LocalCardsLive provides live) {
                AppTheme(darkTheme = false, dynamicColor = false) { Box(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp)) { cards[shown].second() } }
            }
        }
        val taps = SemanticsMatcher("can be tapped") { SemanticsActions.OnClick in it.config }
        cards.forEachIndexed { i, (name, _) ->
            for (now in listOf(true, false)) {
                compose.runOnUiThread { shown = i; live = now }; stage.settle()
                val found = compose.onAllNodes(taps).fetchSemanticsNodes().size
                if (now) assertTrue("$name of now", found > 0) else assertEquals("$name of then", 0, found)
                capture("card-$name-${if (now) "now" else "then"}")
            }
        }
        LocalStore(context).delete(timer.id); LocalStore(context).delete(sequence.id)
    }

    @Test fun anOpenQuestionInOneRow() {
        show()
        stage.change { question = PanelStage.states.getValue("waiting"); asStrip = true }
        capture("question-light")
        stage.change { dark = true }; capture("question-dark")
    }
}
