package app.iris.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Dehaze
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.assistant.WeatherKind
import app.iris.skills.WeatherService
import app.iris.today.DayNow
import app.iris.ui.weather.SunPlace
import app.iris.ui.weather.WeatherSky
import app.iris.ui.weather.onSky
import com.anisync.android.R
import com.anisync.android.presentation.home.cards.WeatherHourlyChart

/* The pieces of the header: the weather area and the rows of the open one, and the line of the collapsed one. */

internal val DayShape = RoundedCornerShape(32.dp)

internal fun WeatherKind.icon(): ImageVector = when (this) {
    WeatherKind.SUN -> Icons.Outlined.WbSunny
    WeatherKind.CLOUD -> Icons.Outlined.Cloud
    WeatherKind.RAIN -> Icons.Outlined.WaterDrop
    WeatherKind.STORM -> Icons.Outlined.Thunderstorm
    WeatherKind.SNOW -> Icons.Outlined.AcUnit
    WeatherKind.FOG -> Icons.Outlined.Dehaze
}

/** Digits of one width, so that times stand under each other. */
private val TextStyle.tabular get() = copy(fontFeatureSettings = "tnum")

/**
 * The date with the weather on its sky, or on a plain surface with what is missing. [moving] draws the sky that moves. [onWeek] is a tap
 * on the weather. [whole]: nothing competes for the room, so the description is there to its end, and the coming hours below it.
 */
@Composable
internal fun TodayDay(today: DayNow, moving: Boolean, onWeek: (() -> Unit)?, modifier: Modifier = Modifier, whole: Boolean = false) {
    val weather = today.weather?.card
    val type = MaterialTheme.typography
    val content = if (weather != null) Color.White else MaterialTheme.colorScheme.onSurface
    val page = modifier.fillMaxWidth().clip(DayShape)
    val texts: @Composable () -> Unit = {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(today.dateText(), Modifier.onSky(), color = content, style = if (weather != null) type.labelLarge else type.titleMedium)
                if (weather != null) {
                    Text(weather.city, Modifier.onSky(), color = content, style = type.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // With large text it would take the room of what comes next; the whole of it is a tap away.
                    val lines = if (whole || today.next.rows.isEmpty() && today.next.unreadable.isEmpty()) Int.MAX_VALUE else 1
                    Text(listOfNotNull(weather.condition, weather.range).joinToString(" · "), Modifier.onSky(), color = content, style = type.bodyMedium, maxLines = lines, overflow = TextOverflow.Ellipsis)
                } else today.weather?.notice?.let { Text(stringResource(it.text()), color = MaterialTheme.colorScheme.onSurfaceVariant, style = type.bodyMedium) }
            }
            if (weather != null) {
                val style = if (weather.temperatureIsRange) type.headlineMedium else type.displayMedium
                Text(weather.temperature, Modifier.onSky(), color = content, style = style, fontWeight = FontWeight.Light, maxLines = 1)
            }
        }
    }
    if (weather != null) WeatherSky(weather.kind, if (onWeek == null) page else page.clickable(onClickLabel = stringResource(R.string.glance_week_action), onClick = onWeek), SunPlace.CORNER, moving) {
        Column {
            texts()
            if (whole) today.weather?.hourly?.let { WeatherHourlyChart(it, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) }
        }
    }
    else Box(page.background(MaterialTheme.colorScheme.surfaceContainerHigh).semantics(mergeDescendants = true) {}) { texts() }
}

private fun WeatherService.Notice.text(): Int = when (this) {
    WeatherService.Notice.NO_DATA -> R.string.glance_weather_no_data
    WeatherService.Notice.NO_PLACE -> R.string.glance_weather_no_place
    WeatherService.Notice.CITY_MISSING -> R.string.glance_weather_city_missing
    WeatherService.Notice.STALE -> R.string.glance_weather_stale
}

/**
 * One thing of the day. The title stands beside the time, or below it when there is less than [LeastBeside] left for it.
 *
 * @param lines how many lines the title may take: more than one where what stands at its end must not be lost.
 * @param quiet not a thing of the day but a word about it; smaller, and whole, because its end counts too.
 * @param onOpen what a tap does, and [opens] what that is; without it the row is no button.
 * @param end what stands behind the title.
 */
@Composable
internal fun TodayRow(icon: ImageVector, text: AnnotatedString, modifier: Modifier = Modifier, time: String? = null, quiet: Boolean = false, lines: Int = 1, onOpen: (() -> Unit)? = null, opens: String? = null, end: @Composable () -> Unit = {}) {
    val shape = RoundedCornerShape(14.dp)
    val tap = if (onOpen != null) Modifier.clip(shape).clickable(onClickLabel = opens, role = Role.Button, onClick = onOpen) else Modifier
    Surface(modifier.fillMaxWidth().then(tap).semantics(mergeDescendants = true) {}, shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Beside(
                Modifier.weight(1f), 12.dp, lines > 1,
                { if (time != null) Text(time, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge.tabular, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                {
                    if (quiet) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    else Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = lines, overflow = TextOverflow.Ellipsis)
                },
            )
            end()
        }
    }
}

/**
 * [first] and [second] next to each other, or one below the other when [second] would be cut to less than [LeastBeside]. When it [wraps],
 * also when its longest word would be broken, which costs the lines that what stands at its end needs.
 */
@Composable
private fun Beside(modifier: Modifier, gap: Dp, wraps: Boolean, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    Layout(listOf(first, second), modifier) { (firsts, seconds), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val a = firsts.firstOrNull()?.measure(loose)
        val indent = if (a == null) 0 else a.width + gap.roundToPx()
        val title = seconds.first()
        val least = maxOf(LeastBeside.roundToPx(), if (wraps) title.minIntrinsicWidth(constraints.maxHeight) else 0)
        val beside = a == null || constraints.maxWidth - indent >= minOf(title.maxIntrinsicWidth(constraints.maxHeight), least)
        val b = title.measure(if (beside) loose.copy(maxWidth = constraints.maxWidth - indent) else loose)
        if (beside) {
            val height = maxOf(a?.height ?: 0, b.height)
            layout(constraints.maxWidth, height) { a?.placeRelative(0, (height - a.height) / 2); b.placeRelative(indent, (height - b.height) / 2) }
        } else layout(constraints.maxWidth, a.height + b.height) { a.placeRelative(0, 0); b.placeRelative(0, a.height) }
    }
}

/**
 * One line for the collapsed header: weather icon, temperature, what comes next. With less than [LeastTitle] left for its
 * title, first the icon goes, then the temperature; the time and the beginning of the title always stay. Without one the
 * line is about the weather, and what does not fit is its description. That something could not be read is a sign at the end that always
 * stays, and a word where there is nothing else to say.
 */
@Composable
internal fun TodayLine(today: DayNow, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val event = today.next.rows.firstOrNull()
    val weather = today.weather?.card
    val trouble = today.next.trouble(context, today.date)
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    Layout(
        contents = listOf(
            { if (weather != null) Icon(weather.kind.icon(), null, Modifier.size(24.dp).testTag("today-line-icon"), tint = LocalContentColor.current) },
            { if (weather != null) Text(weather.temperature, style = type.titleMedium.tabular, maxLines = 1, softWrap = false) },
            { Text("·", color = soft, style = type.titleSmall) },
            { if (event != null && event.timeInBar) Text(event.time(context, today.date), color = soft, style = type.titleSmall.tabular, maxLines = 1, softWrap = false) },
            { (event?.entry?.title(context) ?: (weather?.condition ?: trouble)?.let(::AnnotatedString))?.let { Text(it, color = soft, style = type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            { if (trouble != null) Icon(Icons.Outlined.CloudOff, null, Modifier.size(20.dp).testTag("today-line-trouble"), tint = soft) },
        ),
        modifier,
    ) { slots, whole ->
        val (icons, temperatures, dots, times, titles) = slots
        val sign = slots[5].firstOrNull()?.measure(Constraints())
        val constraints = whole.copy(minWidth = 0, maxWidth = (whole.maxWidth - if (sign == null) 0 else sign.width + 8.dp.roundToPx()).coerceAtLeast(0))
        val gap = 8.dp.roundToPx()
        val free = constraints.copy(minWidth = 0, minHeight = 0)
        val icon = icons.firstOrNull()?.measure(free)
        val temperature = temperatures.firstOrNull()?.measure(free)
        val dot = dots.first().measure(free)
        val time = times.firstOrNull()?.measure(free)
        val title = titles.firstOrNull()
        val least = title?.maxIntrinsicWidth(constraints.maxHeight)?.coerceAtMost(LeastTitle.roundToPx()) ?: 0
        fun left(vararg before: androidx.compose.ui.layout.Placeable?) = constraints.maxWidth - before.filterNotNull().sumOf { it.width + gap }
        val shown = when {
            temperature == null -> listOfNotNull(time)
            event == null -> if (left(icon, temperature, dot) >= least) listOfNotNull(icon, temperature, dot) else listOfNotNull(icon, temperature)
            left(icon, temperature, dot, time) >= least -> listOfNotNull(icon, temperature, dot, time)
            left(temperature, dot, time) >= least -> listOfNotNull(temperature, dot, time)
            else -> listOfNotNull(time)
        }
        val room = left(*shown.toTypedArray())
        val rest = title?.takeIf { room > 0 && (event != null || weather == null || dot in shown) }?.measure(free.copy(maxWidth = room))
        layout(whole.maxWidth, constraints.maxHeight) {
            var x = 0
            for (piece in shown + listOfNotNull(rest, sign)) { piece.placeRelative(x, (constraints.maxHeight - piece.height) / 2); x += piece.width + gap }
        }
    }
}

internal val LeastTitle = 64.dp
private val LeastBeside = 112.dp
