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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.assistant.WeatherKind
import app.iris.skills.ClockFormat
import app.iris.skills.WeatherService
import com.anisync.android.R
import com.anisync.android.presentation.home.cards.WeatherBackdrop
import com.anisync.android.presentation.home.cards.skyColors
import org.stypox.dicio.iris.overview.OverviewEvent
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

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

/** "15:30", in the clock the app writes everywhere, or "All day". */
@Composable
internal fun OverviewEvent.time(): String {
    if (allDay) return stringResource(R.string.glance_all_day)
    val context = LocalContext.current
    return begin?.let { ClockFormat.format(context, Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime(), Locale.getDefault()) } ?: timeText.orEmpty()
}

/** Digits of one width, so that times stand under each other. */
private val TextStyle.tabular get() = copy(fontFeatureSettings = "tnum")

/** The date with the weather on its sky, or on a plain surface with what is missing. [moving] draws the sky that moves. */
@Composable
internal fun TodayDay(today: Today, moving: Boolean, onWeek: () -> Unit, modifier: Modifier = Modifier) {
    val weather = today.weather
    val type = MaterialTheme.typography
    val content = if (weather != null) Color.White else MaterialTheme.colorScheme.onSurface
    val soft = if (weather != null) content.copy(alpha = .85f) else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier.fillMaxWidth().clip(DayShape)
            .then(if (weather != null) Modifier.background(Brush.verticalGradient(skyColors(weather.kind))) else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
            .then(if (weather != null) Modifier.clickable(onClickLabel = stringResource(R.string.glance_week_action), onClick = onWeek) else Modifier.semantics(mergeDescendants = true) {}),
    ) {
        if (weather != null && moving) WeatherBackdrop(weather.kind, Modifier.matchParentSize())
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(today.date, color = if (weather != null) soft else content, style = if (weather != null) type.labelLarge else type.titleMedium)
                if (weather != null) {
                    Text(weather.city, color = content, style = type.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(weather.condition, weather.range).joinToString(" · "), color = soft, style = type.bodyMedium)
                } else today.notice?.let { Text(stringResource(it.text()), color = soft, style = type.bodyMedium) }
            }
            if (weather != null) {
                val style = if (weather.temperatureIsRange) type.headlineMedium else type.displayMedium
                Text(weather.temperature, color = content, style = style, fontWeight = FontWeight.Light, maxLines = 1)
            }
        }
    }
}

private fun WeatherService.Notice.text(): Int = when (this) {
    WeatherService.Notice.NO_DATA -> R.string.glance_weather_no_data
    WeatherService.Notice.NO_PLACE -> R.string.glance_weather_no_place
    WeatherService.Notice.CITY_MISSING -> R.string.glance_weather_city_missing
    WeatherService.Notice.STALE -> R.string.glance_weather_stale
}

/** @param lines more than one where the end of [text] is what counts. */
@Composable
internal fun TodayRow(icon: ImageVector, text: String, modifier: Modifier = Modifier, time: String? = null, lines: Int = 1) {
    Surface(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            if (time != null) Text(time, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge.tabular, maxLines = 1)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * One line for the collapsed header: weather icon, temperature, the next event. With less than [LeastTitle] left for the event's
 * title, first the icon goes, then the temperature; the time and the beginning of the title always stay. Without an event the
 * line is about the weather, and what does not fit is its description.
 */
@Composable
internal fun TodayLine(today: Today, modifier: Modifier = Modifier) {
    val event = today.next
    val weather = today.weather
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    Layout(
        contents = listOf(
            { if (weather != null) Icon(weather.kind.icon(), null, Modifier.size(24.dp).testTag("today-line-icon"), tint = LocalContentColor.current) },
            { if (weather != null) Text(weather.temperature, style = type.titleMedium.tabular, maxLines = 1, softWrap = false) },
            { Text("·", color = soft, style = type.titleSmall) },
            { if (event != null && !event.allDay) Text(event.time(), color = soft, style = type.titleSmall.tabular, maxLines = 1, softWrap = false) },
            { (event?.title ?: weather?.condition)?.let { Text(it, color = soft, style = type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        ),
        modifier,
    ) { (icons, temperatures, dots, times, titles), constraints ->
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
        val rest = title?.takeIf { room > 0 && (event != null || dot in shown) }?.measure(free.copy(maxWidth = room))
        layout(constraints.maxWidth, constraints.maxHeight) {
            var x = 0
            for (piece in shown + listOfNotNull(rest)) { piece.placeRelative(x, (constraints.maxHeight - piece.height) / 2); x += piece.width + gap }
        }
    }
}

internal val LeastTitle = 64.dp

/** Everything the line may have had to leave out, for a screen reader. */
@Composable
internal fun Today.spoken(): String = listOfNotNull(
    weather?.let { "${it.condition}, ${it.temperature}" },
    next?.let { "${it.time()} ${it.title}" },
).joinToString(". ").ifEmpty { stringResource(R.string.home_title) }
