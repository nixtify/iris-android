package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.assistant.ChatCard
import app.iris.ui.weather.SunRoom
import app.iris.ui.weather.WeatherSky
import app.iris.ui.weather.onSky
import com.anisync.android.R

/**
 * The weather as a card: a moving sky for the kind of weather ([WeatherSky]) with the numbers on top. The data is what the weather
 * source reported; the animation only illustrates it. The sky is dark in every theme, so the text is always white.
 */
@Composable
fun WeatherCard(card: ChatCard.Weather, modifier: Modifier = Modifier) {
    WeatherSky(card.kind, modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))) {
        Column(Modifier.fillMaxWidth().heightIn(min = 176.dp).padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.padding(end = SunRoom)) {
                Text(card.city, Modifier.onSky(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(card.period + " · " + card.condition, Modifier.onSky(), color = Color.White, fontSize = 14.sp)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(card.temperature, Modifier.onSky(), color = Color.White, fontWeight = FontWeight.Light, fontSize = 52.sp)
                Column(horizontalAlignment = Alignment.End) {
                    card.range?.let { Text(it, Modifier.onSky(), color = Color.White, fontSize = 14.sp) }
                    card.rainChance?.let { Text(stringResource(R.string.weather_rain_chance, it), Modifier.onSky(), color = Color.White, fontSize = 14.sp) }
                }
            }
        }
    }
}
