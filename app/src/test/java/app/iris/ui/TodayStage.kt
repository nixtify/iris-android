package app.iris.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.iris.assistant.ChatCard
import app.iris.assistant.WeatherKind
import app.iris.history.EarlierChat
import app.iris.skills.WeatherService
import app.iris.today.DayEntry
import app.iris.today.DayNow
import app.iris.today.DayWeather
import app.iris.today.Part
import app.iris.today.Reading
import app.iris.today.Time
import app.iris.today.UpNext
import app.iris.ui.earlier.PullToEarlier
import app.iris.ui.earlier.rememberPullToEarlier
import app.iris.ui.header.HeaderReopen
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import app.iris.ui.preview.PanelQuestion
import app.iris.ui.preview.PreviewPanelSlot
import app.iris.ui.today.ChatWithToday
import app.iris.ui.today.DayPanel
import com.anisync.android.data.AppSettings
import com.anisync.android.data.NavBarStyle
import com.anisync.android.presentation.home.ChatFollow
import com.anisync.android.presentation.home.FloatingComposer
import com.anisync.android.presentation.home.FloatingControls
import com.anisync.android.presentation.home.FloatingMicButton
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.home.rememberChatFollow
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.stypox.dicio.iris.overview.OverviewEvent

/** The chat under its header as Home puts it together, with a day and lines moved by hand. Everything in it is invented. */
class TodayStage(private val compose: ComposeContentTestRule, private val settings: AppSettings) {
    val lines = mutableStateListOf<Line>()
    var today by mutableStateOf<DayNow?>(null)
    var keyboard by mutableStateOf(false)
    var panel by mutableStateOf(false)
    /** What of the keyboard the list's bottom still has although it is gone: in the app the controls follow it down. */
    var keyboardRest by mutableFloatStateOf(0f)
    /** The list's bottom padding without the keyboard. */
    var bottom by mutableFloatStateOf(112f)
    var dark by mutableStateOf(false)
    var amoled by mutableStateOf(false)
    var fontScale by mutableFloatStateOf(1f)
    var level by mutableStateOf(MotionLevel.FULL)
    var reopen by mutableStateOf(HeaderReopen.AtOldest)
    var weeks = 0
    /** The talks before the lines, and the start of the chat as the app marks it. */
    var earlier: EarlierChat? = null
    var start by mutableStateOf<Long?>(null)
    /** What the preview panel asks; [asStrip]: in one row, because the chat starts empty. */
    internal var question by mutableStateOf<PanelQuestion?>(null)
    var asStrip by mutableStateOf(false)
    /** The whole day in the panel, what was asked for again there, and what was opened. [clock]: what its timers count down from. */
    var wholeDay by mutableStateOf(false)
    val retried = mutableListOf<Part>()
    val opened = mutableListOf<DayEntry>()
    var clock: () -> Long = System::currentTimeMillis
    var pull: PullToEarlier? = null
    var card: @Composable (ChatCard) -> Unit = {}
    lateinit var list: LazyListState
    lateinit var follow: ChatFollow
    private var ids = 0L

    @Composable fun Content() {
        CompositionLocalProvider(LocalAppSettings provides settings, LocalMotionLevel provides level, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            AppTheme(darkTheme = dark, dynamicColor = false, amoled = amoled) {
                list = rememberLazyListState(); follow = rememberChatFollow()
                pull = earlier?.let { rememberPullToEarlier(it, list, follow) }
                val page = MaterialTheme.colorScheme.background
                // The keyboard's place, as the insets would tell it.
                val below = if (keyboard) 260.dp else keyboardRest.dp
                ChatWithToday(
                    today, list, follow, keyboard, bottom.dp, panel || question != null && !asStrip || wholeDay, reopen, pull, start, onWeek = { weeks++ }, onWholeDay = { wholeDay = true }, locked = question != null,
                    modifier = Modifier.background(page).testTag("screen"),
                    actions = {
                        IconButton({}) { Icon(Icons.Outlined.NotificationsActive, "Erinnerungen") }
                        IconButton({}) { Icon(Icons.Outlined.Checklist, "Listen") }
                        IconButton({}, Modifier.testTag("settings")) { Icon(Icons.Outlined.Settings, "Einstellungen") }
                    },
                ) { top ->
                    Box(Modifier.fillMaxSize()) {
                        ConversationList(lines, PaddingValues(16.dp, top + 8.dp, 16.dp, bottom.dp + below), { card(it) }, {}, Modifier.fillMaxSize().testTag("list"), list, follow, earlier, pull)
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(128.dp + below).background(Brush.verticalGradient(listOf(Color.Transparent, page))))
                        FloatingControls(
                            composer = { FloatingComposer("", {}, {}, NavBarStyle.FLOATING, 28f, it) }, mic = { FloatingMicButton(false, {}, it) },
                            style = NavBarStyle.FLOATING, cornerRadius = 28f, modifier = Modifier.align(Alignment.BottomCenter), bottomInset = below,
                        )
                        val room = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } - 144.dp - below
                        PreviewPanelSlot(question, if (question != null) 500.dp else room, keyboard, {}, {}, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 80.dp + below), asStrip, { asStrip = false },
                            view = today?.takeIf { wholeDay }?.let { day -> { place -> DayPanel(day, room, keyboard, { wholeDay = false }, { retried += it }, { part -> { entry: DayEntry -> opened += entry; Unit }.takeIf { part in Openable } }, place, clock) } })
                        if (keyboard) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(below).background(MaterialTheme.colorScheme.surfaceContainerHighest))
                    }
                }
            }
        }
    }

    fun show() { compose.setContent { Content() }; settle() }
    fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle() }
    fun change(what: TodayStage.() -> Unit) { compose.runOnUiThread { what() }; settle() }

    fun ask(text: String) { lines += Line(ids++, Speaker.USER, text) }
    fun answer(text: String) { lines += Line(ids++, Speaker.IRIS, text) }
    fun talk(turns: Int) = repeat(turns) { ask("Frage Nummer ${it + 1}?"); answer("Antwort Nummer ${it + 1}, in einem ganzen Satz.") }

    /** In dp: the header's height as drawn, and where a line of the chat stands. */
    val height: Float get() = compose.onNodeWithTag("today").getUnclippedBoundsInRoot().run { bottom - top }.value
    fun top(tag: String): Float = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top.value
    /** Whether it is there for the eye and for a screen reader; what is not placed is neither. */
    fun has(tag: String): Boolean = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }

    /** A finger that goes down on [tag] and moves by [dp], slow enough not to fling. */
    fun dragOn(tag: String, dp: Float) {
        compose.onNodeWithTag(tag).performTouchInput {
            down(center); moveBy(Offset(0f, if (dp < 0) -viewConfiguration.touchSlop else viewConfiguration.touchSlop))
            repeat(10) { moveBy(Offset(0f, dp.dp.toPx() / 10)) }
            advanceEventTime(300); moveBy(Offset.Zero); up()
        }
        settle()
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) = compose.onNodeWithTag("screen").performTouchInput(block)
    fun grab(up: Boolean) = touch { down(center); moveBy(Offset(0f, if (up) -viewConfiguration.touchSlop else viewConfiguration.touchSlop)) }
    fun move(dp: Float) = touch { repeat(10) { moveBy(Offset(0f, dp.dp.toPx() / 10)) } }
    /** The system takes the finger away. */
    fun cancel() { touch { cancel() }; settle() }
    fun fling(dp: Float, ms: Long) { touch { swipe(center, center + Offset(0f, dp.dp.toPx()), ms) }; settle() }
    fun releaseOnly() = touch { advanceEventTime(300); moveBy(Offset.Zero); up() }
    fun release() { releaseOnly(); settle() }
    fun drag(dp: Float) { grab(dp < 0); move(dp); release() }

    companion object {
        const val BAR = 64f
        private val Openable = setOf(Part.EVENTS, Part.TASKS, Part.TIMERS, Part.REMINDERS)
        val Cloudy = ChatCard.Weather("Musterstadt", "Heute", WeatherKind.CLOUD, "Bewölkt, ab 14 Uhr Regen", "4°", "1° bis 6°", 60)
        val Events = listOf(OverviewEvent("Biologie, Raum B12", "10:45", false), OverviewEvent("Zahnarzt", "15:30", false), OverviewEvent("Training", "18:00", false))
        /** A Wednesday. */
        val Date: LocalDate = LocalDate.of(2026, 12, 23)
        fun at(time: String, day: LocalDate = Date): Instant = day.atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant()
        fun row(part: Part, title: String, time: String) = UpNext.Row(DayEntry(part, title, Time.At(at(time))))
        val Next = listOf(
            UpNext.Row(DayEntry(Part.LESSONS, "Biologie", Time.At(at("10:45"), at("11:30")), place = "Raum B12")),
            row(Part.EVENTS, "Zahnarzt", "15:30"), row(Part.REMINDERS, "Sporttasche packen", "18:00"),
        )
        fun day(weather: ChatCard.Weather? = Cloudy, rows: List<UpNext.Row> = Next, notice: WeatherService.Notice? = null, free: Boolean = rows.isEmpty(), unreadable: Map<Part, Reading.Unreadable> = emptyMap()) =
            DayNow(Date, DayWeather(weather, notice), UpNext(rows, free, unreadable))
    }
}
