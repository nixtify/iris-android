package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentText
import app.iris.assistant.ChatCard
import app.iris.assistant.Reply
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.ChatFollow
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.home.cards.AgendaCard
import com.anisync.android.presentation.home.cards.LocalItemsCard
import com.anisync.android.presentation.home.rememberChatFollow
import com.anisync.android.presentation.util.LocalAppSettings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * How a growing answer looks, drawn on Android's host runtime. Not a test on a phone. The lines are moved by hand here, as
 * [AgentStreamingTest] shows that a turn moves them: the core cannot be used, it serves one graphics mode per process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h700dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AgentStreamingRenderTest {
    @get:Rule val compose = createComposeRule()
    private val lines = mutableStateListOf<Line>()
    private lateinit var list: LazyListState
    private lateinit var follow: ChatFollow
    private var dark by mutableStateOf(false)
    private var fontScale by mutableFloatStateOf(1f)
    private val long = (1..12).joinToString("\n") { "Absatz $it: Ein Vulkan ist eine Öffnung in der Erdkruste, aus der Lava, Asche und Gase austreten." }

    @Before fun setUp() {
        val settings = AppSettings(ApplicationProvider.getApplicationContext<Application>()).apply { setBouncyAnimations(true) }
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) {
                    list = rememberLazyListState(); follow = rememberChatFollow()
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("chat")) {
                        ConversationList(lines, PaddingValues(16.dp), { Card(it) }, {}, Modifier.fillMaxSize().testTag("list"), list, follow)
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Card(card: ChatCard) = when (card) {
        is ChatCard.Agenda -> AgendaCard(card)
        is ChatCard.LocalItems -> LocalItemsCard(card) {}
        else -> error("not used here")
    }

    /** One question and the line in which its answer grows. */
    private inner class Turn(question: String) {
        private val text = AgentText()
        private var id = 1
        private val said get() = text.state.value.interims.map { it.text }
        private val line = Line(lines.size + 1L, Speaker.IRIS, "", fresh = true).also { it.working = true }
        init { change { lines += Line(lines.size.toLong(), Speaker.USER, question, fresh = true); lines += line } }

        private fun change(what: () -> Unit) { compose.runOnUiThread(what); compose.waitForIdle() }
        /** What it wrote until now stands, and something is being done. */
        fun works(step: String? = null) = change { 
            line.status = step
            text.state.value.text.takeIf { it.isNotEmpty() }?.let { text.stands(id++, it) }
            if (text.begun) line.grow(text.state.value, said)
        }
        fun writes(soFar: String) = change { text.write(id, soFar); line.grow(text.state.value, said) }
        fun finishes(reply: Reply) = change { line.finish(reply, said, sendAgain = null) }
        fun finishes(text: String) = finishes(Reply(text))
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        File(dir, "streaming-$name.png").outputStream().use { compose.onNodeWithTag("chat").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun bubble(text: String): SemanticsNodeInteraction = compose.onNodeWithText(text, substring = true)
    private fun count(text: String, expected: Int) = compose.onAllNodesWithText(text, substring = true).assertCountEquals(expected)
    private fun SemanticsNodeInteraction.place(): Rect = fetchSemanticsNode().let { Rect(it.positionInRoot, Offset(it.positionInRoot.x + it.size.width, it.positionInRoot.y + it.size.height)) }
    private fun SemanticsNodeInteraction.readOut() = fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion)
    /** Slowly, so that no fling follows. */
    private fun scrollUp(by: Float) {
        compose.onNodeWithTag("list").performTouchInput { swipe(center, center.copy(y = center.y + by), durationMillis = 2_000) }
        compose.waitForIdle()
        assertTrue("scrolled up", list.canScrollBackward && !follow.following)
    }

    private fun ring(step: String? = null) = compose.onNodeWithContentDescription(if (step == null) "Iris arbeitet" else "Iris arbeitet: $step")
    private fun noRing() = compose.onAllNodesWithContentDescription("Iris arbeitet", substring = true).assertCountEquals(0)

    @Test fun theRingBecomesTheTextInTheSamePlace() {
        val turn = Turn("Was steht morgen an?")
        turn.works()
        val ring = ring().assertIsDisplayed().place()
        capture("1-ring")
        turn.works("Kalender"); ring("Kalender").assertIsDisplayed()
        capture("1-ring-with-word")
        turn.writes("Morgen")
        noRing()
        assertEquals("same corner", listOf(ring.left, ring.top), bubble("Morgen").place().let { listOf(it.left, it.top) })
        capture("2-first-text")
        turn.writes("Morgen um 15 Uhr der Zahnarzt."); turn.finishes("Morgen um 15 Uhr der Zahnarzt.")
        count("Morgen um 15 Uhr der Zahnarzt.", 1)
        capture("3-finished")
    }

    /** Android's "Remove animations": the ring stands still, and the word still says what is going on. */
    @Test fun withoutAnimationsTheRingStandsStill() {
        org.robolectric.util.ReflectionHelpers.callStaticMethod<Unit>(android.animation.ValueAnimator::class.java, "setDurationScale", org.robolectric.util.ReflectionHelpers.ClassParameter.from(Float::class.javaPrimitiveType, 0f))
        try {
            Turn("Was steht morgen an?").works("Hausaufgaben")
            fun picture() = compose.onNodeWithTag("chat").captureToImage().asAndroidBitmap()
            val before = picture()
            compose.mainClock.advanceTimeBy(700)
            assertTrue(before.sameAs(picture()))
            capture("ring-still")
        } finally {
            org.robolectric.util.ReflectionHelpers.callStaticMethod<Unit>(android.animation.ValueAnimator::class.java, "setDurationScale", org.robolectric.util.ReflectionHelpers.ClassParameter.from(Float::class.javaPrimitiveType, 1f))
        }
    }

    /** From piece to piece the bubble only gets larger. Its corner stays while the chat has room; then its lower edge does. */
    @Test fun aGrowingBubbleDoesNotJump() {
        val turn = Turn("Erzähl mir von Vulkanen")
        var before: Rect? = null
        val ends = long.indices.filter { long[it] == ' ' } + long.length
        for (end in ends) {
            turn.writes(long.take(end))
            val now = bubble("Absatz").place()
            before?.let {
                assertEquals("left at $end", it.left, now.left)
                if (list.canScrollForward) assertTrue("at the end at $end", !list.canScrollBackward) else assertEquals("top at $end", it.top, now.top)
                assertTrue("at $end: ${it.size} to ${now.size}", now.width >= it.width && now.height >= it.height)
            }
            before = now
        }
        turn.finishes(long)
        assertEquals("the finished answer has the size and place of the last piece", before, bubble("Absatz").place())
        capture("long")
    }

    @Test fun belowTheTextStandsWhatIsBeingDone() {
        val turn = Turn("Was steht morgen an, und setz Milch auf die Einkaufsliste")
        turn.writes("Ich sehe nach."); noRing()
        val sentence = compose.onNodeWithText("Ich sehe nach.", useUnmergedTree = true).place()
        turn.works("Kalender")
        bubble("Ich sehe nach.").assertIsDisplayed(); ring("Kalender").assertIsDisplayed()
        capture("tool-1-running")
        val answer = "Um 15 Uhr der Zahnarzt, Milch steht drauf."
        turn.writes(answer)
        val above = compose.onNodeWithText("Ich sehe nach.", useUnmergedTree = true).place()
        assertEquals("the sentence does not move when it stands", sentence, above)
        noRing(); count(answer, 1)
        turn.finishes(Reply(answer,
            card = ChatCard.Agenda("Mittwoch, 23. Dezember", listOf(ChatCard.Agenda.Entry("Zahnarzt", "15:00 – 16:00", false))),
            moreCards = listOf(ChatCard.LocalItems("Einkaufsliste", listOf(ChatCard.LocalItems.Item("1", "Milch", "")), kind = "LIST_ITEM")),
        ))
        count(answer, 1)
        assertTrue("the cards stand below, in their order", bubble(answer).place().bottom < compose.onNodeWithText("Zahnarzt").place().top &&
            compose.onNodeWithText("Zahnarzt").place().bottom < compose.onNodeWithText("Milch").place().top)
        capture("tool-2-two-cards")
    }

    /** The panel is the question; what the model wrote before it stands above. */
    @Test fun whatWasWrittenBeforeAQuestionStays() {
        val turn = Turn("Merk dir, meine Lieblingsfarbe ist Petrol")
        turn.writes("Schöne Farbe."); turn.works()
        turn.finishes(Reply("", question = "Soll ich mir merken: „Lieblingsfarbe ist Petrol“?"))
        bubble("Schöne Farbe.").assertIsDisplayed()
        compose.onNodeWithText("Soll ich mir merken", substring = true).assertDoesNotExist()
        capture("question")
    }

    @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi")
    @Test fun itFitsANarrowScreenWithLargeType() {
        fontScale = 1.6f
        val turn = Turn("Was steht am Donnerstag an?")
        turn.writes("Ich sehe im Kalender und im Stundenplan nach."); turn.works("Schulnachrichten")
        for (mode in listOf("light", "dark")) {
            compose.runOnUiThread { dark = mode == "dark" }
            compose.waitForIdle()
            val chat = compose.onNodeWithTag("chat").place()
            for (part in listOf(bubble("Stundenplan nach."), ring("Schulnachrichten"))) part.assertIsDisplayed().place().let { assertTrue("$it", it.left >= 0 && it.right <= chat.right) }
            capture("narrow-$mode")
        }
    }

    @Test fun anErrorTakesThePlaceOfTheText() {
        val turn = Turn("Wer hat die Glühbirne erfunden?")
        turn.writes("Thomas"); turn.finishes(Reply("Dein KI-Server ist gerade nicht erreichbar.", ok = false))
        count("Thomas", 0); count("nicht erreichbar", 1)
    }

    @Test fun theReaderAtTheEndStaysThere() {
        val turn = Turn("Erzähl mir von Vulkanen")
        for (part in 1..12) { turn.writes(long.lines().take(part).joinToString("\n")); assertFalse("at the newest line", list.canScrollBackward) }
        turn.finishes(long)
        assertFalse(list.canScrollBackward)
    }

    /** The reader went back to an earlier paragraph of the same answer: it stays exactly where it is while the answer grows below. */
    @Test fun whoReadsFurtherUpIsLeftAlone() {
        val turn = Turn("Erzähl mir von Vulkanen")
        turn.writes(long)
        scrollUp(300f)
        assertEquals("inside the answer", 0, list.firstVisibleItemIndex)
        val top = bubble("Absatz 1").place().top
        val offset = list.firstVisibleItemScrollOffset
        var text = long
        repeat(6) {
            text += "\nNoch eine Zeile Nummer $it, die unten dazukommt."
            turn.writes(text)
            assertEquals("after line $it", top, bubble("Absatz 1").place().top)
        }
        assertTrue("the answer did grow", list.firstVisibleItemScrollOffset > offset)
        turn.finishes(text)
        assertEquals(top, bubble("Absatz 1").place().top)
    }

    /** The finger is still on the screen: the growth waits for it, and then nothing has moved either. */
    @Test fun growingDoesNotEndAGesture() {
        val turn = Turn("Erzähl mir von Vulkanen")
        turn.writes(long)
        scrollUp(300f)
        compose.onNodeWithTag("list").performTouchInput { down(center); moveBy(Offset(0f, 60f)); moveBy(Offset(0f, 60f)) }
        val before = bubble("Absatz 1").place().top
        turn.writes("$long\nNoch eine Zeile.")
        assertEquals(before, bubble("Absatz 1").place().top)
        compose.onNodeWithTag("list").performTouchInput { moveBy(Offset(0f, 60f)) }
        val moved = bubble("Absatz 1").place().top
        assertEquals("the finger still moves the list", before + 60f, moved)
        compose.onNodeWithTag("list").performTouchInput { advanceEventTime(500); up() }
        compose.waitForIdle()
        assertEquals(moved, bubble("Absatz 1").place().top)
    }

    @Test fun sendingFromFurtherUpLeadsBackToTheEnd() {
        Turn("Erzähl mir von Vulkanen").run { writes(long); finishes(long) }
        scrollUp(300f)
        Turn("Danke").finishes("Gern.")
        assertFalse(list.canScrollBackward)
        bubble("Gern.").assertIsDisplayed()
    }

    /** TalkBack reads a live region out whenever it changes: the answer becomes one only when it is finished. */
    @Test fun aScreenReaderHearsTheFinishedAnswerOnly() {
        val turn = Turn("Was steht morgen an?")
        turn.works("Kalender")
        assertNull(ring("Kalender").readOut())
        val node = ring("Kalender").fetchSemanticsNode().id
        turn.writes("Morgen"); assertNull(compose.onNodeWithText("Morgen").readOut())
        turn.writes("Morgen der Zahnarzt."); assertNull(bubble("Zahnarzt.").readOut())
        turn.finishes("Morgen der Zahnarzt.")
        assertEquals(LiveRegionMode.Polite, bubble("Zahnarzt.").readOut())
        assertEquals("the same node all the time, so the change is noticed", node, bubble("Zahnarzt.").fetchSemanticsNode().id)
        assertNull("not the user's own line", bubble("Was steht morgen an?").readOut())
    }

    /** A sentence said on the way: a bubble of its own, close above the answer, which grows below it. */
    @Test fun aSentenceStandsInABubbleOfItsOwn() {
        val turn = Turn("Was habe ich morgen vor?")
        turn.writes("Ich sehe im Kalender nach."); turn.works("Kalender")
        turn.writes("Um 15 Uhr")
        fun place() = compose.onNodeWithText("Ich sehe im Kalender nach.", useUnmergedTree = true).place()
        val heard = place()
        turn.writes("Um 15 Uhr ist der Zahnarzt.\nDanach ist nichts mehr.")
        capture("sentence")
        assertEquals("it does not move", heard, place())
        turn.finishes(Reply("Um 15 Uhr ist der Zahnarzt.\nDanach ist nichts mehr."))
        count("Ich sehe im Kalender nach.", 1)
        change(size = 1.6f, dark = true); capture("sentence-large-dark")
    }
    private fun change(size: Float, dark: Boolean) { compose.runOnUiThread { fontScale = size; this.dark = dark }; compose.waitForIdle() }

    /** An answer that comes in one piece types itself in: for TalkBack the whole text is there at once and does not change again. */
    @Test fun anAnswerThatTypesItselfInIsOneTextForAScreenReader() {
        val turn = Turn("Wie spät ist es?")
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { turn.finishes("Es ist 15 Uhr und 10 Minuten.") }
        val heard = mutableSetOf<List<androidx.compose.ui.text.AnnotatedString>?>()
        val pictures = mutableSetOf<Int>()
        repeat(12) {
            compose.mainClock.advanceTimeBy(100)
            heard += bubble("15 Uhr").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
            pictures += compose.onNodeWithTag("chat").captureToImage().asAndroidBitmap().let { b -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }.contentHashCode() }
        }
        assertTrue("it types itself in", pictures.size > 3)
        assertEquals(listOf(listOf(androidx.compose.ui.text.AnnotatedString("Es ist 15 Uhr und 10 Minuten."))), heard.toList())
        assertEquals(LiveRegionMode.Polite, bubble("15 Uhr").readOut())
    }
}
