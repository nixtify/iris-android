package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.assistant.ChatCard
import app.iris.ui.weather.SunRoom
import app.iris.ui.weather.WeatherSky
import app.iris.ui.weather.onSky
import com.anisync.android.R

/**
 * Temperature over the next hours. One dot per hour the weather source really sent; the line is only drawn between
 * neighbouring hours, so a missing hour shows as a break instead of an invented value. Screen readers get the values as text.
 */
@Composable
fun WeatherHourlyChart(card: ChatCard.WeatherHourly, modifier: Modifier = Modifier, color: Color = Color.White) {
    val pts = card.points
    val min = pts.minOf { it.temperature }
    val max = pts.maxOf { it.temperature }
    val span = (pts.last().hourOffset).coerceAtLeast(1)
    val range = (max - min).coerceAtLeast(1)
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = card.description() }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // What the chart shows, in words: the measure, its unit and the extremes (the dots carry the values, the labels the hours).
        Text(stringResource(R.string.weather_hourly_title, card.unit), Modifier.padding(end = SunRoom).onSky(), color = color, fontSize = 12.sp)
        Canvas(Modifier.fillMaxWidth().height(64.dp).onSky(chart = true).clearAndSetSemantics { }) {
            val padY = 8.dp.toPx(); val padX = 6.dp.toPx()
            // Time runs with the script, like the hours under the chart.
            fun along(part: Float) = if (layoutDirection == LayoutDirection.Rtl) 1f - part else part
            fun at(p: ChatCard.WeatherHourly.Point) = Offset(
                padX + (size.width - 2 * padX) * along(p.hourOffset.toFloat() / span),
                padY + (size.height - 2 * padY) * (1f - (p.temperature - min).toFloat() / range),
            )
            pts.zipWithNext().forEach { (a, b) ->
                if (b.hourOffset - a.hourOffset == 1) drawLine(color.copy(alpha = 0.85f), at(a), at(b), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
            }
            pts.forEach { drawCircle(color, 3.dp.toPx(), at(it)) }
        }
        Row(Modifier.fillMaxWidth().onSky(chart = true).clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
            val labelled = listOf(pts.first(), pts[pts.size / 2], pts.last()).distinct()
            labelled.forEach { Text("${it.hour}  ${it.temperatureText}", Modifier.onSky(), color = color, fontSize = 12.sp) }
        }
        Text(stringResource(R.string.weather_hourly_range, min, max), Modifier.onSky(), color = color, fontSize = 12.sp)
        if (card.missingHours > 0) {
            Text(pluralStringResource(R.plurals.weather_hours_missing, card.missingHours, card.missingHours), color = color, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp).onSky())
        }
    }
}

/** The chart on its own dark card, like the week card, for use in the conversation. */
@Composable
fun WeatherHourlyCard(card: ChatCard.WeatherHourly, modifier: Modifier = Modifier) {
    WeatherSky(card.dominantKind, modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(card.city, Modifier.padding(end = SunRoom).onSky(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            WeatherHourlyChart(card)
        }
    }
}
