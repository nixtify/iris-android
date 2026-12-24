@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui

import android.animation.ValueAnimator
import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentText
import app.iris.assistant.Clarifier
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import app.iris.ui.motion.ProvideMotionLevel
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.components.orion.OrionMessageEntrance
import com.anisync.android.presentation.components.orion.OrionMorphBlob
import com.anisync.android.presentation.components.orion.OrionSpinner
import com.anisync.android.presentation.components.orion.OrionSwipeAction
import com.anisync.android.presentation.components.orion.OrionSwipeRow
import com.anisync.android.presentation.components.orion.orionReveal
import com.anisync.android.presentation.components.orion.orionSpringClick
import com.anisync.android.presentation.home.ChatBubble
import com.anisync.android.presentation.home.ClarifyCloud
import com.anisync.android.presentation.home.ConversationItem
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.MicShortcut
import com.anisync.android.presentation.home.ShortcutMenu
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val ANSWER = "Morgen wird es trocken und bis zu zwölf Grad warm, am Abend kann es an der Küste etwas Regen geben."

/** The three motion levels (docs/DESIGN.md, section 8): what moves, what only fades and what rests at each of them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestMotion {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun animatorsBackOn() = animatorScale(1f)

    /** What Android's "Remove animations" does to the process. The setter is hidden, reading it is not. */
    private fun animatorScale(scale: Float) {
        ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, scale)
    }

    private fun show(level: MotionLevel, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) = compose.setContent {
        val settings = remember { AppSettings(context) }
        CompositionLocalProvider(LocalAppSettings provides settings, LocalMotionLevel provides level) {
            AppTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().let { node ->
        // Not clipped by the parents, so a row on its way out still tells where it is.
        androidx.compose.ui.geometry.Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.boundsInRoot.width, node.boundsInRoot.height))
    }
    private fun picture(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).captureToImage().asAndroidBitmap()

    /** The place of [tag] on every frame of [millis]. */
    private fun path(tag: String, millis: Int = 1200) = List(millis / 16) { compose.mainClock.advanceTimeByFrame(); bounds(tag) }

    @Test fun theLevelComesFromTheAppsSettingAndFromAndroid() {
        assertEquals(MotionLevel.FULL, MotionLevel.of(bouncy = true, animatorsEnabled = true))
        assertEquals(MotionLevel.CALM, MotionLevel.of(bouncy = false, animatorsEnabled = true))
        assertEquals(MotionLevel.REDUCED, MotionLevel.of(bouncy = true, animatorsEnabled = false))
        assertEquals(MotionLevel.REDUCED, MotionLevel.of(bouncy = false, animatorsEnabled = false))
    }

    @Test fun theLevelIsReadAgainOnEveryReturnToTheApp() {
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry(this) }
        compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        val settings = AppSettings(context)
        var level: MotionLevel? = null
        var scheme: MotionScheme? = null
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings, LocalLifecycleOwner provides owner) {
                ProvideMotionLevel { AppTheme(darkTheme = false, dynamicColor = false) { level = LocalMotionLevel.current; scheme = MaterialTheme.motionScheme } }
            }
        }
        fun springs() = compose.runOnIdle { scheme!!.defaultSpatialSpec<Float>() }
        assertEquals(MotionLevel.FULL, compose.runOnIdle { level })
        assertEquals(MotionScheme.expressive().defaultSpatialSpec<Float>(), springs())

        compose.runOnUiThread { settings.setBouncyAnimations(false) }
        assertEquals("the app's setting applies at once", MotionLevel.CALM, compose.runOnIdle { level })
        assertEquals(MotionScheme.standard().defaultSpatialSpec<Float>(), springs())

        compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.STARTED; animatorScale(0f); owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        assertEquals(MotionLevel.REDUCED, compose.runOnIdle { level })

        compose.runOnUiThread { settings.setBouncyAnimations(true); owner.lifecycle.currentState = Lifecycle.State.STARTED; animatorScale(1f); owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        assertEquals(MotionLevel.FULL, compose.runOnIdle { level })
    }

    private fun messagePath(level: MotionLevel): List<Float> {
        compose.mainClock.autoAdvance = false
        show(level) { OrionMessageEntrance(user = false, animate = true) { Box(Modifier.fillMaxWidth().height(80.dp).background(Color.Red).testTag("message")) } }
        return path("message").map { it.top }
    }

    @Test fun aMessageOvershootsAtTheFullLevel() {
        val tops = messagePath(MotionLevel.FULL); val rest = tops.last()
        assertTrue("comes from below", tops.first() > rest + 10)
        assertTrue("and passes its place: ${tops.min()} of $rest", tops.min() < rest - .5f)
    }
    @Test fun aMessageMovesWithoutOvershootAtTheCalmLevel() {
        val tops = messagePath(MotionLevel.CALM); val rest = tops.last()
        assertTrue("still comes from below", tops.first() > rest + 10)
        assertTrue("on more than one frame", tops.distinct().size > 5)
        assertTrue("and stops at its place: ${tops.min()} of $rest", tops.min() > rest - .5f)
    }
    @Test fun aMessageOnlyFadesAtTheReducedLevel() {
        compose.mainClock.autoAdvance = false
        show(MotionLevel.REDUCED) { OrionMessageEntrance(user = false, animate = true) { Box(Modifier.fillMaxWidth().height(80.dp).background(Color.Red).testTag("message")) } }
        val first = bounds("message")
        val greens = List(30) { compose.mainClock.advanceTimeByFrame(); assertEquals(first, bounds("message")); android.graphics.Color.green(picture("message").getPixel(40, 40)) }
        assertTrue("passes through half-visible: $greens", greens.any { it in 20..230 })
        assertEquals("and ends opaque", 0, greens.last())
    }

    /** Two conditions at once: what the reader saw being written is not typed again, and without movement nothing is. */
    @Test fun onlyAnAnswerInOnePieceIsTypedInAndOnlyWhereThingsMove() {
        compose.mainClock.autoAdvance = false
        val cases = MotionLevel.entries.flatMap { level -> listOf(level to false, level to true) }
        show(MotionLevel.FULL) {
            Column { cases.forEach { (level, streamed) -> CompositionLocalProvider(LocalMotionLevel provides level) {
                val line = remember { Line(1, Speaker.IRIS, if (streamed) "" else ANSWER, fresh = true).apply { if (streamed) grow(AgentText.State(ANSWER, working = false), emptyList()) } }
                Box(Modifier.testTag("$level $streamed")) { ConversationItem(line, help = {}) { } }
            } } }
        }
        fun ink() = cases.associateWith { (level, streamed) -> picture("$level $streamed").run {
            (0 until width step 2).sumOf { x -> (0 until height step 2).count { y -> Color(getPixel(x, y)).luminance() < .2f } }
        } }
        compose.mainClock.advanceTimeBy(900)
        val half = ink()
        compose.mainClock.advanceTimeBy(3000)
        val whole = ink()
        val typed = cases.filter { half.getValue(it) < whole.getValue(it) * .8 }
        assertEquals(listOf(MotionLevel.FULL to false, MotionLevel.CALM to false), typed)
    }

    @Test fun aRowFarDownTheListDoesNotWaitItsTurnAtTheReducedLevel() {
        compose.mainClock.autoAdvance = false
        show(MotionLevel.REDUCED) { Box(Modifier.orionReveal(8).size(80.dp).background(Color.Red).testTag("row")) }
        compose.mainClock.advanceTimeBy(300)
        assertEquals(Color.Red.hashCode(), Color(picture("row").getPixel(40, 40)).hashCode())
    }

    /** Rows as the library shows them, the first ten in view; the first one is deleted and the tenth moves up to the ninth place. */
    private fun rowMovesUp(level: MotionLevel) {
        var rows by mutableStateOf((0..11).toList())
        show(level) {
            LazyColumn { itemsIndexed(rows, key = { _, row -> row }) { index, row ->
                Box(Modifier.orionReveal(index).fillMaxWidth().height(60.dp).background(Color.Red).testTag("row-$row"))
            } }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        val before = bounds("row-9")
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { rows = rows.drop(1) }
        repeat(6) { frame ->
            compose.mainClock.advanceTimeByFrame()
            val red = picture("row-9").run { getPixel(width / 2, height / 2) }
            assertEquals("still there on frame $frame", android.graphics.Color.RED, red)
        }
        assertEquals("one row further up", before.top - before.height, bounds("row-9").top, 1f)
    }
    @Test fun aRowThatMovesUpStaysVisibleAtTheFullLevel() = rowMovesUp(MotionLevel.FULL)
    @Test fun aRowThatMovesUpStaysVisibleAtTheCalmLevel() = rowMovesUp(MotionLevel.CALM)
    @Test fun aRowThatMovesUpStaysVisibleAtTheReducedLevel() = rowMovesUp(MotionLevel.REDUCED)

    private fun pressedWidth(level: MotionLevel): Float {
        show(level) { Box(Modifier.testTag("outer").orionSpringClick { }) { Box(Modifier.size(200.dp).testTag("card")) } }
        val rest = bounds("card").width
        compose.onNodeWithTag("outer").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        return bounds("card").width / rest
    }
    @Test fun aPressedCardShrinksAtTheCalmLevel() = assertEquals(.94f, pressedWidth(MotionLevel.CALM), .005f)
    @Test fun aPressedCardKeepsItsSizeAtTheReducedLevel() = assertEquals(1f, pressedWidth(MotionLevel.REDUCED), 0f)

    private fun shortcutPath(level: MotionLevel): List<Float> {
        compose.mainClock.autoAdvance = false
        show(level) { Box(Modifier.align(Alignment.Center)) { ShortcutMenu(MicShortcut.entries.take(4), -1, expanded = true, onPick = {}) } }
        return path("shortcut-target-0").map { it.left }
    }
    @Test fun shortcutsTravelAtTheCalmLevelAndStopWhereTheyBelong() {
        val lefts = shortcutPath(MotionLevel.CALM); val rest = lefts.last()
        assertTrue(lefts.first() > rest + 50)
        // The target turns and grows on its way, which moves its measured corner by itself; one pixel tells that from an overshoot.
        assertTrue("${lefts.min()} of $rest", lefts.min() > rest - 1f)
    }
    @Test fun shortcutsAppearInPlaceAtTheReducedLevel() = assertEquals(1, shortcutPath(MotionLevel.REDUCED).distinct().size)

    @Test fun suggestionsAppearInPlaceAtTheReducedLevel() {
        compose.mainClock.autoAdvance = false
        var offers by mutableStateOf(emptyList<Clarifier.Offer>())
        show(MotionLevel.REDUCED) { ClarifyCloud(offers, {}, {}, Modifier.align(Alignment.BottomStart)) }
        compose.runOnUiThread { offers = listOf(Clarifier.Offer("Timer", "timer_set", "timer")) }
        compose.mainClock.advanceTimeUntil { compose.onAllNodesWithTag("clarification-cloud").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, path("clarification-cloud", 600).distinct().size)
    }

    private fun turnsBy(level: MotionLevel): Boolean {
        compose.mainClock.autoAdvance = false
        show(level) { Box(Modifier.testTag("shape")) { OrionSpinner(MaterialShapes.Cookie9Sided, Color.Red, 120.dp, periodMs = 8_000) } }
        compose.mainClock.advanceTimeBy(500); val before = picture("shape")
        compose.mainClock.advanceTimeBy(1300)
        return !before.sameAs(picture("shape"))
    }
    @Test fun decorationTurnsAtTheFullLevel() = assertTrue(turnsBy(MotionLevel.FULL))
    @Test fun decorationRestsAtTheCalmLevel() = assertFalse(turnsBy(MotionLevel.CALM))
    @Test fun decorationRestsAtTheReducedLevel() = assertFalse(turnsBy(MotionLevel.REDUCED))

    @Test fun theBlobChangesItsShapeAtEveryLevel() {
        var level by mutableStateOf(MotionLevel.FULL)
        var shape by mutableStateOf(0)
        compose.setContent {
            CompositionLocalProvider(LocalMotionLevel provides level) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.testTag("blob")) { OrionMorphBlob(listOf(MaterialShapes.Circle, MaterialShapes.Cookie4Sided), shape, 96.dp, Color.Red) {} }
                }
            }
        }
        MotionLevel.entries.forEach { next ->
            compose.runOnIdle { level = next; shape = 0 }
            compose.waitForIdle(); val circle = picture("blob")
            compose.runOnIdle { shape = 1 }
            compose.waitForIdle()
            assertFalse("$next", circle.sameAs(picture("blob")))
        }
    }

    /** The three levels next to each other, frame by frame, to look at: a new message, a changing shape and a turning one. */
    @Test fun recordTheThreeLevels() {
        compose.mainClock.autoAdvance = false
        var shape by mutableStateOf(0)
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                Row(Modifier.width(390.dp).height(190.dp).testTag("levels")) {
                    MotionLevel.entries.forEach { level ->
                        CompositionLocalProvider(LocalMotionLevel provides level) {
                            AppTheme(darkTheme = false, dynamicColor = false) {
                                Column(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.background).padding(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(level.name, style = MaterialTheme.typography.labelMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        OrionMorphBlob(listOf(MaterialShapes.Circle, MaterialShapes.Cookie4Sided), shape, 44.dp, MaterialTheme.colorScheme.primary) {}
                                        OrionSpinner(MaterialShapes.Cookie4Sided, MaterialTheme.colorScheme.tertiary, 44.dp, periodMs = 4_000)
                                    }
                                    OrionMessageEntrance(user = false, animate = true) { ChatBubble(Speaker.IRIS, "Ja.") }
                                }
                            }
                        }
                    }
                }
            }
        }
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        repeat(40) { frame ->
            if (frame == 2) compose.runOnUiThread { shape = 1 }
            compose.mainClock.advanceTimeByFrame()
            File(dir, "motion-levels-%02d.png".format(frame)).outputStream().use { picture("levels").compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private class Swiped { var runs = 0; var there by mutableStateOf(true) }
    private fun swipeRow(level: MotionLevel): Swiped {
        val swiped = Swiped()
        show(level) {
            if (swiped.there) OrionSwipeRow(RectangleShape, left = OrionSwipeAction(Icons.Outlined.Delete, "Löschen", Color.Red, Color.White, removes = true) { swiped.runs++ }) {
                Box(Modifier.fillMaxWidth().height(80.dp).background(Color.Blue).testTag("entry"))
            }
        }
        return swiped
    }
    private fun drag(by: Float, release: Boolean = true) = compose.onNodeWithTag("entry").performTouchInput {
        down(center); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(by * density / 10, 0f)) }
        // Held still before letting go, so the distance decides and not the speed.
        advanceEventTime(300); moveBy(androidx.compose.ui.geometry.Offset.Zero); if (release) up()
    }

    @Test fun aRowThatIsNotSwipedFarEnoughIsBackAtOnceAtTheReducedLevel() {
        swipeRow(MotionLevel.REDUCED)
        val rest = bounds("entry").left
        compose.mainClock.autoAdvance = false
        drag(-50f)
        compose.mainClock.advanceTimeByFrame(); compose.mainClock.advanceTimeByFrame()
        assertTrue("no way back in between", path("entry", 400).all { it.left == rest })
        assertEquals("fully visible again", Color.Blue.hashCode(), Color(picture("entry").getPixel(40, 40)).hashCode())
    }
    @Test fun swipingARowAwayRunsItsActionOnceAtEveryLevel() {
        val swiped = swipeRow(MotionLevel.REDUCED)
        drag(-150f); compose.waitForIdle()
        assertEquals(1, swiped.runs)
        compose.runOnUiThread { swiped.there = false }; compose.waitForIdle()
        assertEquals("not again when the list drops the row", 1, swiped.runs)
    }
    @Test fun aRowThatLeavesTheListOnItsWayOutStillRunsItsAction() {
        val swiped = swipeRow(MotionLevel.CALM)
        compose.mainClock.autoAdvance = false
        drag(-150f)
        compose.mainClock.advanceTimeBy(48)
        assertEquals("still on its way", 0, swiped.runs)
        compose.runOnUiThread { swiped.there = false }
        compose.mainClock.advanceTimeBy(48)
        assertEquals(1, swiped.runs)
    }
    @Test fun aRowCaughtOnItsWayOutAndPutBackDoesNotRunItsAction() {
        val swiped = swipeRow(MotionLevel.CALM)
        compose.mainClock.autoAdvance = false
        drag(-150f)
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithTag("entry").performTouchInput {
            down(centerRight.copy(x = 20f)); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(40 * density, 0f)) }
            advanceEventTime(300); moveBy(androidx.compose.ui.geometry.Offset.Zero); up()
        }
        compose.mainClock.advanceTimeBy(1500)
        compose.runOnUiThread { swiped.there = false }
        compose.mainClock.advanceTimeBy(48)
        assertEquals(0, swiped.runs)
    }
}
