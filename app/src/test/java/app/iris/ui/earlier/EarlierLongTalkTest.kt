package app.iris.ui.earlier

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import app.iris.history.EarlierChat
import app.iris.history.EarlierChat.State
import app.iris.history.InventedHistory
import app.iris.ui.TodayStage
import com.anisync.android.data.AppSettings
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Five thousand messages: the chat builds only what is on screen, and the last page costs about what the first did. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EarlierLongTalkTest {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>())) }

    private fun ms(what: () -> Unit): Double { val from = System.nanoTime(); what(); compose.waitForIdle(); return (System.nanoTime() - from) / 1e6 }
    private fun List<Double>.middle() = sorted()[size / 2]
    private fun List<Double>.told() = "median %.1f ms, slowest %.1f ms".format(middle(), max())

    @Test fun theLastPageComesAsFastAsTheFirst() {
        val history = InventedHistory().apply { long("a", 5_000) }
        val earlier = EarlierChat(history, MainScope())
        stage.earlier = earlier
        stage.glance = TodayStage.day()
        stage.show()
        val look = ms { earlier.look() }
        assertEquals("the start reads which talk there is and no message", listOf("talk before null"), history.reads)
        stage.change { ask("Guten Morgen") }

        compose.runOnUiThread { earlier.load() }; stage.settle()
        val pages = mutableListOf<Double>()
        while (earlier.state == State.GOES_ON) pages += ms { compose.runOnUiThread { earlier.load() } }
        assertEquals(5_000, earlier.lines.size)

        val list = compose.onNodeWithTag("list")
        val jumps = (0 until 40).map { i -> ms { list.performScrollToIndex(if (i % 2 == 0) 4_900 - i * 100 else 100 + i * 100) } }
        val built = stage.list.layoutInfo.visibleItemsInfo.size
        assertTrue("only what is on screen: $built", built < 25)
        list.performScrollToIndex(0); stage.settle()
        val lines = (0 until 20).map { i -> ms { stage.change { answer("Noch ein Satz, der $i.") } } }
        println("5000 messages: look %.1f ms; first pages %s; last pages %s; far jumps %s; new lines %s".format(look, pages.take(20).told(), pages.takeLast(20).told(), jumps.told(), lines.told()))
        // A busy machine must not fail this; something that grows with the length of the talk does.
        assertTrue("last ${pages.takeLast(20).middle()} ms, first ${pages.take(20).middle()} ms", pages.takeLast(20).middle() < 5 * pages.take(20).middle() + 20)
    }
}
