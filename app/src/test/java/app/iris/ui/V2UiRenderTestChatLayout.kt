package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentText
import app.iris.assistant.ChatCard
import app.iris.skills.Glance
import app.iris.assistant.LessonMark
import app.iris.assistant.Reply
import app.iris.assistant.StatusKind
import app.iris.assistant.WeatherKind
import app.iris.local.RingFinding
import app.iris.skills.ClockFormat
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.ChatCardView
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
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

/** How the conversation is laid out: groups, corners, widths, and what a screen reader says of it (docs/DESIGN.md, section 4). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestChatLayout {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val lines = mutableStateListOf<Line>()
    private var dark by mutableStateOf(false)
    private var amoled by mutableStateOf(false)
    private var fontScale by mutableFloatStateOf(1f)
    private lateinit var view: android.view.View
    private val at = LocalDate.of(2026, 12, 23).atTime(LocalTime.of(14, 5)).atZone(ZoneId.systemDefault()).toInstant()

    @After fun clockBack() = ClockFormat.setMode(context, ClockFormat.AUTO)

    private fun you(text: String) = Line(lines.size.toLong(), Speaker.USER, text, at = at).also { lines += it }
    private fun iris(text: String, vararg cards: ChatCard) = Line(lines.size.toLong(), Speaker.IRIS, text, card = cards.firstOrNull(), at = at).also { it.moreCards = cards.drop(1); lines += it }

    /** The chat fills the screen; the assistant window is a surface over another app with a margin of its own. */
    private fun show(window: Boolean = false, level: MotionLevel = MotionLevel.FULL) {
        val chat = HomeViewModel(app.iris.voice.SpeechInput(context), app.iris.assistant.Assistant(context), app.iris.assistant.VoiceOutput(context), context, AppSettings(context))
        val settings = AppSettings(context)
        compose.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalAppSettings provides settings, LocalMotionLevel provides level, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(darkTheme = dark, dynamicColor = false, amoled = amoled) {
                    val page = MaterialTheme.colorScheme.background
                    Box(Modifier.fillMaxSize().background(if (window) MaterialTheme.colorScheme.outline else page).testTag("screen"), Alignment.BottomCenter) {
                        if (window) Surface(Modifier.padding(12.dp), shape = MaterialTheme.shapes.extraLarge, color = page) { ConversationList(lines, PaddingValues(14.dp), { ChatCardView(it, chat) }, {}) }
                        else ConversationList(lines, PaddingValues(16.dp), { ChatCardView(it, chat) }, {}, Modifier.fillMaxSize())
                    }
                }
            }
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle() }
    private fun change(what: () -> Unit) { compose.runOnUiThread(what); settle() }
    private fun screen(): Bitmap = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
    private fun capture(name: String) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "chat-$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { screen().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The bubble around its text. */
    private fun bubble(text: String): DpRect = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().let { DpRect(it.left - 18.dp, it.top - 12.dp, it.right + 18.dp, it.bottom + 12.dp) }
    private fun near(what: String, expected: Dp, actual: Dp) = assertTrue("$what: $actual, not $expected", abs(expected.value - actual.value) <= 1f)

    /** Whether the bubble reaches into its corner: 4 dp in from both edges it does with a corner of 6 dp and does not with 24 dp. */
    private fun Bitmap.small(text: String, left: Boolean, top: Boolean): Boolean {
        val b = bubble(text); val px = context.resources.displayMetrics.density
        fun at(x: Dp, y: Dp) = getPixel((x.value * px).toInt(), (y.value * px).toInt())
        val inside = at(b.left + 9.dp, (b.top + b.bottom) / 2)
        return at(if (left) b.left + 4.dp else b.right - 4.dp, if (top) b.top + 4.dp else b.bottom - 4.dp) == inside
    }
    /** Top left, top right, bottom left, bottom right. */
    private fun small(text: String): List<Boolean> = screen().run { listOf(small(text, true, true), small(text, false, true), small(text, true, false), small(text, false, false)) }

    private fun talk() {
        you("Hast du kurz Zeit?")
        iris("Klar, worum geht es?")
        you("Ich plane morgen."); you("Was steht in der Schule an?")
        iris("Zuerst Mathe."); iris("Danach Biologie in B12."); iris("Um 13 Uhr bist du fertig.")
        you("Danke!")
    }

    private fun gaps(): List<Dp> = listOf("Hast du kurz Zeit?", "Klar, worum geht es?", "Ich plane morgen.", "Was steht in der Schule an?", "Zuerst Mathe.", "Danach Biologie in B12.", "Um 13 Uhr bist du fertig.", "Danke!")
        .map(::bubble).zipWithNext { above, below -> below.top - above.bottom }
    private fun assertGaps() = gaps().zip(listOf(16, 16, 4, 16, 4, 4, 16)).forEachIndexed { i, (gap, expected) -> near("gap $i", expected.dp, gap) }

    @Test fun groupsInTheChat() {
        talk(); show()
        assertGaps()
        assertEquals("alone", listOf(false, false, true, false), small("Klar, worum geht es?"))
        assertEquals("the first of three", listOf(false, false, true, false), small("Zuerst Mathe."))
        assertEquals("the second of three", listOf(true, false, true, false), small("Danach Biologie in B12."))
        assertEquals("the last of three", listOf(true, false, true, false), small("Um 13 Uhr bist du fertig."))
        assertEquals("yours, the first of two", listOf(false, false, false, true), small("Ich plane morgen."))
        assertEquals("yours, the last of two", listOf(false, true, false, true), small("Was steht in der Schule an?"))
        capture("light")
        change { dark = true }; capture("dark")
        change { amoled = true }; capture("amoled")
    }

    @Test fun theAssistantWindowHasTheSameGaps() {
        talk(); show(window = true)
        assertGaps()
        capture("window")
    }

    @Test fun cardsBelongToTheAnswerAboveThem() {
        you("Was steht morgen an?")
        val answer = iris("Zahnarzt, und Milch steht auf der Liste.", Agenda, Shopping)
        you("Und das Wetter?")
        show()
        val text = bubble(answer.text)
        fun card(index: Int) = compose.onNodeWithText(listOf("Mittwoch, 23. Dezember", "Einkaufsliste")[index]).getUnclippedBoundsInRoot()
        assertTrue(text.bottom < card(0).top && card(0).bottom < card(1).top)
        capture("cards")
    }

    /** Every kind of card once under a bubble. */
    @Test @Config(qualifiers = "de-rDE-w393dp-h1300dp-xhdpi") fun everyCardInAGroup() {
        val parts = AllCards.chunked(6)
        show()
        for (dark in listOf(false, true)) parts.forEachIndexed { i, cards ->
            change { this.dark = dark; lines.clear(); you("Zeig mir alles."); iris("Hier ist Teil ${i + 1}.", *cards.toTypedArray()) }
            capture("all-cards-${i + 1}-${if (dark) "dark" else "light"}")
        }
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h900dp-xhdpi") fun narrowWithLargeType() {
        fontScale = 1.6f
        you("Kannst du mir bitte sagen, was morgen ansteht?"); iris("Morgen hast du Zahnarzt."); iris("Die Hausaufgabenüberprüfung ist erst am Donnerstag.", Agenda); you("Danke!")
        show()
        val mine = bubble("Kannst du mir bitte sagen, was morgen ansteht?"); val hers = bubble("Die Hausaufgabenüberprüfung ist erst am Donnerstag.")
        near("right edge", 304.dp, mine.right); assertTrue("48 dp free: $mine", mine.left >= 64.dp - 1.dp)
        near("left edge", 16.dp, hers.left); assertTrue("48 dp free: $hers", hers.right <= 256.dp + 1.dp)
        capture("narrow-light"); change { dark = true }; capture("narrow-dark")
    }

    @Test @Config(qualifiers = "de-rDE-w840dp-h900dp-xhdpi") fun aWideWindowDoesNotStretchTheLines() {
        val long = "Der Vulkan ist zuletzt vor vielen Jahren ausgebrochen, und seitdem wird er von mehreren Stationen rund um die Uhr beobachtet. "
        you(long.repeat(2).trim()); iris(long.repeat(3).trim(), Agenda); show()
        val mine = bubble(lines[0].text); val hers = bubble(lines[1].text)
        assertTrue("$mine $hers", mine.width in 500.dp..561.dp && hers.width in 500.dp..561.dp)
        near("yours at the right", 824.dp, mine.right)
        near("Iris's at the left", 16.dp, hers.left)
        capture("wide")
    }

    /** What was heard becomes a bubble above the text, which then no longer opens the group. */
    @Test fun aCornerSpringsToItsNewSize() = corner(MotionLevel.FULL) { frames -> assertTrue("on its way: $frames", frames.toSet().size > 3) }
    @Test fun withoutMotionACornerIsThereAtOnce() = corner(MotionLevel.REDUCED) { frames -> assertEquals(1, frames.toSet().size) }

    private fun corner(level: MotionLevel, check: (List<Int>) -> Unit) {
        you("Was ist morgen?")
        val line = iris("").also { it.working = true; it.grow(AgentText.State("Ich sehe nach.", working = false), emptyList()) }
        show(level = level)
        assertFalse(screen().small("Ich sehe nach.", left = true, top = true))
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { line.grow(AgentText.State("Um 15 Uhr der Zahnarzt.", working = false), listOf("Ich sehe nach.")) }
        compose.waitForIdle()
        repeat(3) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
        val frames = List(12) {
            compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
            val b = bubble("Um 15 Uhr der Zahnarzt."); val px = context.resources.displayMetrics.density
            val picture = screen()
            Bitmap.createBitmap(picture, (b.left.value * px).toInt(), (b.top.value * px).toInt(), (24 * px).toInt(), (12 * px).toInt()).let { c -> IntArray(c.width * c.height).also { c.getPixels(it, 0, c.width, 0, 0, c.width, c.height) }.contentHashCode() }
        }
        check(frames)
        compose.mainClock.autoAdvance = true; settle()
        assertTrue(screen().small("Um 15 Uhr der Zahnarzt.", left = true, top = true))
    }

    /** What TalkBack puts together for one stop: the description of the node and the texts below it. */
    private fun read(from: String): String {
        val provider = view.accessibilityNodeProvider
        val id = compose.onNodeWithText(from, substring = true).fetchSemanticsNode().id
        val parts = mutableListOf<String>()
        fun collect(node: AccessibilityNodeInfo?) {
            if (node == null) return
            (node.contentDescription ?: node.text)?.let { parts += it.toString() }
            for (i in 0 until node.childCount) collect(childOf(provider, node, i))
        }
        collect(provider.createAccessibilityNodeInfo(id))
        return parts.joinToString(", ")
    }
    private fun childOf(provider: android.view.accessibility.AccessibilityNodeProvider, node: AccessibilityNodeInfo, index: Int): AccessibilityNodeInfo? {
        val child = org.robolectric.util.ReflectionHelpers.callInstanceMethod<Long>(node, "getChildId", org.robolectric.util.ReflectionHelpers.ClassParameter.from(Int::class.javaPrimitiveType, index))
        return provider.createAccessibilityNodeInfo((child shr 32).toInt())
    }

    @Test fun aScreenReaderSaysWhoAndWhenAndTheText() {
        ClockFormat.setMode(context, ClockFormat.H24)
        you("Was ist morgen?")
        val line = iris("").also { it.working = true }
        show()
        assertEquals("Du, 14:05, Was ist morgen?", read("Was ist morgen?"))
        change { line.grow(AgentText.State("Um 15 Uhr der Zahnarzt.", working = false), listOf("Ich sehe nach.")); line.finish(Reply("Um 15 Uhr der Zahnarzt."), line.said, null) }
        assertEquals("Iris, 14:05, Ich sehe nach., Um 15 Uhr der Zahnarzt.", read("Zahnarzt"))
    }

    private companion object {
        val Agenda = ChatCard.Agenda("Mittwoch, 23. Dezember", listOf(ChatCard.Agenda.Entry("Zahnarzt", "15:00 – 16:00", false)))
        val Shopping = ChatCard.LocalItems("Einkaufsliste", listOf(ChatCard.LocalItems.Item("1", "Milch", "")), kind = "LIST_ITEM")
        val AllCards: List<ChatCard> = listOf(
            Agenda, Shopping,
            ChatCard.Tasks("Aufgaben", listOf(ChatCard.Tasks.Item(1, "Fahrrad reparieren", "Zuhause", "Morgen"))),
            ChatCard.MediaList("Heute", listOf(ChatCard.MediaList.Item("Beispielserie", "Folge 3", null, null))),
            ChatCard.Contacts(listOf(ChatCard.Contacts.Entry("Sam Muster", "+49 30 0000000", "Mobil", null))),
            ChatCard.Apps(listOf(ChatCard.Apps.Item("Kamera", null, "example.camera", null))),
            ChatCard.Weather("Musterstadt", "Heute", WeatherKind.CLOUD, "Bewölkt", "4°", "1° bis 6°", 60),
            ChatCard.WeatherWeek("Musterstadt", "Diese Woche", listOf("Do", "Fr", "Sa").map { ChatCard.WeatherWeek.Day(it, WeatherKind.RAIN, "6°", "1°", 40, it == "Fr") }),
            ChatCard.WeatherHourly("Musterstadt", (0..5).map { ChatCard.WeatherHourly.Point(it, "${14 + it}", 4 - it / 2, "${4 - it / 2}°", WeatherKind.CLOUD, 20, LocalDateTime.of(2026, 12, 23, 14 + it, 0)) }, 0),
            ChatCard.Overview(Glance("Mittwoch, 23. Dezember", TodayStage.Cloudy, TodayStage.Events, "06:30 Uhr")),
            ChatCard.Lyrics("Beispiellied", "Beispielband", null, "La la la"),
            ChatCard.Status(StatusKind.BATTERY, "80 %", null, .8f),
            ChatCard.Room("Nächste Stunde", "Biologie", "B12", "Frau Muster", "10:45–11:30", LessonMark.REGULAR, null),
            ChatCard.Lesson("Nächste Stunde", "Morgen", "Mathe", "08:00", "08:45", "A1", "Herr Beispiel", LessonMark.CHANGED, "Raum geändert"),
            ChatCard.Timetable(listOf(ChatCard.Timetable.Day("Morgen", listOf(ChatCard.Timetable.Row.Lesson("08:00", "08:45", "Mathe", "A1", LessonMark.REGULAR, null))))),
            ChatCard.Homework(listOf(ChatCard.Homework.Item("Deutsch", "Gedicht lernen", "Freitag", false))),
            ChatCard.Exams(listOf(ChatCard.Exams.Item("Fr 8.1.", "08:00", "Physik", "Optik", "C3"))),
            ChatCard.Messages(listOf(ChatCard.Messages.Item("Wandertag", "Schulbüro", "Heute", "Bitte Regenjacke mitbringen.", true))),
            ChatCard.Ring(setOf(RingFinding(app.iris.local.EntryKind.TIMER, app.iris.local.RingOutcome.entries.last()))), ChatCard.NotificationAccess,
            ChatCard.OpenedApp("Kamera", "example.camera", null),
        )
    }
}
