package app.iris.ui

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.skills.WeatherService
import app.iris.today.Part
import app.iris.today.Reading
import app.iris.ui.TodayStage.Companion.BAR
import app.iris.ui.TodayStage.Companion.day
import app.iris.ui.header.HeaderReopen
import app.iris.ui.motion.MotionLevel
import com.anisync.android.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The day at the top of the chat: what fits, when it opens and closes by itself, and that there is always a way back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestToday {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>())) }

    private val OPEN = 344f
    private val Unreachable = mapOf(Part.LESSONS to Reading.Unreadable(Reading.Why.NOT_REACHED, Reading.Known(emptyList(), TodayStage.at("07:40"))))
    private fun assertBar() = assertEquals("the bar", BAR, stage.height, 1f)
    private fun assertOpen() = assertTrue("open: ${stage.height}", stage.height > BAR + 80 && stage.has("today-day"))
    private fun toggle() { compose.onNodeWithTag("today-toggle").performClick(); stage.settle() }
    private fun toggleNode() = compose.onNodeWithTag("today-toggle").fetchSemanticsNode().config
    private fun action() = toggleNode().getOrNull(SemanticsActions.OnClick)?.label
    private fun spoken() = toggleNode()[SemanticsProperties.ContentDescription].single()

    // What it shows

    @Test fun withoutAnythingKnownItIsTheNameAndNoButton() {
        stage.show()
        assertBar()
        assertEquals("Iris", spoken())
        assertNull(action())
        assertFalse(stage.has("today-line"))
    }

    @Test fun openItShowsTheWeatherAndWhatComesNextInHalfOfTheWindow() {
        stage.today = day()
        stage.show()
        assertOpen()
        listOf("today-day", "today-next-0", "today-next-1", "today-next-2").forEach { assertTrue(it, stage.has(it)) }
        assertTrue("at most half: ${stage.height}", stage.height <= 425f)
        assertFalse("the bar's line is gone", stage.has("today-line"))
        compose.onNodeWithTag("today-day").performClick()
        assertEquals("a tap on the weather asks for the week", 1, stage.weeks)
    }

    private fun laidOut(text: String): TextLayoutResult = mutableListOf<TextLayoutResult>().also { layouts ->
        compose.onNode(hasText(text) and SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    }.single()

    @Test @Config(qualifiers = "de-rDE-w360dp-h740dp-xhdpi") fun whatIsWrongIsNotCutOffWithLargeText() {
        stage.fontScale = 1.6f
        stage.today = day(weather = null, rows = emptyList(), unreadable = Unreachable)
        stage.show()
        assertFalse(laidOut("Stundenplan nicht erreichbar, Stand 07:40").hasVisualOverflow)
    }

    private fun theRangeLeavesRoomForTheDate(fontScale: Float) {
        stage.fontScale = fontScale
        stage.today = day(weather = TodayStage.Cloudy.copy(temperature = "-12° / 24°", range = null, temperatureIsRange = true))
        stage.show()
        assertOpen()
        val text = laidOut("Mittwoch, 23. Dezember")
        val lines = (0 until text.lineCount).map { text.layoutInput.text.substring(text.getLineStart(it), text.getLineEnd(it)) }
        assertTrue("whole words: $lines", lines.dropLast(1).all { it.endsWith(" ") })
    }
    @Test @Config(qualifiers = "de-rDE-w360dp-h740dp-xhdpi") fun theRangeOfADayLeavesRoomForItsDate() = theRangeLeavesRoomForTheDate(1.6f)
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun alsoOnANarrowPhone() = theRangeLeavesRoomForTheDate(1.3f)

    @Test fun aFreeDayIsSaidAndAMissingForecastExplained() {
        stage.today = day(weather = null, rows = emptyList(), notice = WeatherService.Notice.STALE)
        stage.show()
        assertOpen()
        assertTrue(stage.has("today-free"))
        toggle()
        assertBar()
        assertEquals("nothing for the line but the name", "Iris", spoken())
        assertFalse(stage.has("today-line"))
    }

    @Test @Config(qualifiers = "de-rDE-w393dp-h600dp-xhdpi") fun whatDoesNotFitGoesFromTheLastOneUpAndWhatIsWrongStays() {
        stage.today = day(unreadable = Unreachable)
        stage.show()
        assertOpen()
        assertTrue("half of 600: ${stage.height}", stage.height <= 300f)
        assertTrue(stage.has("today-next-0"))
        assertFalse(stage.has("today-next-2"))
        assertTrue(stage.has("today-trouble"))
    }

    @Test @Config(qualifiers = "de-rDE-w393dp-h360dp-xhdpi") fun thenThatGoesToo() {
        stage.today = day(unreadable = Unreachable)
        stage.show()
        assertOpen()
        assertFalse(stage.has("today-next-0"))
        assertFalse(stage.has("today-trouble"))
    }

    @Test @Config(qualifiers = "de-rDE-w393dp-h200dp-xhdpi") fun withoutRoomForTheWeatherItStaysTheBarAndIsNoButton() {
        stage.today = day()
        stage.show()
        assertBar()
        assertNull(action())
        assertTrue("a screen reader still gets everything: ${spoken()}", listOf("Bewölkt", "4°", "Biologie").all { it in spoken() })
        stage.drag(-60f); stage.drag(120f)
        assertBar()
    }

    @Test fun theBarIsAButtonBothWaysAndTheButtonsNeverMove() {
        stage.today = day(); stage.talk(2)
        stage.show()
        val settings = stage.top("settings")
        assertEquals("Heute einklappen", action())
        toggle()
        assertBar()
        assertEquals("Heute aufklappen", action())
        assertTrue(stage.has("today-line")); assertFalse(stage.has("today-day"))
        assertEquals(settings, stage.top("settings"), 0f)
        toggle()
        assertOpen()
        assertEquals(settings, stage.top("settings"), 0f)
    }

    // The finger

    @Test fun swipingToNewerLinesClosesItAndTheOldestLineOpensItAgain() {
        stage.talk(12); stage.today = day()
        stage.show()
        assertBar()
        repeat(5) { stage.drag(300f) }
        assertFalse(stage.list.canScrollForward)
        assertOpen()
        stage.drag(-250f)
        assertBar()
    }

    @Test fun orItOpensAsSoonAsTheReaderGoesBack() {
        stage.reopen = HeaderReopen.OnScrollBack
        stage.talk(12); stage.today = day()
        stage.show()
        stage.drag(300f)
        assertOpen()
        assertTrue("in the middle of the chat", stage.list.canScrollForward)
    }

    /** How far the oldest line stands under the header, on every frame until all is still. */
    private fun assertTheOldestLineGoesWithIt(what: String, start: () -> Unit) {
        val line = { compose.onNodeWithText("Frage Nummer 1?").getUnclippedBoundsInRoot().top.value }
        val gap = line() - stage.height
        val heights = mutableSetOf<Int>()
        compose.mainClock.autoAdvance = false
        start()
        repeat(60) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals("$what, frame $it", gap, line() - stage.height, 1f)
            heights += stage.height.toInt()
        }
        compose.mainClock.autoAdvance = true
        stage.settle()
        assertTrue("$what: it moved, $heights", heights.size > 4)
    }

    private fun aLongChatAtItsUpperEnd() {
        stage.talk(12); stage.today = day()
        stage.show()
        repeat(5) { stage.drag(300f) }
        assertOpen()
        toggle()
        assertBar()
        assertFalse(stage.list.canScrollForward)
    }

    @Test fun atTheUpperEndATapMovesTheOldestLineWithTheHeader() {
        aLongChatAtItsUpperEnd()
        val tap = { compose.onNodeWithTag("today-toggle").performClick(); Unit }
        assertTheOldestLineGoesWithIt("open", tap)
        assertOpen()
        assertTheOldestLineGoesWithIt("close", tap)
        assertBar()
    }

    /** Also where a dp is no whole number of pixels. */
    @Test @Config(qualifiers = "de-rDE-w393dp-h850dp-420dpi") fun atTheUpperEndAFingerMovesTheOldestLineWithTheHeader() {
        aLongChatAtItsUpperEnd()
        val screen = compose.onNodeWithTag("screen")
        fun slowly(dp: Float, more: () -> Unit) = assertTheOldestLineGoesWithIt("slowly by $dp") {
            stage.grab(dp < 0)
            repeat(20) { stage.move(dp / 20); compose.mainClock.advanceTimeByFrame() }
            more()
        }
        val letGo = { screen.performTouchInput { advanceEventTime(300); moveBy(Offset.Zero); up() }; Unit }
        slowly(120f, letGo)
        assertBar()
        slowly(220f, letGo)
        assertOpen()
        slowly(-100f, letGo)
        assertOpen()
        slowly(-220f, letGo)
        assertBar()
        assertTheOldestLineGoesWithIt("flung") { screen.performTouchInput { swipe(center, center + Offset(0f, 100.dp.toPx()), 60) } }
        assertOpen()
    }

    /** Open it takes almost half of the screen, so a swipe that starts there is as good as one on the chat. */
    @Test fun aSwipeOnTheHeaderItselfMovesItToo() {
        stage.talk(12); stage.today = day()
        stage.show()
        for (part in listOf("today-day", "today-next-1", "today-toggle", "settings")) {
            toggle()
            assertOpen()
            stage.dragOn(part, -200f)
            assertEquals("after a swipe on $part", BAR, stage.height, 1f)
        }
        assertEquals("a swipe is no tap", 0, stage.weeks)
    }

    @Test fun onTheHeaderTheRestOfASwipeMovesTheChatAndTheReaderIsNotPulledBack() {
        stage.talk(12); stage.today = day()
        stage.show()
        stage.dragOn("today-toggle", 200f)
        assertBar()
        assertTrue("older lines", stage.list.canScrollBackward)
        assertFalse(stage.follow.following)
        repeat(4) { stage.dragOn("today-toggle", 300f) }
        assertOpen()
        assertFalse("the first line", stage.list.canScrollForward)
        compose.onNodeWithTag("today-day").performClick()
        assertEquals("a tap still is one", 1, stage.weeks)
    }

    // By itself

    @Test fun aDayThatComesLateOpensOnlyWhereThereIsRoomAndNobodyHasTouchedTheScreen() {
        stage.talk(1)
        stage.show()
        assertBar()
        stage.change { today = day() }
        assertOpen()
    }
    @Test fun notInAFullChat() {
        stage.talk(12)
        stage.show()
        stage.change { today = day() }
        assertBar()
        assertEquals("Heute aufklappen", action())
    }
    @Test fun notUnderAFinger() {
        stage.talk(1)
        stage.show()
        stage.drag(-40f)
        stage.change { today = day() }
        assertBar()
        toggle()
        assertOpen()
    }

    @Test fun loadingAgainChangesNothing() {
        stage.talk(1); stage.today = day()
        stage.show()
        toggle()
        stage.change { today = day(rows = emptyList()) }
        assertBar()
        toggle()
        stage.change { today = null }
        assertBar()
        stage.change { today = day() }
        assertOpen()
    }

    @Test fun aNewLineThatNeedsTheRoomClosesIt() {
        stage.talk(1); stage.today = day()
        stage.show()
        assertOpen()
        repeat(2) { stage.change { talk(1) } }
        while (!stage.list.canScrollForward && stage.lines.size < 40) { stage.change { talk(1) } }
        assertBar()
        assertFalse("still on the newest line", stage.list.canScrollBackward)
    }

    @Test fun anAnswerThatGrowsClosesItOnTheWay() {
        stage.talk(1); stage.today = day()
        stage.show()
        stage.change { ask("Erzähl mir etwas."); answer("Es war einmal") }
        assertOpen()
        repeat(12) { part -> stage.change { lines.last().text += " und dann kam Teil $part, der noch einmal eine ganze Zeile füllt" } }
        assertBar()
        assertFalse("still on the newest line", stage.list.canScrollBackward)
    }

    @Test fun openedByHandItStaysUntilTheNextNewLine() {
        stage.talk(12); stage.today = day()
        stage.show()
        assertBar()
        toggle()
        assertOpen()
        stage.change { lines.last().text += " Und noch ein Satz, der die Antwort länger macht als zuvor." }
        assertOpen()
        stage.change { ask("Und jetzt?") }
        assertBar()
    }

    @Test fun whoReadsOlderLinesKeepsWhatTheyOpened() {
        stage.talk(12); stage.today = day()
        stage.show()
        stage.drag(200f)
        toggle()
        assertOpen()
        val line = stage.list.firstVisibleItemIndex
        stage.change { answer("Noch etwas.") }
        assertOpen()
        assertTrue("and their place", stage.list.firstVisibleItemIndex >= line)
    }

    // Keyboard, turning the phone, motion

    private fun oldestUnderTheHeader() = compose.onNodeWithText("Frage Nummer 1?").getUnclippedBoundsInRoot().top.value - stage.height

    @Test fun afterTheKeyboardTheOldestLineStandsUnderTheHeaderAsBefore() {
        for (level in listOf(MotionLevel.FULL, MotionLevel.REDUCED)) {
            if (stage.lines.isEmpty()) { aLongChatAtItsUpperEnd(); toggle() } else stage.change { this.level = level }
            assertOpen()
            val gap = oldestUnderTheHeader()
            stage.change { keyboard = true }
            assertBar()
            stage.change { keyboard = false; keyboardRest = 60f }
            stage.change { keyboardRest = 0f }
            assertOpen()
            assertEquals("$level", gap, oldestUnderTheHeader(), 1f)
        }
    }

    @Test fun aDayThatGrowsPushesTheOldestLineToo() {
        aLongChatAtItsUpperEnd()
        stage.change { today = day(rows = emptyList()) }
        toggle()
        assertOpen()
        val gap = oldestUnderTheHeader(); val before = stage.height
        stage.change { today = day() }
        assertTrue("it grew", stage.height > before + 80)
        assertEquals(gap, oldestUnderTheHeader(), 1f)
    }

    /** In the app the controls, and with them the list's bottom, follow the keyboard down with a spring. */
    private fun comesBackAfterTheKeyboard(rest: Float) {
        stage.change { keyboard = true }
        assertBar()
        stage.change { keyboard = false; keyboardRest = rest }
        stage.change { keyboardRest = 0f }
        assertEquals("with $rest dp of the keyboard left", OPEN, stage.height, 1f)
    }

    @Test fun whatIsLeftOfTheKeyboardTakesNoRoom() {
        stage.talk(1); stage.today = day()
        stage.show()
        for (rest in listOf(0f, 15f, 30f, 60f, 260f)) comesBackAfterTheKeyboard(rest)
    }

    @Test fun alsoWhereTheChatOnlyJustFits() {
        stage.talk(1); stage.today = day()
        stage.show()
        // What the chat leaves free under the open header, but for two dp.
        val end = compose.onNodeWithText("Antwort Nummer 1, in einem ganzen Satz.").getUnclippedBoundsInRoot().bottom.value
        stage.change { bottom = 850f - end - 14f }
        assertEquals(OPEN, stage.height, 1f)
        for (rest in listOf(0f, 15f, 30f, 60f, 260f)) comesBackAfterTheKeyboard(rest)
        stage.change { bottom += 40f; keyboard = true }
        stage.change { keyboard = false }
        assertBar()
    }

    @Test fun theKeyboardLeavesTheBarAndBringsItBackAfterwards() {
        stage.talk(1); stage.today = day()
        stage.show()
        val open = stage.height
        stage.change { keyboard = true }
        assertBar()
        assertNull(action())
        stage.change { keyboard = false }
        assertEquals(open, stage.height, 1f)
        toggle()
        stage.change { keyboard = true }; stage.change { keyboard = false }
        assertBar()
    }

    @Test fun whatWasSentWithTheKeyboardOpenCountsAfterwards() {
        stage.talk(1); stage.today = day()
        stage.show()
        stage.change { keyboard = true }
        stage.change { talk(8) }
        stage.change { keyboard = false }
        assertBar()
        assertFalse(stage.list.canScrollBackward)
    }

    @Test fun itSurvivesTurningThePhoneAndTheWayToTheSettings() {
        val restoration = StateRestorationTester(compose)
        stage.talk(12); stage.today = day()
        restoration.setContent { stage.Content() }
        stage.settle()
        toggle()
        assertOpen()
        restoration.emulateSavedInstanceStateRestore()
        stage.settle()
        assertOpen()
        toggle()
        restoration.emulateSavedInstanceStateRestore()
        stage.settle()
        assertBar()
        assertEquals("Heute aufklappen", action())
    }

    @Test fun itWorksTheSameWithoutMovement() {
        stage.level = MotionLevel.REDUCED
        stage.talk(1)
        stage.show()
        stage.change { today = day() }
        assertOpen()
        toggle()
        assertBar()
        stage.change { keyboard = true }; stage.change { keyboard = false }
        assertBar()
        toggle()
        stage.change { talk(8) }
        assertBar()
    }
}
