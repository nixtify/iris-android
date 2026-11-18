package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.skills.Glance
import com.anisync.android.R

/**
 * "My day": one large card above the conversation with the weather (moving backdrop), today's appointments and the
 * next alarm. It only shows what could really be read; a part that is not available is left out, not faked.
 */
@Composable
fun GlanceCard(glance: Glance, modifier: Modifier = Modifier, onWeek: (() -> Unit)? = null) {
    val w = glance.weather
    // Every weather surface moves: with no day card (only hours) the hours' dominant weather is the backdrop.
    val kind = w?.kind ?: glance.hourly?.dominantKind
    val shape = RoundedCornerShape(32.dp)
    val bg = if (kind != null) Modifier.background(Brush.verticalGradient(skyColors(kind))) else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
    val fg = if (kind != null) Color.White else MaterialTheme.colorScheme.onSurface
    val soft = fg.copy(alpha = 0.8f)
    Box(modifier.fillMaxWidth().heightIn(min = 220.dp).clip(shape).then(bg)) {
        if (kind != null) WeatherBackdrop(kind, Modifier.matchParentSize())
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(glance.date, color = soft, fontSize = 14.sp)
            if (w != null) {
                Row(Modifier.fillMaxWidth().let { m -> if (onWeek != null) m.clickable(onClickLabel = stringResource(R.string.glance_week_action), onClick = onWeek) else m }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(w.city, color = fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(w.condition, color = soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        w.range?.let { Text(it, color = soft, fontSize = 13.sp) }
                    }
                    Text(w.temperature, color = fg, fontWeight = FontWeight.Light, fontSize = 48.sp)
                }
            }
            glance.hourly?.let { WeatherHourlyChart(it) }
            if (w == null) glance.weatherNotice?.let { n ->
                // Switched on but nothing to show: say which step is missing, like the other states.
                Text(stringResource(when (n) {
                    app.iris.skills.WeatherService.Notice.NO_DATA -> R.string.glance_weather_no_data
                    app.iris.skills.WeatherService.Notice.NO_PLACE -> R.string.glance_weather_no_place
                    app.iris.skills.WeatherService.Notice.CITY_MISSING -> R.string.glance_weather_city_missing
                    app.iris.skills.WeatherService.Notice.STALE -> R.string.glance_weather_stale
                }), color = soft, fontSize = 14.sp)
            }
            val events = glance.events
            if (events != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (events.isEmpty()) Text(stringResource(R.string.glance_no_events), color = soft, fontSize = 15.sp)
                    events.take(4).forEach { e ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(e.timeText ?: stringResource(R.string.glance_all_day), color = soft, fontSize = 15.sp, modifier = Modifier.padding(end = 4.dp))
                            Text(e.title, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (events.size > 4) Text(stringResource(R.string.card_more, events.size - 4), color = soft, fontSize = 13.sp)
                }
            }
            glance.nextAlarm?.let { Text(stringResource(R.string.glance_alarm, it), color = soft, fontSize = 14.sp) }
        }
    }
}
