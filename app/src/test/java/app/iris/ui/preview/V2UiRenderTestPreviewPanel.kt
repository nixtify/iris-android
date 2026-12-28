package app.iris.ui.preview

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.iris.ui.motion.MotionLevel
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The preview panel by itself: every state in every height, small screens, the keyboard, dragging, and a screen reader (docs/DESIGN.md, section 6). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestPreviewPanel {
    @get:Rule val compose = createComposeRule()
    private val stage = PanelStage(compose)
    private val long = List(40) { "Satz $it: Ich komme heute etwas später." }.joinToString(" ")

    private val context get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<Application>()
    private fun panel() = compose.onNodeWithTag("preview-panel")
    private fun height() = panel().getUnclippedBoundsInRoot().height
    /** The button with this word, written or described. */
    private fun button(word: String) = compose.onNode((hasText(word) or hasContentDescription(word)) and hasClickAction())
    private fun near(expected: Float, actual: Float) = assertTrue("$actual, not $expected", abs(expected - actual) <= 1f)
    private fun paneTitle() = panel().fetchSemanticsNode().config[SemanticsProperties.PaneTitle]
    private fun resize(name: String) = compose.runOnUiThread { panel().fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == name }.action() }.also { stage.settle() }
    private fun resizes() = panel().fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    /** Title, a line of the content and both buttons can be seen, or the panel is the strip. */
    private fun usable(state: String) {
        compose.onNodeWithText("Nachricht an Sam").assertIsDisplayed()
        if (state == "confirmed") { compose.onNodeWithText("Bestätigt, wird gleich ausgeführt").assertIsDisplayed(); return }
        listOf(if (state == "expired") "Schließen" else "Abbrechen", "Bestätigen").forEach {
            val touch = button(it).assertIsDisplayed().fetchSemanticsNode().touchBoundsInRoot
            assertTrue("$it: $touch", touch.height >= 95f && touch.width >= 95f) // 48 dp at two pixels each
        }
        val open = compose.onAllNodes(hasText(PanelStage.MESSAGE, substring = true) and !hasClickAction()).fetchSemanticsNodes()
        assertTrue("$state: nothing of the message", open.isNotEmpty() || state in listOf("waiting", "named", "expired"))
        if (state == "expired") button("Bestätigen").assertIsNotEnabled() else button("Bestätigen").assertIsEnabled()
        if (state == "named") compose.onNodeWithText("Ja, an Sam senden", substring = true).assertIsDisplayed()
    }

    private fun everyState(prefix: String, keyboard: Boolean = true) {
        stage.show()
        for (look in listOf("light", "dark", "amoled")) {
            stage.change { stage.dark = look != "light"; stage.amoled = look == "amoled" }
            for (withKeyboard in listOf(false, true).filter { keyboard || !it }) PanelStage.states.forEach { (name, question) ->
                stage.change { stage.asked = question; stage.keyboard = withKeyboard }
                usable(name)
                stage.capture("$prefix$name${if (withKeyboard) "-keyboard" else ""}-$look")
            }
        }
    }

    @Test fun everyStateOnAPhone() {
        everyState("")
        assertTrue(height() < 80.dp)
    }

    @Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w320dp-h640dp-xhdpi")
    @Test fun everyStateOnASmallPhoneWithLargeText() { stage.fontScale = 1.6f; everyState("320-160-") }

    @Test fun theStripIsSixtyFourHighAndTheOpenPanelAsHighAsItsContent() {
        stage.asked = PanelStage.states["asked"]; stage.show()
        val open = height()
        assertTrue("$open", open > 200.dp && open < 330.dp)
        stage.change { stage.keyboard = true }
        near(64f, height().value)
        stage.change { stage.keyboard = false }
        near(open.value, height().value)
    }

    /** The room is 850 minus the top bar, the input bar, and the gap above it: 698. */
    @Test fun aLongMessageIsAllThereAndTheChatStaysVisible() {
        stage.asked = PanelQuestion(PanelStage.reply(long)); stage.show()
        near(698 * .55f, height().value)
        assertEquals(listOf("Größer", "Kleiner"), resizes())
        compose.onNodeWithText(long).assertExists()
        stage.capture("long-part")
        resize("Größer")
        near(698f - 96, height().value)
        assertEquals(listOf("Kleiner"), resizes())
        listOf("Abbrechen", "Bestätigen").forEach { button(it).assertIsDisplayed() }
        stage.capture("long-full")
        compose.onNodeWithTag("preview-content").performTouchInput { swipeUp() }
        stage.settle()
        near(698f - 96, height().value)
        stage.capture("long-full-end")
        // the keyboard, and then the height the user chose
        stage.change { stage.keyboard = true }
        near(64f, height().value)
        stage.change { stage.keyboard = false }
        near(698f - 96, height().value)
    }

    @Test fun draggingGoesThroughTheHeights() {
        stage.asked = PanelQuestion(PanelStage.reply(long)); stage.show()
        fun drag(by: Float) { panel().performTouchInput { val from = topCenter.copy(y = 12.dp.toPx()); swipe(from, from.copy(y = from.y + by.dp.toPx()), 1_500) }; stage.settle() }
        drag(-180f); near(698f - 96, height().value)
        drag(200f); near(698 * .55f, height().value)
        drag(250f); near(64f, height().value)
        button("Bestätigen").assertIsDisplayed()
        compose.onNodeWithText(long).assertDoesNotExist()
        // the strip is pulled up again
        drag(-250f); near(698 * .55f, height().value)
        compose.onNodeWithText(long).assertExists()
    }

    @Test fun theButtonsSayWhichQuestionTheyMean() {
        stage.asked = PanelStage.states["asked"]; stage.show()
        button("Bestätigen").performClick(); button("Abbrechen").performClick()
        stage.change { stage.keyboard = true }
        button("Bestätigen").performClick(); button("Abbrechen").performClick()
        assertEquals(listOf("yes q1", "no q1", "yes q1", "no q1"), stage.taps)
    }

    /** The panel that leaves can still be seen for a moment. Whoever taps then meant something that is no longer there. */
    @Test fun whatIsOnItsWayOutTakesNoTap() {
        stage.asked = PanelStage.states["asked"]; stage.show()
        val at = button("Bestätigen").fetchSemanticsNode().boundsInRoot.center
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { stage.asked = null }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithTag("screen").performTouchInput { down(at); up() }
        compose.mainClock.autoAdvance = true
        stage.settle()
        assertEquals(emptyList<String>(), stage.taps)
        panel().assertDoesNotExist()
    }

    /** One question takes the place of another. A tap that meant the first must not agree to the second, which nobody has read yet; "no" may be quick. */
    @Test fun aTapRightAfterTheChangeDoesNotAgreeToTheNewQuestion() {
        val other = PanelQuestion(PanelStage.reply("Bin um 18 Uhr da.", id = "q2"))
        stage.asked = PanelStage.states["asked"]; stage.show()
        for (keyboard in listOf(false, true)) for ((after, taps) in listOf(16L to emptyList(), 300L to emptyList(), 600L to listOf("yes q2"))) {
            stage.change { stage.asked = PanelStage.states["asked"]; stage.keyboard = keyboard }
            val yes = button("Bestätigen").fetchSemanticsNode().boundsInRoot.center
            changeTo(other, after) { compose.onNodeWithTag("screen").performTouchInput { click(yes) } }
            assertEquals("after $after ms, keyboard $keyboard", taps, stage.taps); stage.taps.clear()
        }
        stage.change { stage.asked = PanelStage.states["asked"]; stage.keyboard = false }
        val no = button("Abbrechen").fetchSemanticsNode().boundsInRoot.center
        changeTo(other, 100) { compose.onNodeWithTag("screen").performTouchInput { click(no) } }
        assertEquals(listOf("no q2"), stage.taps); stage.taps.clear()
        // a screen reader has said which question it is
        stage.change { stage.asked = PanelStage.states["asked"] }
        changeTo(other, 100) { compose.onAllNodes(hasText("Bestätigen") and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick) }
        assertEquals(listOf("yes q2"), stage.taps)
    }

    private fun changeTo(question: PanelQuestion, after: Long, then: () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { stage.asked = question }
        compose.waitForIdle(); compose.mainClock.advanceTimeByFrame(); compose.mainClock.advanceTimeBy(after)
        then()
        compose.mainClock.autoAdvance = true
        stage.settle()
    }

    /** Where the ✓ is, stands also what has to be known before it: which service gets something, and what else the yes could hit. */
    private fun theStripSaysWhatToKnow(prefix: String) {
        stage.keyboard = true; stage.show()
        fun question(action: String, args: String, consent: String? = null) = app.iris.agent.AgentResult.Question(action, action, org.json.JSONObject(args), consent = consent, risk = "act", yesText = "Ja, ausschalten")
        val lyrics = question("lyrics.show", """{"song":"Beispiellied"}""", consent = "genius.com")
        val alarm = question("alarm.dismiss", """{"ringing":true,"next":"2027-01-14T07:00"}""")
        for ((name, asked, note) in listOf(Triple("lyrics", lyrics, "Der Titel geht an genius.com. Dein Ja wird gemerkt."), Triple("alarm", alarm, "Falls gerade etwas anderes klingelt, trifft es den nächsten"))) {
            for ((state, question) in listOf("asked" to asked, "waiting" to asked.copy(asked = false), "named" to asked.copy(needsNamed = true))) {
                stage.change { stage.asked = PanelQuestion(question) }
                stage.capture("${prefix}strip-$name-$state")
                val text = compose.onNodeWithText(note, substring = true).assertIsDisplayed().fetchSemanticsNode()
                val laid = mutableListOf<androidx.compose.ui.text.TextLayoutResult>().also { text.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
                assertFalse("$name $state is cut", laid.hasVisualOverflow)
                // with the keyboard open: the screen without that, the top bar and the input bar
                assertTrue("$name $state: ${height()}", height() <= (context.resources.configuration.screenHeightDp - 240 - 64 - 80).dp)
                button("Bestätigen").assertIsDisplayed(); button("Abbrechen").assertIsDisplayed()
            }
        }
    }
    @Test fun theStripSaysWhatToKnowBeforeTheYes() = theStripSaysWhatToKnow("")
    @Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w320dp-h640dp-xhdpi")
    @Test fun theStripSaysWhatToKnowOnASmallPhoneWithLargeText() { stage.fontScale = 1.6f; theStripSaysWhatToKnow("320-160-") }

    @Test fun aNewVersionReplacesTheOldOne() {
        stage.asked = PanelQuestion(PanelStage.reply("Bin um 17 Uhr da.")); stage.show()
        stage.change { stage.asked = PanelQuestion(PanelStage.reply("Bin um 18 Uhr da.", id = "q2")) }
        compose.onNodeWithText("Bin um 18 Uhr da.").assertIsDisplayed()
        compose.onNodeWithText("Bin um 17 Uhr da.").assertDoesNotExist()
        button("Bestätigen").performClick()
        assertEquals(listOf("yes q2"), stage.taps)
    }

    @Test fun theConfirmationTakesTheHeightOfTheButtonsAndTheFocus() {
        stage.asked = PanelStage.states["asked"]; stage.show()
        val before = height()
        stage.change { stage.asked = PanelStage.states["confirmed"] }
        near(before.value, height().value)
        compose.onNodeWithText("Bestätigt, wird gleich ausgeführt").assertIsFocused()
        compose.onNodeWithText("Noch nicht gesendet").assertIsDisplayed()
        assertEquals("Bestätigt: Nachricht an Sam", paneTitle())
    }

    @Test fun aScreenReaderHearsTheStateAndFindsOneOfEach() {
        stage.asked = PanelStage.states["asked"]; stage.show()
        assertEquals("Iris fragt: Nachricht an Sam", paneTitle())
        listOf(false, true).forEach { keyboard ->
            stage.change { stage.keyboard = keyboard }
            assertEquals(1, compose.onAllNodes(hasText("Nachricht an Sam")).fetchSemanticsNodes().size)
        }
        stage.change { stage.asked = PanelStage.states["waiting"]; stage.keyboard = false }
        assertEquals("Wartet: Nachricht an Sam, seit 14:10", paneTitle())
        compose.onNodeWithText("Wartet seit 14:10").assertIsDisplayed()
        stage.change { stage.asked = PanelStage.states["expired"] }
        assertEquals("Abgelaufen: Nachricht an Sam", paneTitle())
    }

    /** With Android's animations removed the panel stands where it belongs on the next frame, and nothing is seen on its way. */
    @Test fun withoutMovementItStandsAtOnce() {
        stage.asked = PanelQuestion(PanelStage.reply(long)); stage.show(MotionLevel.REDUCED)
        val part = height()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { stage.keyboard = true }
        compose.waitForIdle(); repeat(3) { compose.mainClock.advanceTimeByFrame() }
        near(64f, height().value)
        compose.runOnUiThread { stage.keyboard = false }
        compose.waitForIdle(); repeat(3) { compose.mainClock.advanceTimeByFrame() }
        near(part.value, height().value)
    }

    /** It fades where it stands, and does not slide over the input bar on its way out. */
    @Test fun withoutMovementItLeavesWhereItStands() {
        stage.asked = PanelStage.states["asked"]; stage.show(MotionLevel.REDUCED)
        val bounds = panel().fetchSemanticsNode().boundsInRoot
        // where its upper rim is drawn, the darkest line there, and how dark
        fun rim() = stage.screen().let { screen -> (bounds.top.toInt() - 4..bounds.top.toInt() + 60).map { it to android.graphics.Color.luminance(screen.getPixel(bounds.center.x.toInt(), it)) }.minBy { it.second } }
        val before = rim()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { stage.asked = null }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(64)
        val leaving = rim()
        assertEquals(before.first, leaving.first)
        assertTrue("it is on its way: $before $leaving", leaving.second > before.second && leaving.second < .8f)
        compose.mainClock.autoAdvance = true
        stage.settle(); panel().assertDoesNotExist()
    }

    @Test fun everyActionFits() {
        stage.show()
        val args = linkedMapOf(
            "calendar.event" to """{"title":"Zahnarzt","date":"2027-01-14","time":"09:30","minutes":45}""",
            "alarm.dismiss" to """{"ringing":true,"next":"2027-01-14T07:00"}""", "reminder.clear" to """{"count":3}""", "note.delete" to """{"id":"a1b2c3d4","title":"Formeln","folder":"Schule/Mathe","text":"Kreis und Kugel"}""",
            "note.delete_folder" to """{"folder":"Schule","notes":12,"folders":2}""", "tag.delete" to """{"tags":["alt"],"used":[{"tag":"alt","notes":1}]}""",
            "call.start" to """{"contact":"Sam (Mobil)"}""", "files.shred" to """{"path":"/tmp/a","all_files":true}""",
        )
        args.forEach { (action, json) ->
            stage.change { stage.asked = PanelQuestion(app.iris.agent.AgentResult.Question(action, action, org.json.JSONObject(json), risk = "act")) }
            stage.capture("action-$action")
        }
        stage.change { stage.asked = PanelQuestion(app.iris.agent.AgentResult.Question("l", "lyrics.show", org.json.JSONObject("""{"song":"Beispiellied"}"""), consent = "genius.com", risk = "read")) }
        compose.onNodeWithText("Der Titel geht an genius.com.").assertIsDisplayed()
        stage.capture("action-lyrics")
    }
}
