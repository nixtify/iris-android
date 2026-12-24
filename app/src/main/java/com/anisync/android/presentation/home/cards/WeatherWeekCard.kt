package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.assistant.ChatCard
import app.iris.assistant.WeatherKind
import app.iris.ui.weather.SunRoom
import app.iris.ui.weather.WeatherSky
import app.iris.ui.weather.onSky

/**
 * The coming days as a list with a rain chart: weekday, kind of weather, temperature range and a bar for the chance of rain (the longer the bar, the likelier the rain).
 * The numbers are what the weather source reported. Days the question was about are marked. The card is dark-backed like the weather card, so white text reads in every theme.
 */
@Composable
fun WeatherWeekCard(card: ChatCard.WeatherWeek, modifier: Modifier = Modifier) {
    // The backdrop is the weather that holds on most days (5 rainy days of 7: rain), with the same moving animation as the day card.
    WeatherSky(card.dominantKind, modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(card.city, Modifier.padding(end = SunRoom).onSky(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(card.title, Modifier.padding(end = SunRoom).onSky(), color = Color.White, fontSize = 14.sp)
        card.days.forEach { d ->
            val row = if (d.highlight) Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 4.dp)
            else Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            Row(row, verticalAlignment = Alignment.CenterVertically) {
                Text(d.label, color = Color.White, fontSize = 14.sp, fontWeight = if (d.highlight) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.width(78.dp).onSky())
                Text(symbol(d.kind), color = Color.White, fontSize = 16.sp, modifier = Modifier.width(28.dp).onSky())
                Text(listOfNotNull(d.high, d.low).joinToString(" / "), color = Color.White, fontSize = 14.sp, modifier = Modifier.width(78.dp).onSky())
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.18f))) {
                    d.rain?.let { Box(Modifier.fillMaxHeight().fillMaxWidth(it.coerceIn(0, 100) / 100f).background(Color(0xFF74B9FF))) }
                }
                Text(d.rain?.let { "$it %" } ?: "–", color = Color.White, fontSize = 12.sp, modifier = Modifier.width(44.dp).padding(start = 6.dp).onSky())
            }
        }
    }
}
}

private fun symbol(kind: WeatherKind): String = when (kind) {
    WeatherKind.SUN -> "☀"; WeatherKind.CLOUD -> "☁"; WeatherKind.RAIN -> "🌧"; WeatherKind.STORM -> "⛈"; WeatherKind.SNOW -> "❄"; WeatherKind.FOG -> "🌫"
}
