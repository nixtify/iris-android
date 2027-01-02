package app.iris.ui.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.today.DayNow
import app.iris.ui.header.ramp
import com.anisync.android.R

/** The row with the name and the buttons, and all there is of the collapsed header. */
internal val BarHeight = 64.dp
private val Edge = 16.dp
private val Gap = 8.dp
private val Bottom = 12.dp
/** The buttons keep a 48 dp row this far below the status bar and from the right edge. They never move. */
private val ButtonInset = 4.dp

/**
 * The day at the top of the chat. It fills the height it is given, and everything in it is a function of that height: at
 * [BarHeight] a line with the weather and what comes next, fully open the name, the weather and the rows of the day.
 *
 * What does not fit into [most] is left out as a whole, what comes next from the last one up. What could not be read is cut short before
 * it goes too: without a word, a missing timetable looks like a day off. When not even the weather fits, there is nothing to open.
 *
 * @param named the bar says "Iris" instead of the day, because the header is just opening for the first time.
 * @param onToggle null when there is nothing to open right now; the bar is then no button.
 * @param onWholeDay opens the whole day; null when there is no more of it than stands here. [locked]: a question is open, which comes first.
 * @param openShare how far open the header is, 0 to 1, for its colour.
 * @param onOpenHeight told how high the header is when open, including the status bar; the bar's height if it cannot open.
 */
@Composable
internal fun TodayHeader(
    today: DayNow?,
    named: Boolean,
    open: Boolean,
    atRestAsBar: Boolean,
    statusBar: Dp,
    most: Dp,
    onToggle: (() -> Unit)?,
    onWeek: () -> Unit,
    onOpenHeight: (Int) -> Unit,
    openShare: () -> Float,
    modifier: Modifier = Modifier,
    onWholeDay: (() -> Unit)? = null,
    locked: Boolean = false,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val name = stringResource(R.string.home_title)
    val spoken = if (open || named || today == null) name else today.spoken(context)
    val toggles = stringResource(if (open) R.string.today_collapse else R.string.today_expand)
    // A row of one line, in any size of letters.
    val oneLine = maxOf(48.dp, 16.dp + with(LocalDensity.current) { MaterialTheme.typography.bodyMedium.lineHeight.toDp() })
    // Without a day to show, the bar is as plain as the page and says the name.
    val plain by animateFloatAsState(if (named || today?.hasLine != true) 1f else 0f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "plain")
    CompositionLocalProvider(LocalContentColor provides colors.onSurface) { Box(modifier.fillMaxSize().drawBehind { drawRect(lerp(colors.surfaceContainer, colors.background, maxOf(plain, openShare()))) }.clipToBounds()) {
        Layout(
            contents = listOf(
                { Box(
                    Modifier.padding(4.dp).clip(RoundedCornerShape(28.dp)).testTag("today-toggle").semantics { contentDescription = spoken; if (open) heading() }
                        .then(if (onToggle != null) Modifier.clickable(onClickLabel = toggles, role = Role.Button, onClick = onToggle) else Modifier),
                ) },
                { Row(verticalAlignment = Alignment.CenterVertically, content = actions) },
                { Box(contentAlignment = Alignment.CenterStart) {
                    Text(name, Modifier.clearAndSetSemantics { testTag = "today-name" }, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } },
                { if (today?.hasLine == true) TodayLine(today, Modifier.clearAndSetSemantics { testTag = "today-line" }) },
                { if (today != null) TodayDay(today, moving = !atRestAsBar, onWeek, Modifier.testTag("today-day")) },
                {
                    if (today?.next?.free == true) TodayRow(Icons.Outlined.EventAvailable, AnnotatedString(stringResource(R.string.glance_no_events)), Modifier.testTag("today-free"))
                    today?.next?.rows?.forEachIndexed { i, row -> TodayRow(row.entry.icon(), row.entry.title(context), Modifier.testTag("today-next-$i"), row.time(context, today.date), lines = if (row.entry.mark == null) 1 else 2) }
                },
                { today?.next?.trouble(context, today.date)?.let { TodayRow(Icons.Outlined.CloudOff, AnnotatedString(it), Modifier.testTag("today-trouble"), quiet = true) } },
                { if (today != null && onWholeDay != null) Box(contentAlignment = Alignment.CenterEnd) { WholeDayButton(locked, onWholeDay) } },
            ),
        ) { slots, constraints ->
            // In the order of the contents above. Never more than one in each but what comes next.
            fun only(slot: Int) = slots[slot].firstOrNull()
            val width = constraints.maxWidth
            val inset = statusBar.roundToPx()
            val bar = inset + BarHeight.roundToPx()
            val edge = Edge.roundToPx()
            val row = 48.dp.roundToPx()
            val rowTop = inset + ButtonInset.roundToPx()

            val button = slots[1].first().measure(Constraints(maxHeight = row))
            val buttonsAt = width - ButtonInset.roundToPx() - button.width
            val left = (buttonsAt - edge - Gap.roundToPx()).coerceAtLeast(0)
            val toggle = slots[0].first().measure(Constraints.fixed(buttonsAt.coerceAtLeast(0), BarHeight.roundToPx()))
            val title = slots[2].first().measure(Constraints(maxWidth = left, minHeight = row, maxHeight = row))
            val line = only(3)?.measure(Constraints.fixed(left, row))

            val wide = Constraints.fixedWidth((width - 2 * edge).coerceAtLeast(0))
            val room = most.roundToPx() - bar - Bottom.roundToPx()
            val day = only(4)?.measure(wide)
            val whole = only(7)?.measure(wide)
            val belowDay = room - (day?.height ?: 0) - Gap.roundToPx()
            // next to the way to the whole day if it can be, where it stands too
            val leftForTrouble = (belowDay - (whole?.height ?: 0) - Gap.roundToPx()).takeIf { it >= oneLine.roundToPx() } ?: belowDay
            val trouble = only(6)?.takeIf { leftForTrouble >= oneLine.roundToPx() }?.measure(wide.copy(maxHeight = leftForTrouble))
            val stack = fit(day, slots[5].map { it.measure(wide) }, trouble, whole, room, Gap.roundToPx())
            val openHeight = if (stack.isEmpty()) bar else bar + stack.sumOf { it.height } + (stack.size - 1) * Gap.roundToPx() + Bottom.roundToPx()
            onOpenHeight(openHeight)

            val height = constraints.maxHeight
            // A pixel lost to rounding still counts as open.
            val share = if (openHeight == bar) 0f else if (height >= openHeight - 1) 1f else ((height - bar).toFloat() / (openHeight - bar)).coerceIn(0f, 1f)
            layout(width, height) {
                toggle.placeRelative(0, inset)
                // The line of the bar goes before the name comes, so that the two never stand in each other.
                val nameAlpha = maxOf(ramp(share, .35f, .7f), ramp(plain, .5f, 1f))
                val lineAlpha = (1f - ramp(share, 0f, .35f)) * (1f - ramp(plain, 0f, .5f))
                if (nameAlpha > 0f) title.placeRelativeWithLayer(edge, rowTop) { alpha = nameAlpha }
                if (line != null && lineAlpha > 0f) line.placeRelativeWithLayer(edge, rowTop) { alpha = lineAlpha }
                button.placeRelative(buttonsAt, rowTop)
                // The header's edge comes up from below: rows go one after the other, then the weather gets lower and fades.
                val end = height - if (share == 1f) 0 else (Bottom.roundToPx() * share).toInt()
                var y = bar
                stack.forEachIndexed { i, piece ->
                    val visible = (end - y).coerceIn(0, piece.height)
                    val part = if (share == 1f) 1f else visible.toFloat() / piece.height
                    if (visible > 0) {
                        if (i == 0) piece.placeRelativeWithLayer(edge, y) { alpha = ramp(part, .15f, .8f); shape = CutBelow(visible.toFloat()); clip = true }
                        else if (part > .3f) piece.placeRelativeWithLayer(edge, y) { alpha = ramp(part, .3f, 1f) }
                    }
                    y += piece.height + Gap.roundToPx()
                }
            }
        }
    } }
}

/**
 * What fits into [room], from the top: the day, what comes next, what could not be read, the way to the [whole] day. Whole pieces only;
 * without the day nothing. What comes next goes first, because it is in the whole day too.
 */
private fun fit(day: Placeable?, next: List<Placeable>, trouble: Placeable?, whole: Placeable?, room: Int, gap: Int): List<Placeable> {
    if (day == null || day.height > room) return emptyList()
    var used = day.height
    fun fits(piece: Placeable) = (used + gap + piece.height <= room).also { if (it) used += gap + piece.height }
    val last = listOfNotNull(trouble, whole).filter(::fits)
    return listOf(day) + next.takeWhile(::fits) + last
}

/** Opens the whole day. While a question is open it does not, and says why. */
@Composable
private fun WholeDayButton(locked: Boolean, onClick: () -> Unit) {
    val why = stringResource(R.string.today_whole_locked)
    TextButton(onClick, Modifier.heightIn(min = 48.dp).testTag("today-whole").semantics { if (locked) stateDescription = why }, enabled = !locked) {
        Text(stringResource(R.string.today_whole), maxLines = 1)
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(20.dp))
    }
}

/** The upper [height] pixels of the weather area, with its corners. */
private data class CutBelow(val height: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = minOf(with(density) { 32.dp.toPx() }, height / 2)
        return Outline.Rounded(RoundRect(0f, 0f, size.width, height, CornerRadius(radius)))
    }
}
